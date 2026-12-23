package com.dfsek.terra.bukkit.preview;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;


/** What can be counted in a {@link PreviewWorld}. Its outer chunks are left out: their trees are cut at the edge. */
final class Measures {
    private static final int BORDER = 16;

    final int low, middle, high;
    /** Mean height difference between neighbor columns. */
    final double slope;
    /** Parts of the area, from 0 to 1. */
    final double cliffs, water, lava, canopy;
    final double treesPerChunk, plantsPerChunk;
    final int floating;
    /** Blocks that one sees from above, without plants and trees, and their part of the area. */
    final Map<String, Double> surface = new LinkedHashMap<>();
    final Map<String, Integer> plants = new LinkedHashMap<>();

    Measures(PreviewWorld world, Nexo nexo) {
        int side = world.size - 2 * BORDER, area = side * side;
        int[] heights = new int[area];
        Map<String, Integer> top = new TreeMap<>(), green = new TreeMap<>();
        int columns = 0, wet = 0, hot = 0, covered = 0, trees = 0, plant = 0;
        for(int i = 0; i < area; i++) {
            int x = BORDER + i % side, z = BORDER + i / side, ground = world.ground[x + z * world.size];
            heights[i] = ground;
            if(ground < world.minY) continue;
            columns++;
            BlockState above = world.local(x, ground + 1, z);
            if(above.getFluidState().is(FluidTags.WATER)) wet++;
            else if(above.getFluidState().is(FluidTags.LAVA)) hot++;
            top.merge(name(world.local(x, ground, z), nexo), 1, Integer::sum);
            boolean leaves = false;
            for(int y = ground + 1; y < Math.min(world.maxY, ground + 64); y++) {
                if((world.flags(x, y, z) & States.AIR) != 0) continue;
                BlockState state = world.local(x, y, z);
                if(state.is(BlockTags.LEAVES)) leaves = true;
                // The foot of a trunk, once per tree even when it is thick.
                if(state.is(BlockTags.LOGS) && y <= ground + 2 && !world.local(x - 1, y, z).is(BlockTags.LOGS) && !world.local(x, y, z - 1).is(BlockTags.LOGS)) trees++;
                if(!state.canOcclude() && !(state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) && !state.is(BlockTags.LEAVES) && y <= ground + 3) {
                    plant++;
                    green.merge(name(state, nexo), 1, Integer::sum);
                }
            }
            if(leaves) covered++;
        }
        double steps = 0;
        int steep = 0;
        for(int i = 0; i < area; i++) {
            int dx = i % side + 1 < side ? Math.abs(heights[i] - heights[i + 1]) : 0, dz = i + side < area ? Math.abs(heights[i] - heights[i + side]) : 0;
            steps += (dx + dz) / 2.0;
            if(Math.max(dx, dz) >= 4) steep++;
        }
        // In caves, only what one can walk on counts.
        area = Math.max(1, world.cave ? columns : area);
        int[] sorted = world.cave && columns > 0 ? Arrays.stream(heights).filter(y -> y >= world.minY).toArray() : heights.clone();
        Arrays.sort(sorted);
        low = sorted[sorted.length / 20];
        middle = sorted[sorted.length / 2];
        high = sorted[sorted.length - 1 - sorted.length / 20];
        double total = area;
        slope = world.cave ? 0 : steps / area;
        cliffs = world.cave ? 0 : (double) steep / area;
        water = (double) wet / area;
        lava = (double) hot / area;
        canopy = (double) covered / area;
        treesPerChunk = trees * 256.0 / area;
        plantsPerChunk = plant * 256.0 / area;
        top.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(8).forEach(e -> surface.put(e.getKey(), e.getValue() / total));
        green.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(10).forEach(e -> plants.put(e.getKey(), e.getValue()));
        floating = world.cave ? 0 : floating(world);
    }

    private static String name(BlockState state, Nexo nexo) {
        String custom = nexo.name(state);
        return custom != null ? custom : BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }

    /** Blocks that nothing holds, not even by a corner: pieces of a structure that was cut, or an island. */
    private static int floating(PreviewWorld world) {
        int size = world.size, height = world.maxY - world.minY;
        BitSet held = new BitSet(size * size * height);
        int[] queue = new int[1 << 20];
        int head = 0, tail = 0, layer = size * size;
        // Nearly everything stands on the bottom of the world without a gap
        for(int i = 0; i < layer; i++) {
            held.set(i);
            for(int at = i + layer; at < layer * height && solid(world.blocks[at]); at += layer) held.set(at);
        }
        // The rest starts where it touches that
        for(int at = layer; at < layer * height; at++) {
            if(!solid(world.blocks[at]) || held.get(at)) continue;
            int x = at % size, z = at / size % size, y = at / layer;
            boolean touches = false;
            for(int n = 0; n < 27 && !touches; n++) {
                int nx = x + n % 3 - 1, nz = z + n / 3 % 3 - 1, ny = y + n / 9 - 1;
                if(nx >= 0 && nz >= 0 && nx < size && nz < size && ny < height) touches = held.get((ny * size + nz) * size + nx);
            }
            if(!touches) continue;
            held.set(at);
            if(tail == queue.length) queue = Arrays.copyOf(queue, queue.length * 2);
            queue[tail++] = at;
        }
        while(head < tail) {
            int at = queue[head++], x = at % size, z = at / size % size, y = at / (size * size);
            // What was read is not needed any more.
            if(head > 1 << 19) {
                System.arraycopy(queue, head, queue, 0, tail - head);
                tail -= head;
                head = 0;
            }
            for(int n = 0; n < 27; n++) {
                int nx = x + n % 3 - 1, nz = z + n / 3 % 3 - 1, ny = y + n / 9 - 1;
                if(nx < 0 || nz < 0 || ny < 0 || nx >= size || nz >= size || ny >= height) continue;
                int next = (ny * size + nz) * size + nx;
                if(held.get(next) || !solid(world.blocks[next])) continue;
                held.set(next);
                if(tail == queue.length) queue = Arrays.copyOf(queue, queue.length * 2);
                queue[tail++] = next;
            }
        }
        int count = 0;
        for(int y = 0; y < height; y++) for(int z = BORDER; z < size - BORDER; z++) for(int x = BORDER; x < size - BORDER; x++) {
            int at = (y * size + z) * size + x;
            // What hangs inside a cave is not seen as a mistake.
            if(y + world.minY >= world.ground[x + z * size] && !held.get(at) && solid(world.blocks[at])) count++;
        }
        return count;
    }

    private static boolean solid(char state) {
        return (States.flags(state) & States.HIDES) != 0;
    }

    /** No dry land: the first picture from a boat when asked, the others from under the water. */
    private static void swim(PreviewWorld world, List<double[]> found, boolean boat) {
        int third = world.size / 3;
        for(int i = 0; i < 160; i++) {
            int x = third + i * 37 % third, z = third + i * 23 % third, ground = world.ground[x + z * world.size], top = ground + 1;
            while(top < world.maxY && !world.local(x, top, z).getFluidState().isEmpty()) top++;
            if(top <= ground + 1) continue;
            if(boat && found.isEmpty()) {
                found.add(new double[]{ x + 0.5, top + 1.6, z + 0.5, 0.7, 60 });
                continue;
            }
            int eye = ground + 1 + Math.min(2, (top - ground - 1) / 2), plants = 0;
            double angle = i * 0.9;
            for(int ahead = 0; ahead < 4; ahead++) for(int side = -1; side <= 1; side++) {
                int px = (int) Math.floor(x + 0.5 + Math.cos(angle) * ahead - Math.sin(angle) * side), pz = (int) Math.floor(z + 0.5 + Math.sin(angle) * ahead + Math.cos(angle) * side);
                if(!(world.local(px, eye, pz).getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)) plants++;
            }
            found.add(new double[]{ x + 0.5, eye + 0.5, z + 0.5, angle, 40 - plants });
        }
    }
    
    /** Where a player would stand for a good picture: dry, under the sky, with a view. Best first. */
    static List<double[]> places(PreviewWorld world, Camera camera, boolean boat) {
        List<double[]> found = new ArrayList<>();
        int third = world.size / 3;
        int across = (world.size - 2 * third + 4) / 5;
        double[][] all = new double[across * across][];
        java.util.stream.IntStream.range(0, all.length).parallel().forEach(i -> {
            int x = third + i / across * 5, z = third + i % across * 5;
            int y = world.maxY - 2;
            if(world.cave) y = world.ground[x + z * world.size];
            else while(y > world.minY && (world.flags(x, y, z) & (States.OCCLUDES | States.LOG)) != States.OCCLUDES) y--;
            if(y < world.minY || !world.local(x, y + 1, z).getFluidState().isEmpty() || world.local(x, y + 2, z).canOcclude() || world.local(x, y + 2, z).is(BlockTags.LEAVES)) return;
            double eye = y + 2.62, best = -1, angle = 0;
            for(int turn = 0; turn < 24; turn++) {
                double a = turn * Math.PI / 12, seen = 0;
                for(int spread = -3; spread <= 3; spread++) {
                    double b = a + spread * 0.24;
                    double sight = Math.min(60, camera.sight(x + 0.5, eye, z + 0.5, new double[]{ Math.cos(b), 0.03, Math.sin(b) }, 80));
                    seen += sight / 7 - (sight < 5 ? 6 : 0); // a wall in the face spoils the picture
                }
                // Something to look at is better than an empty horizon.
                double score = seen <= 46 ? seen : 46 - (seen - 46) * 0.8;
                if(score > best) {
                    best = score;
                    angle = a;
                }
            }
            all[i] = new double[]{ x + 0.5, eye, z + 0.5, angle, best };
        });
        for(double[] place : all) if(place != null) found.add(place);
        if(found.isEmpty() && !world.cave) swim(world, found, boat);
        found.sort((a, b) -> Double.compare(b[4], a[4]));
        return found;
    }
}
