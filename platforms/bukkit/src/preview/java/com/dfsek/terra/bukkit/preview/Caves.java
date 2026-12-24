package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.world.landscape.Landscape;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.IntStream;


/**
 * {@code ^caves,x,z[,size[,lava]]}: which caves a player can get to from which, on foot or swimming, without digging. lava is the storey whose
 * fluid is lava, counted from 0 (2 if it is not said, -1 for none). It reads the maps {@code hallFloor1}, {@code hallRoof1}, {@code hallFluid1}
 * and so on, {@code tunnelFloor}, {@code tunnelRoof} and {@code height}. Draws a map for each storey: every network has a colour.
 */
final class Caves {
    private static final int STEP = 2, HEAD = 2, SKY = 1000;
    /** A player walks or jumps up one block at a time. */
    private static final double CLIMB = STEP + 0.6;

    private final int side, slots, storeys;
    /** The open parts of each column, from below: the floor, the roof and the lowest and highest place a player can be at. */
    private final float[] roof, low, high;
    private final byte[] storey;
    private final int[] parent;

    private Caves(int side, int storeys) {
        this.side = side;
        this.storeys = storeys;
        this.slots = storeys + 1;
        int all = side * side * slots;
        roof = new float[all];
        low = new float[all];
        high = new float[all];
        storey = new byte[all];
        Arrays.fill(storey, (byte) -1);
        parent = new int[all];
    }

    private int root(int i) {
        while(parent[i] != i) i = parent[i] = parent[parent[i]];
        return i;
    }

    private void join(int a, int b) {
        if(storey[a] < 0 || storey[b] < 0) return;
        // They can stand or swim at nearly the same height in both, and there is room for the head between them
        if(low[a] > high[b] + CLIMB || low[b] > high[a] + CLIMB) return;
        if(Math.min(roof[a], roof[b]) - Math.max(low[a], low[b]) < HEAD) return;
        int one = root(a), two = root(b);
        if(one != two) parent[Math.max(one, two)] = Math.min(one, two);
    }

    static Map<String, Object> check(ConfigPack pack, long seed, String[] a, Path out) {
        int x0 = Integer.parseInt(a[1]), z0 = Integer.parseInt(a[2]), size = a.length > 3 ? Integer.parseInt(a[3]) : 2000, side = size / STEP;
        int lava = a.length > 4 ? Integer.parseInt(a[4]) : 2;
        if(!pack.getContext().has(Landscape.class)) return Map.of("notes", List.of(Main.note("FAIL", "The pack has no world file")));
        if(pack.getContext().get(Landscape.class).relief() == null) pack.getGeneratorProvider().newInstance(pack);
        Map<String, NoiseSampler> maps = pack.getContext().get(Landscape.class).overview().maps();
        int count = 0;
        while(maps.containsKey("hallFloor" + (count + 1))) count++;
        if(count == 0 || !maps.containsKey("height")) return Map.of("notes", List.of(Main.note("FAIL", "The world file needs the maps height, hallFloor1 and hallRoof1")));
        int storeys = count;
        NoiseSampler[] floors = new NoiseSampler[count + 1], roofs = new NoiseSampler[count + 1], fluids = new NoiseSampler[count + 1];
        for(int s = 0; s < count; s++) {
            floors[s] = maps.get("hallFloor" + (s + 1));
            roofs[s] = maps.get("hallRoof" + (s + 1));
            fluids[s] = maps.get("hallFluid" + (s + 1));
        }
        floors[count] = maps.get("tunnelFloor");
        roofs[count] = maps.get("tunnelRoof");
        NoiseSampler ground = maps.get("height"), kinds = maps.get("underkind");
        var caves = new Caves(side, storeys);
        byte[] kind = new byte[side * side];
        boolean[] mouth = new boolean[side * side * caves.slots];

        int tiles = (side + 15) / 16;
        IntStream.range(0, tiles * tiles).parallel().forEach(tile -> {
            for(int k = 0; k < 256; k++) {
                int i = tile / tiles * 16 + k / 16, j = tile % tiles * 16 + k % 16;
                if(i >= side || j >= side) continue;
                double x = x0 + (i - side / 2) * STEP, z = z0 + (j - side / 2) * STEP, land = ground.noise(seed, x, z);
                if(kinds != null) kind[i * side + j] = (byte) kinds.noise(seed, x, z);
                int first = (i * side + j) * caves.slots, used = 0;
                for(int s = 0; s <= storeys; s++) {
                    if(roofs[s] == null || floors[s] == null) continue;
                    double top = roofs[s].noise(seed, x, z), from = floors[s].noise(seed, x, z);
                    if(top <= -1000 || from >= 9000 || top - from < HEAD || from >= land - 0.5) continue;
                    boolean open = top >= land - 0.5;
                    double water = fluids[s] == null ? -1000 : fluids[s].noise(seed, x, z);
                    // Nobody walks in lava, but a bank or an island over it counts
                    if(s == lava && water > from) continue;
                    if(open) top = SKY;
                    double up = Math.max(from, Math.min(water, top - 1));
                    // One that opens into another is the same room
                    int at = first;
                    for(; at < first + used; at++) if(from <= caves.roof[at] && top >= caves.low[at]) break;
                    if(at < first + used) {
                        caves.roof[at] = Math.max(caves.roof[at], (float) top);
                        caves.high[at] = Math.max(caves.low[at] > from ? caves.low[at] : (float) from, Math.max(caves.high[at] <= caves.low[at] ? -1000 : caves.high[at], water > from ? (float) up : -1000));
                        caves.low[at] = Math.min(caves.low[at], (float) from);
                    } else {
                        caves.roof[at] = (float) top;
                        caves.low[at] = (float) from;
                        caves.high[at] = (float) up;
                        caves.storey[at] = (byte) s;
                        used++;
                    }
                    if(open && land - from < 5) mouth[at] = true;
                }
            }
        });
        Main.step("read the caves");
        for(int i = 0; i < caves.parent.length; i++) caves.parent[i] = i;
        for(int i = 0; i < side; i++) for(int j = 0; j < side; j++) for(int s = 0, at = (i * side + j) * caves.slots; s < caves.slots; s++) for(int t = 0; t < caves.slots; t++) {
            if(j + 1 < side) caves.join(at + s, at + caves.slots + t);
            if(i + 1 < side) caves.join(at + s, at + side * caves.slots + t);
        }
        return caves.tell(x0, z0, size, kind, mouth, out);
    }

    private Map<String, Object> tell(int x0, int z0, int size, byte[] kind, boolean[] mouth, Path out) {
        Map<Integer, int[]> nets = new LinkedHashMap<>();
        Map<Integer, TreeSet<Integer>> kinds = new LinkedHashMap<>();
        int all = 0;
        int[] roots = new int[parent.length];
        for(int i = 0; i < parent.length; i++) {
            if(storey[i] < 0) continue;
            int column = i / slots, x = column / side, z = column % side;
            // cells, places at the edge, mouths, first cell, storeys as bits
            int[] net = nets.computeIfAbsent(roots[i] = root(i), k -> new int[5]);
            if(net[0]++ == 0) net[3] = i;
            if(x < 2 || z < 2 || x > side - 3 || z > side - 3) net[1]++;
            if(mouth[i]) net[2]++;
            net[4] |= 1 << storey[i];
            kinds.computeIfAbsent(roots[i], k -> new TreeSet<>()).add((int) kind[column]);
            all++;
        }
        List<Map<String, String>> notes = new ArrayList<>();
        if(all == 0) return new LinkedHashMap<>(Map.of("notes", List.of(Main.note("FAIL", "There are no caves here"))));
        var order = nets.entrySet().stream().sorted((p, q) -> q.getValue()[0] - p.getValue()[0]).toList();
        int[] main = order.getFirst().getValue();
        double share = 100.0 * main[0] / all;
        notes.add(Main.note(share >= 95 ? "OK" : "FAIL", String.format(Locale.ROOT, "one network has %.1f%% of all the room under %d blocks of land; kinds in it: %s; ways out to the sky: %s", share, size,
            kinds.get(order.getFirst().getKey()), main[2] > 0 ? main[2] * STEP * STEP + " blocks of ground lead out" : "none")));
        // What the edge of the area cuts can go on outside of it. A hollow of a few blocks is no cave.
        int least = 60 / STEP / STEP * 4;
        var cut = order.stream().skip(1).filter(e -> e.getValue()[1] > 0 && e.getValue()[0] >= least).toList();
        var alone = order.stream().skip(1).filter(e -> e.getValue()[1] == 0 && e.getValue()[0] >= least).toList();
        // One with a mouth is reached over the land. Only what has none is lost to a player who does not dig
        var closed = alone.stream().filter(e -> e.getValue()[2] == 0).toList();
        int lost = closed.stream().mapToInt(e -> e.getValue()[0]).sum(), outside = alone.size() - closed.size();
        notes.add(Main.note("OK", outside + " caves join no other but open to the sky; " + cut.size() + " more are cut by the edge of the area"));
        notes.add(Main.note(100.0 * lost / all < 0.5 ? "OK" : "FAIL", String.format(Locale.ROOT, "%d caves have no way in at all: %.2f%% of the room", closed.size(), 100.0 * lost / all)));
        for(var e : closed.subList(0, Math.min(10, closed.size()))) {
            int[] net = e.getValue();
            int column = net[3] / slots;
            notes.add(Main.note("WARN", String.format(Locale.ROOT, "  closed: %d blocks of floor at %d %d %d, %s, kinds %s", net[0] * STEP * STEP, x0 + (column / side - side / 2) * STEP, (int) Math.floor(high[net[3]]) + 1,
                z0 + (column % side - side / 2) * STEP, names(net[4]), kinds.get(e.getKey()))));
        }
        for(int s = 0; s < slots; s++) notes.add(Main.note("OK", widths(s)));
        int biggest = order.getFirst().getKey();
        BufferedImage image = new BufferedImage(side * slots, side, BufferedImage.TYPE_INT_RGB);
        for(int i = 0; i < parent.length; i++) {
            if(storey[i] < 0) continue;
            int column = i / slots, colour = roots[i] == biggest ? high[i] > low[i] ? 0x3C78C8 : 0xC8C8C8 : java.awt.Color.HSBtoRGB(roots[i] * 0.618034f % 1, 0.85f, 1);
            image.setRGB(storey[i] * side + column / side, column % side, mouth[i] ? 0xFFFFFF : colour);
        }
        Path file = out.resolve("caves-" + x0 + "-" + z0 + "-" + size + ".png");
        Pictures.write(image, file);
        var found = new LinkedHashMap<String, Object>();
        found.put("notes", notes);
        found.put("image", file.toString());
        return found;
    }

    private String names(int bits) {
        var names = new ArrayList<String>();
        for(int s = 0; s < slots; s++) if((bits >> s & 1) != 0) names.add(name(s));
        return String.join(" and ", names);
    }

    private String name(int s) {
        return s == storeys ? "tunnels" : "storey " + (s + 1);
    }

    /** How wide and high the ways are: at the places that are farther from the walls than all around them. */
    private String widths(int s) {
        int[] far = new int[side * side];
        float[] room = new float[side * side];
        for(int c = 0; c < far.length; c++) for(int t = 0; t < slots; t++) if(storey[c * slots + t] == s) {
            far[c] = 1 << 20;
            room[c] = Math.max(room[c], Math.min(roof[c * slots + t], 400) - high[c * slots + t]);
        }
        // Distance to the wall, 10 for a step and 14 for a diagonal
        for(int way = 0; way < 2; way++) for(int k = 0; k < far.length; k++) {
            int c = way == 0 ? k : far.length - 1 - k, x = c / side, z = c % side, d = way == 0 ? -1 : 1;
            if(far[c] == 0) continue;
            int best = far[c];
            if(x + d >= 0 && x + d < side) {
                best = Math.min(best, far[c + d * side] + 10);
                if(z > 0) best = Math.min(best, far[c + d * side - 1] + 14);
                if(z < side - 1) best = Math.min(best, far[c + d * side + 1] + 14);
            }
            if(z + d >= 0 && z + d < side) best = Math.min(best, far[c + d] + 10);
            far[c] = best;
        }
        List<Integer> wide = new ArrayList<>();
        List<Float> tall = new ArrayList<>();
        for(int x = 2; x < side - 2; x++) for(int z = 2; z < side - 2; z++) {
            int c = x * side + z;
            if(far[c] == 0) continue;
            // The middle of a way has nothing deeper within its own width: a nook in the wall has
            boolean middle = true;
            int look = Math.max(2, far[c] / 10);
            for(int i = Math.max(0, x - look); i <= Math.min(side - 1, x + look) && middle; i++)
                for(int j = Math.max(0, z - look); j <= Math.min(side - 1, z + look); j++) if(far[i * side + j] > far[c] + 4 && (i - x) * (i - x) + (j - z) * (j - z) <= look * look) {
                    middle = false;
                    break;
                }
            if(!middle) continue;
            wide.add(far[c] * 2 * STEP / 10 - STEP);
            tall.add(room[c]);
        }
        if(wide.isEmpty()) return name(s) + ": nothing here";
        wide.sort(null);
        tall.sort(null);
        return String.format(Locale.ROOT, "%s: ways %d blocks wide and %.0f high in the middle of the list; a tenth narrower than %d, a tenth wider than %d", name(s), wide.get(wide.size() / 2), tall.get(tall.size() / 2),
            wide.get(wide.size() / 10), wide.get(wide.size() * 9 / 10));
    }
}
