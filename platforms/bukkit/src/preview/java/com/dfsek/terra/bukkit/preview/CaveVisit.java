package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;


/**
 * {@code ^visit,x,z[,chunks[,photos]]}: walks through the caves of an area. It finds the places with the longest view by itself, takes a
 * picture of each on one sheet, and says for every 32 blocks of height how much of the floor has plants, water and light.
 */
final class CaveVisit {
    /** How far under the land a floor is before it counts as one of a cave. */
    private static final int COVER = 8, BAND = 32;

    /** Where to stand, the way to look at in degrees, how far one sees there. */
    record Spot(int x, int y, int z, int yaw, double view) {
    }

    private CaveVisit() {
    }

    private static boolean open(BlockState state) {
        return !state.canOcclude() && state.getFluidState().isEmpty();
    }

    /** The best view from a block: all around, and most of all where it is the longest. */
    static Spot view(PreviewWorld world, int x, int y, int z) {
        double most = 0, sum = 0;
        int best = 0;
        for(int turn = 0; turn < 16; turn++) {
            double yaw = turn * Math.PI / 8, dx = -Math.sin(yaw), dz = Math.cos(yaw);
            int far = 1;
            while(far < 48) {
                int px = (int) Math.floor(x + 0.5 + dx * far), pz = (int) Math.floor(z + 0.5 + dz * far);
                if(px < 1 || pz < 1 || px >= world.size - 1 || pz >= world.size - 1 || !open(world.local(px, y + 1, pz))) break;
                far++;
            }
            sum += far;
            if(far > most) {
                most = far;
                best = turn;
            }
        }
        return new Spot(x, y, z, (int) (best * 22.5), most + sum / 16);
    }

    /** The open place nearest to one inside of the rock, or null. */
    static int[] nearest(PreviewWorld world, int x, int y, int z) {
        int[] found = null;
        double least = 40 * 40;
        for(int i = -40; i <= 40; i++) for(int k = -40; k <= 40; k++) for(int j = -20; j <= 20; j++) {
            double away = i * i + k * k + j * j * 2;
            if(away >= least || x + i < 1 || z + k < 1 || x + i >= world.size - 1 || z + k >= world.size - 1 || y + j - 1 <= world.minY || y + j + 1 >= world.maxY) continue;
            if(!world.local(x + i, y + j, z + k).isAir() || !world.local(x + i, y + j + 1, z + k).isAir() || !world.local(x + i, y + j - 1, z + k).isAir()) continue;
            least = away;
            found = new int[]{ x + i, y + j, z + k };
        }
        return found;
    }

    static Map<String, Object> walk(ConfigPack pack, Models models, long seed, String[] a, Path out) throws Exception {
        int x0 = Integer.parseInt(a[1]), z0 = Integer.parseInt(a[2]), chunks = a.length > 3 ? Integer.parseInt(a[3]) : 12, photos = a.length > 4 ? Integer.parseInt(a[4]) : 6;
        var scene = Tour.scene(pack, seed, Math.floorDiv(x0, 16) - chunks / 2, Math.floorDiv(z0, 16) - chunks / 2, chunks, true);
        var world = scene.world();
        int size = world.size, tall = world.maxY - world.minY, bands = tall / BAND + 1;
        byte[] light = light(world);
        // For each band: floor, with a plant, under water, without any light, places to stand
        int[][] counts = new int[bands][5];
        List<Map<String, Integer>> kinds = IntStream.range(0, bands).<Map<String, Integer>>mapToObj(i -> new HashMap<>()).toList();
        List<Spot> spots = new ArrayList<>();
        for(int x = 0; x < size; x++) for(int z = 0; z < size; z++) {
            int top = Math.min(world.ground[x + z * size] - COVER, world.maxY - 4);
            for(int y = world.minY + 1; y < top; y++) {
                BlockState above = world.local(x, y, z);
                if(above.canOcclude() || !world.local(x, y - 1, z).canOcclude()) continue;
                int band = (y - world.minY) / BAND;
                int[] count = counts[band];
                count[0]++;
                boolean wet = !above.getFluidState().isEmpty();
                if(wet) count[2]++;
                if(!above.isAir()) {
                    String name = BuiltInRegistries.BLOCK.getKey(above.getBlock()).getPath();
                    kinds.get(band).merge(name, 1, Integer::sum);
                    if(!name.equals("water") && !name.equals("lava")) count[1]++;
                }
                if(light[(y - world.minY) * size * size + x + z * size] == 0) count[3]++;
                if((x & 3) == 0 && (z & 3) == 0 && !wet && open(world.local(x, y + 1, z)) && open(world.local(x, y + 2, z))) {
                    count[4]++;
                    spots.add(new Spot(x, y, z, 0, 0));
                }
            }
        }
        List<Map<String, String>> notes = new ArrayList<>();
        if(spots.isEmpty()) return new LinkedHashMap<>(Map.of("notes", List.of(Main.note("WARN", "there are no caves to stand in"))));
        for(int band = bands - 1; band >= 0; band--) {
            int[] count = counts[band];
            if(count[0] < 200) continue;
            String most = kinds.get(band).entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(7)
                .map(e -> e.getKey() + " " + e.getValue()).reduce((p, q) -> p + ", " + q).orElse("nothing");
            notes.add(Main.note(count[1] < count[0] * 0.05 ? "WARN" : "OK", "y %d to %d: %d blocks of floor, %d%% with a plant or stone on it, %d%% under water, %d%% without light: %s".formatted(
                world.minY + band * BAND, world.minY + band * BAND + BAND - 1, count[0], Math.round(100.0 * count[1] / count[0]), Math.round(100.0 * count[2] / count[0]),
                Math.round(100.0 * count[3] / count[0]), most)));
        }
        notes.addAll(ores(world));
        notes.add(reached(world));
        List<Spot> best = spots.parallelStream().map(s -> view(world, s.x, s.y, s.z)).sorted(Comparator.comparingDouble(Spot::view).reversed().thenComparingInt(Spot::x).thenComparingInt(Spot::z)).toList();
        long used = Arrays.stream(counts).filter(c -> c[4] > 20).count();
        int each = (int) Math.max(1, Math.ceilDiv(photos, Math.max(1, used)));
        int[] taken = new int[bands];
        List<Spot> chosen = new ArrayList<>();
        // The same number for each height first, then the best of what is left
        for(int round = 0; round < 2; round++) for(Spot spot : best) {
            int band = (spot.y - world.minY) / BAND;
            if(chosen.size() >= photos || round == 0 && taken[band] >= each) continue;
            if(chosen.stream().anyMatch(o -> Math.hypot(o.x - spot.x, o.z - spot.z) < 44 && Math.abs(o.y - spot.y) < 20)) continue;
            chosen.add(spot);
            taken[band]++;
        }
        chosen.sort(Comparator.comparingInt(Spot::y).reversed());
        int wide = 800, high = 450, across = chosen.size() == 1 ? 1 : 2;
        BufferedImage sheet = new BufferedImage(wide * across, high * Math.ceilDiv(chosen.size(), across), BufferedImage.TYPE_INT_RGB);
        var g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        for(int i = 0; i < chosen.size(); i++) {
            Spot spot = chosen.get(i);
            double yaw = Math.toRadians(spot.yaw), pitch = Math.toRadians(8);
            double[] eye = { spot.x + 0.5, spot.y + 1.62, spot.z + 0.5 };
            double[] target = { eye[0] - Math.sin(yaw) * Math.cos(pitch), eye[1] - Math.sin(pitch), eye[2] + Math.cos(yaw) * Math.cos(pitch) };
            g.drawImage(scene.camera(models, spot.x, spot.z).torch().perspective(eye, target, 80, wide, high, size * 0.6, size * 3.0), i % across * wide, i / across * high, null);
            String text = (spot.x + world.minX) + " " + spot.y + " " + (spot.z + world.minZ) + "  looking " + spot.yaw;
            g.setColor(Color.BLACK);
            g.fillRect(i % across * wide, i / across * high, g.getFontMetrics().stringWidth(text) + 12, 26);
            g.setColor(Color.WHITE);
            g.drawString(text, i % across * wide + 6, i / across * high + 19);
        }
        g.dispose();
        Path file = out.resolve("visit-" + x0 + "-" + z0 + ".png");
        Pictures.write(sheet, file);
        return new LinkedHashMap<>(Map.of("image", file.toAbsolutePath().toString(), "notes", notes));
    }

    /** How much of the rock one sees in the caves is ore, and which. */
    private static List<Map<String, String>> ores(PreviewWorld world) {
        int size = world.size, bands = (world.maxY - world.minY) / BAND + 1;
        int[] seen = new int[bands];
        List<Map<String, Integer>> kinds = IntStream.range(0, bands).<Map<String, Integer>>mapToObj(i -> new java.util.TreeMap<>()).toList();
        for(int x = 1; x < size - 1; x++) for(int z = 1; z < size - 1; z++) {
            int top = Math.min(world.ground[x + z * size] - COVER, world.maxY - 4);
            for(int y = world.minY + 1; y < top; y++) {
                BlockState state = world.local(x, y, z);
                if(!state.canOcclude() || world.local(x + 1, y, z).canOcclude() && world.local(x - 1, y, z).canOcclude() && world.local(x, y, z + 1).canOcclude() &&
                    world.local(x, y, z - 1).canOcclude() && world.local(x, y + 1, z).canOcclude() && world.local(x, y - 1, z).canOcclude()) continue;
                int band = (y - world.minY) / BAND;
                seen[band]++;
                String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
                if(name.endsWith("_ore")) kinds.get(band).merge(name.replace("deepslate_", "").replace("_ore", ""), 1, Integer::sum);
            }
        }
        List<Map<String, String>> notes = new ArrayList<>();
        for(int band = bands - 1; band >= 0; band--) {
            if(seen[band] < 500) continue;
            double share = 100.0 * kinds.get(band).values().stream().mapToInt(i -> i).sum() / seen[band];
            notes.add(Main.note(share < 1 ? "WARN" : "OK", "y %d to %d: %.2f%% of the rock in sight is ore: %s".formatted(world.minY + band * BAND, world.minY + band * BAND + BAND - 1, share, kinds.get(band))));
        }
        return notes;
    }

    private static boolean rock(PreviewWorld world, int at) {
        return world.blocks[at] != 0 && (States.flags(world.blocks[at]) & States.OCCLUDES) != 0;
    }

    /** How much of all the open room under the land one gets to from the sky, by any way, also through water. */
    private static Map<String, String> reached(PreviewWorld world) {
        int size = world.size, area = size * size, tall = world.maxY - world.minY;
        var passed = new java.util.BitSet(area * tall);
        var next = new it.unimi.dsi.fastutil.ints.IntArrayList();
        int all = 0, found = 0;
        for(int i = 0; i < area * tall; i++) {
            if(rock(world, i)) continue;
            int column = i % area, x = column % size, z = column / size;
            boolean under = i / area + world.minY <= world.ground[column];
            if(under) all++;
            // From the sky; and what the edge of the square cuts may well lead out beyond it
            if(under && x > 0 && z > 0 && x < size - 1 && z < size - 1) continue;
            passed.set(i);
            if(under) found++;
            next.add(i);
        }
        while(!next.isEmpty()) {
            int i = next.removeInt(next.size() - 1), x = i % size, z = i / size % size, y = i / area;
            for(int side = 0; side < 6; side++) {
                int nx = x + (side == 0 ? 1 : side == 1 ? -1 : 0), nz = z + (side == 2 ? 1 : side == 3 ? -1 : 0), ny = y + (side == 4 ? 1 : side == 5 ? -1 : 0);
                if(nx < 0 || nz < 0 || ny < 0 || nx >= size || nz >= size || ny >= tall) continue;
                int to = ny * area + nz * size + nx;
                if(passed.get(to) || rock(world, to)) continue;
                passed.set(to);
                found++;
                next.add(to);
            }
        }
        int lost = 0;
        while(lost < area * tall && (passed.get(lost) || rock(world, lost) || lost / area + world.minY > world.ground[lost % area])) lost++;
        double share = 100.0 * found / Math.max(1, all);
        return Main.note(share > 97 ? "OK" : "WARN", "%.1f%% of the %d blocks of room under the land, every kind of cave counted, are reached from the sky or go on outside of the area%s".formatted(share, all,
            lost == area * tall ? "" : "; one that is closed: " + (lost % size + world.minX) + " " + (lost / area + world.minY) + " " + (lost / size % size + world.minZ)));
    }

    /** The light of the blocks that shine, as the game spreads it. That of the sky is left out. */
    private static byte[] light(PreviewWorld world) {
        int size = world.size, area = size * size, tall = world.maxY - world.minY;
        byte[] light = new byte[area * tall];
        List<List<Integer>> levels = new ArrayList<>();
        for(int i = 0; i < 16; i++) levels.add(new ArrayList<>());
        for(int i = 0; i < light.length; i++) {
            if(world.blocks[i] == 0) continue;
            int level = world.local(i % size, i / area + world.minY, i / size % size).getLightEmission();
            if(level == 0) continue;
            light[i] = (byte) level;
            levels.get(level).add(i);
        }
        for(int level = 15; level > 1; level--) for(int i : levels.get(level)) {
            if(light[i] != level) continue;
            int x = i % size, z = i / size % size, y = i / area;
            for(int side = 0; side < 6; side++) {
                int nx = x + (side == 0 ? 1 : side == 1 ? -1 : 0), nz = z + (side == 2 ? 1 : side == 3 ? -1 : 0), ny = y + (side == 4 ? 1 : side == 5 ? -1 : 0);
                if(nx < 0 || nz < 0 || ny < 0 || nx >= size || nz >= size || ny >= tall) continue;
                int next = ny * area + nz * size + nx;
                if(light[next] >= level - 1 || world.blocks[next] != 0 && world.local(nx, ny + world.minY, nz).canOcclude()) continue;
                light[next] = (byte) (level - 1);
                levels.get(level - 1).add(next);
            }
        }
        return light;
    }
}
