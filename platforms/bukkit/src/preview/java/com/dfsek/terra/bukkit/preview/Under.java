package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.world.landscape.Landscape;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;


/**
 * What is inside of the mountains.
 * <ul>
 * <li>{@code ^tunnels,x,z[,size]}: the tunnels of an area, the longest first, with their mouths, the direction that goes in, and a place to look at them from inside. The
 * world file has to call their maps {@code tunnelFloor} and {@code tunnelRoof}, and the ground {@code height}.</li>
 * <li>{@code ^in,x,y,z[,direction[,down[,fov[,chunks]]]]}: a picture from there, as with a torch in the hand.</li>
 * </ul>
 */
final class Under {
    private static final int STEP = 3, SHOWN = 14;

    private Under() {
    }

    private record Found(int cells, int wet, int[] middle, List<int[]> mouths) {
    }

    static Map<String, Object> find(ConfigPack pack, long seed, String[] a) {
        int x0 = Integer.parseInt(a[1]), z0 = Integer.parseInt(a[2]), size = a.length > 3 ? Integer.parseInt(a[3]) : 1500, side = size / STEP;
        if(!pack.getContext().has(Landscape.class)) return Map.of("notes", List.of(Main.note("FAIL", "The pack has no world file")));
        if(pack.getContext().get(Landscape.class).relief() == null) pack.getGeneratorProvider().newInstance(pack);
        Map<String, NoiseSampler> maps = pack.getContext().get(Landscape.class).overview().maps();
        NoiseSampler floor = maps.get("tunnelFloor"), roof = maps.get("tunnelRoof"), ground = maps.get("height"), water = maps.get("water");
        if(floor == null || roof == null || ground == null) return Map.of("notes", List.of(Main.note("FAIL", "The world file needs the maps tunnelFloor, tunnelRoof and height")));

        double[] low = new double[side * side], cover = new double[side * side], room = new double[side * side];
        boolean[] wet = new boolean[side * side];
        // 0 no tunnel, 1 open to the sky, 2 under the land
        byte[] kind = new byte[side * side];
        int tiles = (side + 15) / 16;
        IntStream.range(0, tiles * tiles).parallel().forEach(tile -> {
            for(int k = 0; k < 256; k++) {
                int i = tile / tiles * 16 + k / 16, j = tile % tiles * 16 + k % 16;
                if(i >= side || j >= side) continue;
                double x = x0 + (i - side / 2) * STEP, z = z0 + (j - side / 2) * STEP, top = roof.noise(seed, x, z);
                int at = i * side + j;
                low[at] = floor.noise(seed, x, z);
                if(top <= -1000 || top - low[at] < 1) continue;
                double land = ground.noise(seed, x, z);
                if(land <= low[at]) continue;
                cover[at] = land - top;
                room[at] = Math.min(top, land) - low[at];
                kind[at] = (byte) (cover[at] > 0 ? 2 : 1);
                wet[at] = water != null && water.noise(seed, x, z) > low[at];
            }
        });
        List<Found> all = new ArrayList<>();
        boolean[] seen = new boolean[side * side];
        for(int start = 0; start < kind.length; start++) {
            if(kind[start] != 2 || seen[start]) continue;
            ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(start));
            seen[start] = true;
            int cells = 0, wetCells = 0, best = start;
            List<int[]> mouths = new ArrayList<>();
            while(!queue.isEmpty()) {
                int at = queue.poll(), i = at / side, j = at % side;
                cells++;
                if(wet[at]) wetCells++;
                if(room[at] > room[best]) best = at;
                for(int[] d : new int[][]{ { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
                    int ni = i + d[0], nj = j + d[1], next = ni * side + nj;
                    if(ni < 0 || nj < 0 || ni >= side || nj >= side || seen[next]) continue;
                    if(kind[next] == 2) {
                        seen[next] = true;
                        queue.add(next);
                    } else if(kind[next] == 1) {
                        int[] mouth = mouth(x0, z0, side, next, low, kind);
                        if(mouths.stream().noneMatch(m -> Math.hypot(m[0] - mouth[0], m[2] - mouth[2]) < 24)) mouths.add(mouth);
                    }
                }
            }
            if(cells * STEP * STEP > 60) all.add(new Found(cells, wetCells, place(x0, z0, side, best, low), mouths));
        }
        all.sort(Comparator.comparingInt((Found f) -> -f.cells));
        List<Map<String, String>> notes = new ArrayList<>();
        notes.add(Main.note(all.isEmpty() ? "WARN" : "OK", all.size() + " tunnels in " + size + " x " + size + " blocks, " + all.stream().filter(f -> f.wet > 0).count() + " with water, " +
            all.stream().filter(f -> f.mouths.size() > 1).count() + " that go through, " + all.stream().filter(f -> f.mouths.isEmpty()).count() + " without a mouth"));
        for(Found found : all.subList(0, Math.min(SHOWN, all.size()))) {
            StringBuilder text = new StringBuilder(String.format(Locale.ROOT, "%d blocks of floor%s, highest hall at %d %d %d; mouths", found.cells * STEP * STEP, found.wet > 0 ? ", water" : "",
                found.middle[0], found.middle[1], found.middle[2]));
            for(int[] mouth : found.mouths.subList(0, Math.min(5, found.mouths.size()))) text.append(' ').append(mouth[0]).append(' ').append(mouth[1]).append(' ').append(mouth[2]).append(" (in: ").append(mouth[3]).append("),");
            notes.add(Main.note("OK", text.append(found.mouths.size() > 5 ? " ..." : "").toString()));
        }
        return new LinkedHashMap<>(Map.of("notes", notes));
    }

    /**
     * {@code ^storeys,x,z[,size]}: the highest place of each kind of cave in each storey, and the holes to the sky. The world file has to call its maps
     * {@code hallFloor1}, {@code hallRoof1} and so on, {@code underkind}, {@code abysskind} and {@code skyFloor}.
     */
    static Map<String, Object> storeys(ConfigPack pack, long seed, String[] a) {
        int x0 = Integer.parseInt(a[1]), z0 = Integer.parseInt(a[2]), size = a.length > 3 ? Integer.parseInt(a[3]) : 1500, side = size / STEP;
        if(pack.getContext().get(Landscape.class).relief() == null) pack.getGeneratorProvider().newInstance(pack);
        Map<String, NoiseSampler> maps = pack.getContext().get(Landscape.class).overview().maps();
        List<Map<String, String>> notes = new ArrayList<>();
        for(int storey = 1; maps.containsKey("hallFloor" + storey); storey++) {
            NoiseSampler floor = maps.get("hallFloor" + storey), roof = maps.get("hallRoof" + storey), fluid = maps.get("hallFluid" + storey), kind = maps.get(storey == 3 ? "abysskind" : "underkind");
            Map<Integer, double[]> best = new java.util.TreeMap<>();
            int open = 0, wet = 0;
            for(int i = 0; i < side; i++) for(int j = 0; j < side; j++) {
                double x = x0 + (i - side / 2) * STEP, z = z0 + (j - side / 2) * STEP, top = roof.noise(seed, x, z);
                if(top <= -1000) continue;
                double low = floor.noise(seed, x, z), level = fluid.noise(seed, x, z);
                open++;
                if(level > low) wet++;
                double[] most = best.computeIfAbsent((int) kind.noise(seed, x, z), k -> new double[4]);
                if(top - low > most[0]) System.arraycopy(new double[]{ top - low, x, Math.max(low, level), z }, 0, most, 0, 4);
            }
            notes.add(Main.note("OK", String.format(Locale.ROOT, "storey %d: open under %.1f%% of the land, %.0f%% of it with water or lava", storey, 100.0 * open / side / side, 100.0 * wet / Math.max(1, open))));
            best.forEach((k, b) -> notes.add(Main.note("OK", String.format(Locale.ROOT, "  kind %d: %.0f high at %.0f %.0f %.0f", k, b[0], b[1], b[2] + 1, b[3]))));
        }
        NoiseSampler sky = maps.get("skyFloor");
        StringBuilder holes = new StringBuilder("holes to the sky:");
        List<double[]> seen = new ArrayList<>();
        for(int i = 0; i < side && seen.size() < 14; i++) for(int j = 0; j < side; j++) {
            double x = x0 + (i - side / 2) * STEP, z = z0 + (j - side / 2) * STEP, low = sky.noise(seed, x, z);
            if(low > 9000 || seen.stream().anyMatch(s -> Math.hypot(s[0] - x, s[1] - z) < 90)) continue;
            seen.add(new double[]{ x, z });
            holes.append(String.format(Locale.ROOT, " %.0f %.0f %.0f (kind %.0f),", x, low, z, maps.get("underkind").noise(seed, x, z)));
        }
        notes.add(Main.note("OK", holes.toString()));
        return new LinkedHashMap<>(Map.of("notes", notes));
    }

    private static int[] place(int x0, int z0, int side, int at, double[] low) {
        return new int[]{ x0 + (at / side - side / 2) * STEP, (int) Math.floor(low[at]) + 1, z0 + (at % side - side / 2) * STEP };
    }

    /** A place with the direction in degrees that goes in. */
    private static int[] mouth(int x0, int z0, int side, int at, double[] low, byte[] kind) {
        int[] place = place(x0, z0, side, at, low);
        double dx = 0, dz = 0;
        for(int i = -5; i <= 5; i++) for(int j = -5; j <= 5; j++) {
            int ni = at / side + i, nj = at % side + j;
            if(ni < 0 || nj < 0 || ni >= side || nj >= side || kind[ni * side + nj] != 2) continue;
            dx += i;
            dz += j;
        }
        return new int[]{ place[0], place[1], place[2], (int) Math.round(Math.toDegrees(Math.atan2(-dx, dz))) };
    }

    static Map<String, Object> look(ConfigPack pack, Models models, long seed, String arguments, String[] a, Path out) throws Exception {
        double x = Double.parseDouble(a[1]), y = Double.parseDouble(a[2]), z = Double.parseDouble(a[3]);
        double yaw = Math.toRadians(a.length > 4 ? Double.parseDouble(a[4]) : 0), pitch = Math.toRadians(a.length > 5 ? Double.parseDouble(a[5]) : 6);
        double fov = a.length > 6 ? Double.parseDouble(a[6]) : 80;
        int chunks = a.length > 7 ? Integer.parseInt(a[7]) : 8;
        var scene = Tour.scene(pack, seed, Math.floorDiv((int) Math.floor(x), 16) - chunks / 2, Math.floorDiv((int) Math.floor(z), 16) - chunks / 2, chunks, true);
        var world = scene.world();
        double[] eye = { x - world.minX, y, z - world.minZ };
        String moved = null;
        int ix = (int) Math.floor(eye[0]), iy = (int) Math.floor(y), iz = (int) Math.floor(eye[2]);
        if(iy > world.minY && iy < world.maxY && world.local(ix, iy, iz).canOcclude()) {
            // Nothing is seen from inside of the rock
            int[] free = CaveVisit.nearest(world, ix, iy, iz);
            if(free == null) moved = "the eye is inside of the rock, and there is no cave within 40 blocks";
            else {
                eye = new double[]{ free[0] + 0.5, free[1] + 0.5, free[2] + 0.5 };
                y = eye[1];
                int turn = CaveVisit.view(world, free[0], free[1] - 1, free[2]).yaw();
                yaw = Math.toRadians(turn);
                moved = "that place is inside of the rock: taken from " + (free[0] + world.minX) + " " + free[1] + " " + (free[2] + world.minZ) + " instead, looking " + turn;
            }
        }
        double[] target = { eye[0] - Math.sin(yaw) * Math.cos(pitch), y - Math.sin(pitch), eye[2] + Math.cos(yaw) * Math.cos(pitch) };
        var camera = scene.camera(models, (int) eye[0], (int) eye[2]).torch();
        Path file = out.resolve("in-" + arguments.substring(3).replaceAll("[^0-9A-Za-z-]+", "_") + ".png");
        Pictures.write(camera.perspective(eye, target, fov, 1280, 720, world.size * 0.6, world.size * 3.0), file);
        String water = scene.water();
        var notes = new ArrayList<>(List.of(Main.note(water.startsWith("OK") ? "OK" : "FAIL", "Water that would move: " + (water.startsWith("OK") ? "none" : water))));
        if(moved != null) notes.add(Main.note("WARN", moved));
        return new LinkedHashMap<>(Map.of("image", file.toAbsolutePath().toString(), "notes", notes));
    }
}
