package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.world.landscape.Landscape;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


/**
 * {@code ^grid,x,z,size,step,map,map...}: the numbers of maps of the world file around a place, as text: a row for each z. What a picture only
 * hints at, like the column where a river stops, can be read here. {@code @top} and {@code @water} are the highest block and the highest water
 * of the world with its plants.
 */
final class Grid {
    private Grid() {
    }

    private static char mark(net.minecraft.world.level.block.state.BlockState state) {
        return state.isAir() ? '.' : state.canOcclude() ? '#' : state.getFluidState().isEmpty() ? 'o' : '~';
    }

    /** {@code ^column,x,z}: everything in one column from the top down, with the biome of each part. */
    static Map<String, Object> column(ConfigPack pack, long seed, String[] a) throws Exception {
        int x = Integer.parseInt(a[1]), z = Integer.parseInt(a[2]);
        PreviewWorld world = Tour.scene(pack, seed, Math.floorDiv(x, 16) - 3, Math.floorDiv(z, 16) - 3, 6, true).world();
        List<Map<String, String>> notes = new ArrayList<>();
        String last = null;
        int from = 0;
        for(int y = world.highest(States.SOME)[(z - world.minZ) * world.size + x - world.minX]; y >= world.minY - 1; y--) {
            String here = y < world.minY ? "" : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(world.local(x - world.minX, y, z - world.minZ).getBlock()).getPath()
                                                + " in " + pack.getBiomeProvider().getBiome(x, y, z, seed).getID();
            if(here.equals(last)) continue;
            if(last != null) notes.add(Main.note("OK", "y " + from + (from == y + 1 ? "" : " to " + (y + 1)) + ": " + last));
            last = here;
            from = y;
        }
        return new LinkedHashMap<>(Map.of("notes", notes));
    }

    static Map<String, Object> print(ConfigPack pack, long seed, String[] a, Path out) throws Exception {
        int x0 = Integer.parseInt(a[1]), z0 = Integer.parseInt(a[2]), size = Integer.parseInt(a[3]), step = Integer.parseInt(a[4]), half = size / 2 * step;
        if(pack.getContext().get(Landscape.class).relief() == null) pack.getGeneratorProvider().newInstance(pack);
        Map<String, NoiseSampler> all = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        all.putAll(pack.getContext().get(Landscape.class).overview().maps());
        List<Map<String, String>> notes = new ArrayList<>();
        PreviewWorld world = null;
        for(int i = 5; i < a.length; i++) {
            NoiseSampler map = all.get(a[i]);
            boolean top = a[i].equalsIgnoreCase("@top"), wet = a[i].equalsIgnoreCase("@water");
            boolean slice = a[i].matches("@y-?[0-9]+");
            if(map == null && !top && !wet && !slice) {
                notes.add(Main.note("FAIL", "no map called " + a[i]));
                continue;
            }
            if(map == null && world == null) {
                int chunks = Math.max(6, half * 2 / 16 + 3);
                world = Tour.scene(pack, seed, Math.floorDiv(x0, 16) - chunks / 2, Math.floorDiv(z0, 16) - chunks / 2, chunks, true).world();
            }
            if(slice) {
                // What is at one height: # rock, . open, ~ water or lava, o a plant or a stone
                int y = Integer.parseInt(a[i].substring(2));
                StringBuilder text = new StringBuilder("height " + y + ", x from " + (x0 - half) + ", a row for each z\n");
                for(int z = z0 - half; z <= z0 + half; z += step) {
                    text.append(String.format("%6d: ", z));
                    for(int x = x0 - half; x <= x0 + half; x += step) text.append(mark(world.local(x - world.minX, y, z - world.minZ)));
                    text.append('\n');
                }
                Path file = out.resolve("grid-y" + y + "-" + x0 + "-" + z0 + ".txt");
                Files.writeString(file, text);
                notes.add(Main.note("OK", file.toString()));
                continue;
            }
            int[] tops = map == null ? world.highest(wet ? States.WATER : States.OCCLUDES) : null;
            StringBuilder text = new StringBuilder(a[i] + ", x from " + (x0 - half) + ", a row for each z\n");
            for(int z = z0 - half; z <= z0 + half; z += step) {
                text.append(String.format("%6d:", z));
                for(int x = x0 - half; x <= x0 + half; x += step) {
                    double value = map != null ? map.noise(seed, x, z) : tops[(z - world.minZ) * world.size + x - world.minX];
                    text.append(value <= -1000 || map == null && value < world.minY ? "   ." : Math.abs(value) < 10 && value != Math.rint(value) ? String.format(java.util.Locale.ROOT, " %3.1f", value) : String.format("%4d", Math.round(value)));
                }
                text.append('\n');
            }
            Path file = out.resolve("grid-" + a[i].replace("@", "") + "-" + x0 + "-" + z0 + ".txt");
            Files.writeString(file, text);
            notes.add(Main.note("OK", file.toString()));
        }
        return new LinkedHashMap<>(Map.of("notes", notes));
    }
}
