package com.dfsek.terra.bukkit.preview;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


/**
 * The preview stays open between uses: most of the time of a short one was only the start of the game and of the pack. It listens to this
 * computer only, asks for the password that preview.mjs left in its folder, and closes when nobody needs it.
 */
final class Service {
    private static final int REST_MINUTES = 2, CLOSE_MINUTES = 20;

    private Service() {
    }

    /** What a job prints goes to whoever asked for it; the rest to the file of the program. */
    private static final class Switch extends OutputStream {
        private final OutputStream file;
        private volatile OutputStream now;

        private Switch(OutputStream file) {
            this.file = file;
            this.now = file;
        }

        @Override
        public synchronized void write(int b) throws IOException {
            now.write(b);
        }

        @Override
        public synchronized void write(byte[] b, int from, int length) throws IOException {
            now.write(b, from, length);
        }

        @Override
        public void flush() throws IOException {
            now.flush();
        }
    }

    /** Arguments: work folder, client jar or -, Nexo folder or -, password. */
    static void run(Path work, String client, String nexo, String password) throws Exception {
        Switch log = new Switch(System.err);
        PrintStream stream = new PrintStream(log, true, StandardCharsets.UTF_8);
        System.setErr(stream);
        System.setOut(stream);
        ByteArrayOutputStream starting = new ByteArrayOutputStream();
        log.now = starting;
        Bench bench = new Bench(work, client, nexo);
        log.now = log.file;
        try(ServerSocket server = new ServerSocket(0, 8, InetAddress.getLoopbackAddress())) {
            Path port = work.resolve("port.part");
            Files.writeString(port, String.valueOf(server.getLocalPort()));
            Files.move(port, work.resolve("port"), StandardCopyOption.ATOMIC_MOVE);
            server.setSoTimeout(REST_MINUTES * 60_000);
            for(int idle = 0; idle < CLOSE_MINUTES; ) {
                try(var socket = server.accept()) {
                    idle = 0;
                    socket.setSoTimeout(10_000);
                    var in = new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                    JsonObject asked = JsonParser.parseString(in.readLine()).getAsJsonObject();
                    if(!password.equals(asked.get("password").getAsString())) continue;
                    if(asked.has("quit")) return;
                    ByteArrayOutputStream text = new ByteArrayOutputStream();
                    starting.writeTo(text);
                    starting.reset();
                    log.now = text;
                    Map<String, Object> answer = new LinkedHashMap<>();
                    try {
                        Main.begin();
                        bench.job(asked);
                        answer.put("done", true);
                    } catch(Throwable e) {
                        e.printStackTrace(stream);
                        answer.put("done", false);
                    } finally {
                        log.now = log.file;
                    }
                    answer.put("log", text.toString(StandardCharsets.UTF_8));
                    socket.getOutputStream().write(new Gson().toJson(answer).getBytes(StandardCharsets.UTF_8));
                    // Memory ran out or something as bad: the next one starts clean
                    if(answer.get("done").equals(false)) return;
                } catch(SocketTimeoutException e) {
                    if(idle == 0) {
                        Tour.forget();
                        System.gc();
                    }
                    idle += REST_MINUTES;
                } catch(IOException | RuntimeException e) {
                    e.printStackTrace(stream);
                }
            }
        }
    }

    /** The game and the pack that are open. */
    private static final class Bench {
        private final Path work;
        private final String client;
        private final Nexo nexo;
        private final PreviewPlatform platform;
        private String loaded;
        private boolean good;
        private List<String> problems;
        private Main main;
        private long seed;

        private Bench(Path work, String client, String nexo) throws Exception {
            this.work = work;
            this.client = client;
            Main.begin();
            Game.start(work);
            Main.step("the game is ready");
            com.dfsek.terra.config.diagnostic.PackDiagnoser.setBlocks(() -> net.minecraft.core.registries.BuiltInRegistries.BLOCK.keySet().stream().map(id -> id.getPath()).toList());
            this.nexo = new Nexo(nexo.equals("-") ? null : Path.of(nexo));
            Main.step("read the Nexo configs");
            platform = PreviewPlatform.create(work, this.nexo);
        }

        private void job(JsonObject asked) throws Exception {
            Path pack = Path.of(asked.get("pack").getAsString());
            String is = pack + " " + copy(pack, work.resolve("packs"));
            if(!is.equals(loaded)) {
                loaded = null;
                main = null;
                Tour.forget();
                nexo.unknown.clear();
                good = platform.reload();
                com.dfsek.terra.config.diagnostic.PackReports.flush();
                problems = com.dfsek.terra.config.diagnostic.PackReports.problems().stream().map(problem -> String.join("\n", problem.plain())).toList();
                loaded = is;
                Main.step("loaded the pack");
            }
            long wanted = asked.get("seed").getAsLong();
            if(good && (main == null || seed != wanted)) {
                Models models = new Models(client.equals("-") ? null : Path.of(client), nexo);
                models.climateColors();
                seed = wanted;
                Tour.forget();
                main = new Main(nexo, models, platform.getConfigRegistry().entries().iterator().next(), seed);
            }
            Path out = Files.createDirectories(Path.of(asked.get("out").getAsString()));
            Main.report(good ? main : null, problems, out, asked.getAsJsonArray("names").asList().stream().map(name -> name.getAsString()).toArray(String[]::new));
        }

        /** Brings the only pack of the work folder up to date, and tells which files it is made of. */
        private static int copy(Path from, Path folder) throws IOException {
            Path to = Files.createDirectories(folder.resolve(from.getFileName().toString()));
            try(var others = Files.list(folder)) {
                for(Path other : others.toList()) if(!other.equals(to)) delete(other);
            }
            int hash = 7;
            java.util.Set<Path> known = new java.util.HashSet<>();
            List<Path> files;
            try(var walk = Files.walk(from)) {
                files = walk.filter(path -> !path.startsWith(from.resolve(".git")) && Files.isRegularFile(path)).sorted().toList();
            }
            for(Path file : files) {
                Path name = from.relativize(file), copy = to.resolve(name);
                known.add(copy);
                byte[] bytes = Files.readAllBytes(file);
                hash = (hash * 31 + name.toString().hashCode()) * 31 + java.util.Arrays.hashCode(bytes);
                if(Files.exists(copy) && Files.size(copy) == bytes.length && java.util.Arrays.equals(Files.readAllBytes(copy), bytes)) continue;
                Files.createDirectories(copy.getParent());
                Files.write(copy, bytes);
            }
            try(var walk = Files.walk(to)) {
                for(Path copy : walk.filter(Files::isRegularFile).toList()) if(!known.contains(copy)) Files.delete(copy);
            }
            return hash;
        }

        private static void delete(Path folder) throws IOException {
            try(var walk = Files.walk(folder)) {
                for(Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }
}
