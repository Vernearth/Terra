package com.dfsek.terra.config.diagnostic;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import com.dfsek.terra.api.config.PackIssues;


/** What is wrong with the packs since they were last loaded: for the console, for commands, and in full in a file. */
public final class PackReports {
    private static final Logger LOGGER = LoggerFactory.getLogger(PackReports.class);

    private static final List<PackProblem> PROBLEMS = new CopyOnWriteArrayList<>();
    /** Pack id -> its folder or zip, for the warnings that come after loading. */
    private static final Map<String, File> SOURCES = new ConcurrentHashMap<>();
    /** The pack being loaded. */
    private static volatile File current;
    /** Warnings to explain, by pack. Reading the files of a big pack takes a while, so it is done once for all of them. */
    private static final Map<File, List<Function<PackDiagnoser, List<PackProblem>>>> PENDING = new ConcurrentHashMap<>();
    /** What scripts already complained about: they run in every chunk. */
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();
    private static volatile Path log;

    private PackReports() {
    }

    /** Before the packs load. */
    public static void start(File dataFolder) {
        PROBLEMS.clear();
        SOURCES.clear();
        PENDING.clear();
        TOLD.clear();
        PackIssues.setListener(PackReports::missing);
        log = dataFolder.toPath().resolve("pack-errors.log");
        try {
            Files.deleteIfExists(log);
        } catch (IOException ignored) {
            // Then this report goes after the old one.
        }
    }

    /** The warnings until the next pack are about this one. */
    public static void begin(File source) {
        current = source;
    }
    
    /** Errors first. */
    public static List<PackProblem> problems() {
        return PROBLEMS.stream().sorted(Comparator.comparing(PackProblem::warning)).toList();
    }

    /** A pack that did not load. */
    public static void failed(File source, Throwable error) {
        List<PackProblem> problems;
        try {
            problems = new PackDiagnoser(source.getName(), source).diagnose(error);
        } catch (RuntimeException e) { // an explanation that breaks can't hide the error itself
            LOGGER.error("Could not explain the error of the pack {}", source.getName(), e);
            problems = List.of(new PackProblem(source.getName(), false, "The pack did not load", null, 0, 0, List.of(),
                List.of(String.valueOf(error.getMessage())), List.of(), List.of(), List.of(), error));
        }
        int errors = (int) problems.stream().filter(problem -> !problem.warning()).count();
        add(source.getName() + " did not load: " + count(errors, "error"), problems);
        current = null;
    }

    /** A pack that loaded. Looks for what loads without complaint and is still wrong. */
    public static void loaded(File source, String pack) {
        SOURCES.put(pack, source);
        PENDING.computeIfAbsent(source, key -> new CopyOnWriteArrayList<>()).add(PackDiagnoser::duplicates);
        current = null;
    }

    /**
     * Something that loaded and is still wrong. It is explained at the next {@link #flush}.
     *
     * @param pack id of the pack, or null for the one being loaded
     * @return false when the files of the pack are unknown, and the caller has to tell it on its own
     */
    public static boolean warn(String pack, Function<PackDiagnoser, List<PackProblem>> check) {
        File source = pack == null ? current : SOURCES.getOrDefault(pack, current);
        if (source == null) return false;
        PENDING.computeIfAbsent(source, key -> new CopyOnWriteArrayList<>()).add(check);
        return true;
    }

    /** Tells the warnings so far. */
    public static void flush() {
        for (File source : List.copyOf(PENDING.keySet())) {
            var checks = PENDING.remove(source);
            if (checks == null) continue;
            try {
                PackDiagnoser diagnoser = new PackDiagnoser(source.getName(), source);
                List<PackProblem> problems = List.of();
                for (var check : checks) problems = check.apply(diagnoser); // each one returns all of them so far
                if (!problems.isEmpty()) add(source.getName() + " has " + count(problems.size(), "warning"), problems);
            } catch (RuntimeException e) {
                LOGGER.error("Could not check the pack {}", source.getName(), e);
            }
        }
    }

    /** From a script while the world generates: once for each name, and not in the thread that generates. */
    private static void missing(String pack, String kind, String name) {
        File source = SOURCES.get(pack);
        if (!TOLD.add(pack + " " + kind + " " + name)) return;
        if (source == null) {
            LOGGER.error("{} not found: {} (pack {})", kind, name, pack);
            return;
        }
        Thread.startVirtualThread(() -> {
            List<PackProblem> problems = new PackDiagnoser(source.getName(), source).notFound(kind, name);
            add(source.getName() + " has a problem while generating", problems);
        });
    }

    private static synchronized void add(String header, List<PackProblem> problems) {
        PROBLEMS.addAll(problems);
        List<String> out = new ObjectArrayList<>(List.of(header));
        for (PackProblem problem : problems) {
            out.add("");
            out.addAll(problem.plain());
        }
        out.add("");
        write(out, problems);
        boolean error = problems.stream().anyMatch(problem -> !problem.warning());
        if (error && log != null) out.add("Technical details: " + log);
        String text = String.join("\n", out);
        if (error) LOGGER.error(text);
        else LOGGER.warn(text);
    }

    /** The stack traces go here, out of the way of the explanation. */
    private static void write(List<String> text, List<PackProblem> problems) {
        Path file = log;
        if (file == null) return;
        StringWriter out = new StringWriter();
        PrintWriter writer = new PrintWriter(out);
        writer.println("==== " + LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS) + "  " + String.join(System.lineSeparator(), text));
        problems.stream().map(PackProblem::cause).filter(Objects::nonNull).distinct().forEach(cause -> {
            cause.printStackTrace(writer);
            writer.println();
        });
        try {
            Files.writeString(file, out.toString(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            LOGGER.warn("Could not write {}: {}", file, e.getMessage());
        }
    }

    private static String count(int number, String what) {
        return number + " " + what + (number == 1 ? "" : "s");
    }
}
