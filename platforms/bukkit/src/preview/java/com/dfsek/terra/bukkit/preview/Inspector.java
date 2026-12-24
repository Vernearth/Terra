package com.dfsek.terra.bukkit.preview;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.IntStream;


/** Looks for what is wrong in a landscape: every rule comes from a mistake that a person had to point out once. */
final class Inspector {
    /** A place worth looking at. reach is how large it is, in blocks. */
    record Place(String rule, String text, int x, int y, int z, int reach, double how, boolean wrong) {
    }

    private static final int NEAR = 48;

    private final PreviewWorld world;
    private final String[] biomes;
    private final JsonObject taste;
    private final int size;
    /** Height of the highest water of a column, or Integer.MIN_VALUE. */
    final int[] water;
    private final List<Place> places = new ArrayList<>();

    Inspector(PreviewWorld world, String[] biomes) throws Exception {
        this.world = world;
        this.biomes = biomes;
        this.size = world.size;
        String file = System.getProperty("preview.taste");
        this.taste = file == null ? new JsonObject() : JsonParser.parseString(Files.readString(Path.of(file))).getAsJsonObject();
        this.water = new int[size * size];
        Arrays.fill(water, Integer.MIN_VALUE);
        int[] highest = world.highest(States.WATER);
        for(int i = 0; i < water.length; i++) if(highest[i] > world.ground[i]) water[i] = highest[i];
    }

    List<Place> places(BufferedImage map) {
        towers();
        walls();
        rises();
        rivers();
        steps();
        blocks();
        borders(map);
        trunks();
        shows();
        return places;
    }

    private int at(int x, int z) {
        return Math.clamp(x, 0, size - 1) + Math.clamp(z, 0, size - 1) * size;
    }

    /** Ground or water, whichever is higher. */
    private int surface(int x, int z) {
        int i = at(x, z);
        return Math.max(world.ground[i], water[i]);
    }

    private Set<String> except(String rule) {
        Set<String> found = new HashSet<>();
        if(taste.has(rule) && taste.getAsJsonObject(rule).has("except")) for(JsonElement e : taste.getAsJsonObject(rule).getAsJsonArray("except")) found.add(e.getAsString());
        return found;
    }

    private double number(String rule, String key, double otherwise) {
        return taste.has(rule) && taste.getAsJsonObject(rule).has(key) ? taste.getAsJsonObject(rule).get(key).getAsDouble() : otherwise;
    }

    /** The worst of each neighbourhood, and how many columns break the rule in all. */
    private void report(String rule, String text, double[] how, int reach) {
        List<Integer> worst = new ArrayList<>();
        int columns = 0;
        Integer[] order = IntStream.range(0, how.length).filter(i -> how[i] > 0).boxed().toArray(Integer[]::new);
        columns = order.length;
        // A few columns are a boulder or a corner
        if(columns < 20) return;
        Arrays.sort(order, Comparator.comparingDouble(i -> -how[i]));
        for(int i : order) {
            if(worst.size() >= 40) break;
            boolean apart = true;
            for(int other : worst) apart &= Math.hypot(i % size - other % size, i / size - other / size) > NEAR * 1.5;
            if(apart) worst.add(i);
        }
        int first = worst.getFirst();
        places.add(new Place(rule, String.format(Locale.ROOT, text, how[first]) + ": " + worst.size() + (worst.size() >= 40 ? " or more" : "") + " places, " + columns + " columns", first % size, surface(first % size, first / size),
            first / size, reach > 0 ? reach : (int) Math.clamp(how[first], 24, 140), how[first], true));
    }

    /** Water high up with nothing behind it. At the edge of a real fall half of the directions are land. */
    private void towers() {
        double[] how = new double[size * size];
        IntStream.range(30, size - 30).parallel().forEach(z -> { for(int x = 30; x < size - 30; x++) {
            int y = water[at(x, z)];
            if(y < 64) continue;
            int open = 0, drop = Integer.MAX_VALUE;
            for(int turn = 0; turn < 16; turn++) {
                double a = turn * Math.PI / 8;
                int high = Integer.MIN_VALUE;
                for(int far = 12; far <= 28; far += 4) high = Math.max(high, surface(x + (int) Math.round(Math.cos(a) * far), z + (int) Math.round(Math.sin(a) * far)));
                if(high < y - 9) {
                    open++;
                    drop = Math.min(drop, y - high);
                }
            }
            if(open >= 11) how[at(x, z)] = drop;
        } });
        report("loose water", "water stands %.0f blocks above everything around it", how, 0);
    }

    /** Long, high and hardly thick. */
    private void walls() {
        Set<String> except = except("thin");
        double most = number("thin", "most", 24);
        double[] how = new double[size * size];
        int[][] ways = { { 1, 0 }, { 0, 1 }, { 1, 1 }, { 1, -1 } };
        IntStream.range(12, size - 12).parallel().forEach(z -> { for(int x = 12; x < size - 12; x++) {
            int y = world.ground[at(x, z)];
            if(y < 63 || except.contains(biomes[at(x, z)])) continue;
            for(int[] way : ways) {
                int one = Integer.MAX_VALUE, other = Integer.MAX_VALUE;
                for(int far = 1; far <= 4; far++) {
                    one = Math.min(one, world.ground[at(x + way[0] * far, z + way[1] * far)]);
                    other = Math.min(other, world.ground[at(x - way[0] * far, z - way[1] * far)]);
                }
                int stands = y - Math.max(one, other);
                if(stands < most) continue;
                // Along it the wall goes on
                int along = 0;
                for(int far = -8; far <= 8; far++) if(Math.abs(world.ground[at(x - way[1] * far, z + way[0] * far)] - y) < 6) along++;
                if(along >= 9) how[at(x, z)] = Math.max(how[at(x, z)], stands);
            }
        } });
        report("thin wall", "a wall %.0f blocks high and less than 8 thick", how, 0);
    }

    private void rises() {
        Set<String> except = except("wall");
        double most = number("wall", "most", 90);
        int within = (int) number("wall", "within", 40);
        double[] how = new double[size * size];
        IntStream.range(0, size / 2).parallel().forEach(row -> { for(int x = 0, z = row * 2; x < size; x += 2) {
            int y = world.ground[at(x, z)], high = y;
            if(except.contains(biomes[at(x, z)])) continue;
            for(int turn = 0; turn < 8; turn++) {
                double a = turn * Math.PI / 4;
                for(int far = 8; far <= within; far += 8) {
                    int bx = x + (int) (Math.cos(a) * far), bz = z + (int) (Math.sin(a) * far);
                    if(bx >= 0 && bz >= 0 && bx < size && bz < size) high = Math.max(high, world.ground[at(bx, bz)]);
                }
            }
            if(high - Math.max(y, 62) > most) how[at(x, z)] = high - Math.max(y, 62);
        } });
        report("too high", "%.0f blocks up within " + within + " (the most is " + (int) most + ")", how, 0);
    }

    /** Wood that does not reach the ground: trees that touch it nowhere, and upright trunks that stop above a plant or in the air. Roots and leaning trunks may. */
    private void trunks() {
        Set<String> except = except("trunks");
        int layer = size * size;
        var seen = new java.util.BitSet(world.blocks.length);
        var todo = new it.unimi.dsi.fastutil.ints.IntArrayList();
        int loose = 0, hanging = 0, roots = 0;
        Map<String, Integer> under = new HashMap<>();
        int[] first = null;
        for(int start = 0; start < world.blocks.length; start++) {
            if((States.flags(world.blocks[start]) & States.LOG) == 0 || seen.get(start)) continue;
            seen.set(start);
            todo.add(start);
            int wood = 0, low = start;
            boolean stands = false, cut = false;
            while(!todo.isEmpty()) {
                int block = todo.popInt(), y = block / layer + world.minY, z = block % layer / size, x = block % size;
                wood++;
                if(block / layer < low / layer) low = block;
                cut |= x < 2 || z < 2 || x > size - 3 || z > size - 3;
                int below = world.flags(x, y - 1, z);
                if((below & States.OCCLUDES) != 0 && (below & States.LOG) == 0) stands = true;
                else if((below & (States.LOG | States.LEAVES | States.FLUID)) == 0 && near(x, y - 1, z)) {
                    boolean upright = true;
                    for(int up = 1; up <= 3; up++) upright &= (world.flags(x, y + up, z) & States.LOG) != 0;
                    String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(world.local(x, y - 1, z).getBlock()).getPath();
                    if(!upright) roots++;
                    else if(!except.contains(name)) {
                        hanging++;
                        under.merge(name, 1, Integer::sum);
                        if(first == null) first = new int[]{ x, y, z };
                    }
                }
                for(int dy = -1; dy <= 1; dy++) for(int dz = -1; dz <= 1; dz++) for(int dx = -1; dx <= 1; dx++) {
                    if((world.flags(x + dx, y + dy, z + dz) & States.LOG) == 0) continue;
                    int next = block + dy * layer + dz * size + dx;
                    if(seen.get(next)) continue;
                    seen.set(next);
                    todo.add(next);
                }
            }
            if(stands || cut || wood < 4 || !near(low % size, low / layer + world.minY - 1, low % layer / size)) continue;
            if(loose++ == 0) first = new int[]{ low % size, low / layer + world.minY, low % layer / size };
        }
        if(first == null) return;
        String kinds = under.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(6).map(e -> e.getKey() + " " + e.getValue()).collect(java.util.stream.Collectors.joining(", "));
        places.add(new Place("trunk off the ground", loose + " trees touch the ground nowhere; " + hanging + " blocks of upright trunk stop above it (" + kinds + "); " + roots + " roots and leaning blocks have a plant or air under them, that is no mistake",
            first[0], first[1], first[2], 12, loose + hanging, true));
    }

    /** Whether a place is just over the land as it was before the plants. What hangs in a cave is something else. */
    private boolean near(int x, int y, int z) {
        if(x < 0 || z < 0 || x >= size || z >= size) return false;
        int over = y - world.ground[at(x, z)];
        return over > 0 && over < 4;
    }

    /** Rivers that end without reaching the sea or a lake. */
    private void rivers() {
        // Under an arch or a crown nobody sees the river from above, and a lake of the world file is no river however long it is
        int[] water = this.water.clone();
        boolean[] lake = new boolean[size * size];
        var context = world.getPack().getContext();
        var maps = context.has(com.dfsek.terra.api.world.landscape.Landscape.class) ? context.get(com.dfsek.terra.api.world.landscape.Landscape.class).overview().maps() : Map.<String, com.dfsek.terra.api.noise.NoiseSampler>of();
        var pools = maps.get("pools");
        var rivers = maps.get("water");
        IntStream.range(0, size).parallel().forEach(z -> { for(int x = 0; x < size; x++) {
            int i = z * size + x;
            if(pools != null) lake[i] = pools.noise(world.getSeed(), world.minX + x, world.minZ + z) > 0;
            if(rivers == null || water[i] >= 62) continue;
            double level = rivers.noise(world.getSeed(), world.minX + x, world.minZ + z);
            if(level > 0) water[i] = (int) Math.ceil(level);
        } });
        int[] part = new int[size * size];
        List<int[]> ends = new ArrayList<>();
        int number = 0;
        for(int start = 0; start < part.length; start++) {
            if(part[start] != 0 || water[start] < 63) continue;
            number++;
            ArrayDeque<Integer> todo = new ArrayDeque<>(List.of(start));
            part[start] = number;
            int count = 0, lowest = start, minX = size, maxX = 0, minZ = size, maxZ = 0, wide = 0;
            boolean sea = false;
            List<Integer> cells = new ArrayList<>();
            while(!todo.isEmpty()) {
                int i = todo.poll(), x = i % size, z = i / size;
                count++;
                if(water[i] < water[lowest]) lowest = i;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
                cells.add(i);
                for(int[] side : new int[][]{ { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 }, { 1, 1 }, { -1, 1 }, { 1, -1 }, { -1, -1 } }) { // a brook of one block goes on at a corner
                    int bx = x + side[0], bz = z + side[1];
                    if(bx < 0 || bz < 0 || bx >= size || bz >= size) continue;
                    int near = at(bx, bz);
                    if(water[near] < 0) continue;
                    if(water[near] <= 62) sea = true;
                    else if(part[near] == 0) {
                        part[near] = number;
                        todo.add(near);
                    }
                }
            }
            int length = Math.max(maxX - minX, maxZ - minZ);
            // Where it goes to: the water of its lowest part has to be a lake, or go on where nobody looked
            boolean leaves = false;
            for(int i : cells) {
                if(water[i] > water[lowest] + 1) continue;
                sea |= lake[i];
                int x = i % size, z = i / size, free = 0;
                leaves |= x < 3 || z < 3 || x > size - 4 || z > size - 4;
                while(free < 20 && x - free > 0 && z - free > 0 && x + free < size - 1 && z + free < size - 1 && water[at(x - free, z)] >= 62 && water[at(x + free, z)] >= 62 && water[at(x, z - free)] >= 62 && water[at(x, z + free)] >= 62) free++;
                wide = Math.max(wide, free);
            }
            if(!leaves && !sea && wide < 17 && length > 50) ends.add(new int[]{ lowest, length, count });
        }
        if(ends.isEmpty()) return;
        ends.sort(Comparator.comparingInt(e -> -e[1]));
        int[] worst = ends.getFirst();
        places.add(new Place("river without an end", "a river " + worst[1] + " blocks long does not reach a lake or the sea: " + ends.size() + " of them" + ends.stream().limit(6).map(e -> " " + (world.minX + e[0] % size) + "," + (world.minZ + e[0] / size)).collect(java.util.stream.Collectors.joining(";", " (", ")")), worst[0] % size, water[worst[0]], worst[0] / size, 45, worst[1], true));
    }

    /** How rivers go down: every step between two columns of water, in eighths of a block, and how much of them stands still. */
    private void steps() {
        int[] high = new int[size * size];
        for(int i = 0; i < high.length; i++) {
            high[i] = Integer.MIN_VALUE;
            if(water[i] < 63) continue;
            BlockState state = world.local(i % size, water[i], i / size);
            high[i] = water[i] * 8 - (state.hasProperty(LiquidBlock.LEVEL) ? Math.min(7, state.getValue(LiquidBlock.LEVEL) & 7) : 0);
        }
        long[] count = new long[5];
        int worst = 0, where = -1, widest = 0, wideAt = -1;
        for(int z = 1; z < size - 1; z++) for(int x = 1; x < size - 1; x++) {
            int i = at(x, z);
            if(high[i] == Integer.MIN_VALUE) continue;
            for(int near : new int[]{ at(x + 1, z), at(x, z + 1) }) {
                if(high[near] == Integer.MIN_VALUE) continue;
                int step = Math.abs(high[i] - high[near]);
                count[step < 2 ? step : step < 4 ? 2 : step < 8 ? 3 : 4]++;
                if(step > worst) {
                    worst = step;
                    where = i;
                }
            }
        }
        long all = Arrays.stream(count).sum();
        if(all < 200) return;
        boolean[] seen = new boolean[high.length];
        for(int start = 0; start < high.length; start++) {
            if(seen[start] || high[start] == Integer.MIN_VALUE) continue;
            ArrayDeque<Integer> todo = new ArrayDeque<>(List.of(start));
            seen[start] = true;
            int minX = size, maxX = 0, minZ = size, maxZ = 0;
            while(!todo.isEmpty()) {
                int i = todo.poll(), x = i % size, z = i / size;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
                for(int near : new int[]{ at(x + 1, z), at(x - 1, z), at(x, z + 1), at(x, z - 1) }) if(!seen[near] && high[near] == high[start]) {
                    seen[near] = true;
                    todo.add(near);
                }
            }
            int long1 = Math.max(maxX - minX, maxZ - minZ);
            if(long1 > widest) {
                widest = long1;
                wideAt = start;
            }
        }
        places.add(new Place("steps of the water", String.format(Locale.ROOT, "same height %.0f%%, one layer %.0f%%, 2 or 3 %.1f%%, 4 to 7 %.1f%%, a block or more %.1f%%, the highest %.1f blocks; the longest stretch of one height %d blocks at %d %d",
            100.0 * count[0] / all, 100.0 * count[1] / all, 100.0 * count[2] / all, 100.0 * count[3] / all, 100.0 * count[4] / all, worst / 8.0, widest, world.minX + wideAt % size, world.minZ + wideAt / size),
            where % size, water[where], where / size, 30, 0, false));
    }

    /** What the ground and the walls are made of, by biome. */
    private void blocks() {
        Map<String, Map<String, Integer>> seen = new TreeMap<>();
        for(int x = 1; x < size - 1; x++) for(int z = 1; z < size - 1; z++) {
            int y = world.ground[at(x, z)];
            if(y < 60) continue;
            int low = Math.min(Math.min(world.ground[at(x - 1, z)], world.ground[at(x + 1, z)]), Math.min(world.ground[at(x, z - 1)], world.ground[at(x, z + 1)]));
            var counts = seen.computeIfAbsent(biomes[at(x, z)], b -> new HashMap<>());
            for(int h = y; h >= Math.max(y, low) - Math.max(0, y - low - 1); h--) counts.merge(name(world.local(x, h, z)), 1, Integer::sum);
        }
        if(!taste.has("groups")) return;
        for(JsonElement element : taste.getAsJsonArray("groups")) {
            JsonObject group = element.getAsJsonObject();
            Set<String> names = new HashSet<>(), except = new HashSet<>();
            for(JsonElement e : group.getAsJsonArray("blocks")) names.add(e.getAsString());
            if(group.has("except")) for(JsonElement e : group.getAsJsonArray("except")) except.add(e.getAsString());
            double most = group.get("most").getAsDouble();
            for(var biome : seen.entrySet()) {
                int all = biome.getValue().values().stream().mapToInt(i -> i).sum();
                if(all < 2500 || except.contains(biome.getKey())) continue;
                Map<String, Integer> found = new TreeMap<>(biome.getValue());
                found.keySet().retainAll(names);
                double share = found.values().stream().mapToInt(i -> i).sum() / (double) all;
                if(share <= most) continue;
                int[] place = middle(biome.getKey());
                String main = found.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(3).map(Map.Entry::getKey).reduce((a, b) -> a + ", " + b).orElse("");
                places.add(new Place("blocks", "%s is %.0f%% %s (the most is %.0f%%): %s".formatted(biome.getKey(), share * 100, group.get("name").getAsString(), most * 100, main), place[0], surface(place[0], place[1]), place[1], 50, share, true));
            }
        }
    }

    static String name(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }

    /** A steep place of a biome, where its rock shows. */
    private int[] middle(String biome) {
        int best = -1;
        int[] place = { size / 2, size / 2 };
        for(int x = 40; x < size - 40; x += 6) for(int z = 40; z < size - 40; z += 6) {
            if(!biomes[at(x, z)].equals(biome)) continue;
            int steep = Math.abs(world.ground[at(x + 12, z)] - world.ground[at(x - 12, z)]) + Math.abs(world.ground[at(x, z + 12)] - world.ground[at(x, z - 12)]);
            if(steep > best) {
                best = steep;
                place = new int[]{ x, z };
            }
        }
        return place;
    }

    /** Borders where the colour of the ground jumps: 8 blocks before against 8 blocks after. */
    private void borders(BufferedImage map) {
        double most = number("color", "most", 120);
        record Sum(double[] a, double[] b, int[] count, List<Integer> where) {
        }
        Map<String, Sum> pairs = new TreeMap<>();
        for(int x = 12; x < size - 12; x += 2) for(int z = 12; z < size - 12; z += 2) {
            for(int[] way : new int[][]{ { 1, 0 }, { 0, 1 } }) {
                String one = biomes[at(x, z)], other = biomes[at(x + way[0] * 2, z + way[1] * 2)];
                if(one.equals(other) || water[at(x, z)] > 0 || water[at(x + way[0] * 8, z + way[1] * 8)] > 0) continue;
                boolean turned = one.compareTo(other) > 0;
                var sum = pairs.computeIfAbsent(turned ? other + " and " + one : one + " and " + other, k -> new Sum(new double[3], new double[3], new int[1], new ArrayList<>()));
                color(map, x - way[0] * 6, z - way[1] * 6, turned ? sum.b : sum.a);
                color(map, x + way[0] * 8, z + way[1] * 8, turned ? sum.a : sum.b);
                sum.count[0]++;
                sum.where.add(at(x, z));
            }
        }
        for(var pair : pairs.entrySet()) {
            var sum = pair.getValue();
            if(sum.count[0] < 60) continue;
            double far = 0;
            for(int i = 0; i < 3; i++) far += Math.pow((sum.a[i] - sum.b[i]) / sum.count[0], 2);
            far = Math.sqrt(far);
            if(far <= most) continue;
            int middle = sum.where.get(sum.where.size() / 2);
            places.add(new Place("sharp border", "%s: the colour jumps by %.0f (the most is %.0f)".formatted(pair.getKey(), far, most), middle % size, surface(middle % size, middle / size), middle / size, 45, far, true));
        }
    }

    private void color(BufferedImage map, int x, int z, double[] to) {
        int c = map.getRGB(Math.clamp(x, 0, size - 1), Math.clamp(z, 0, size - 1));
        to[0] += c >> 16 & 255;
        to[1] += c >> 8 & 255;
        to[2] += c & 255;
    }

    /** Not wrong, but what people will look at: the highest fall and the highest place. */
    private void shows() {
        int fall = 0, at = -1, top = -1;
        for(int x = 40; x < size - 40; x++) for(int z = 40; z < size - 40; z++) {
            int i = at(x, z);
            if(top < 0 || world.ground[i] > world.ground[top]) top = i;
            if(water[i] < 66) continue;
            int count = 0;
            for(int y = water[i]; y > world.ground[i]; y--) {
                BlockState state = world.local(x, y, z);
                if(state.hasProperty(LiquidBlock.LEVEL) && state.getValue(LiquidBlock.LEVEL) > 0) count++;
            }
            if(count > fall) {
                fall = count;
                at = i;
            }
        }
        if(at >= 0) places.add(new Place("highest fall", fall + " blocks of falling water", at % size, water[at] - fall / 2, at / size, Math.clamp(fall, 30, 120), fall, false));
        if(top >= 0) places.add(new Place("highest place", "y " + world.ground[top], top % size, world.ground[top] - 20, top / size, 90, world.ground[top], false));
    }
}
