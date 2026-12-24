package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.world.landscape.Landscape;
import net.minecraft.core.registries.BuiltInRegistries;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


/**
 * {@code +x,z,chunks,map,map...|part of a block name|...}: where the blocks are, said with the maps of the world file. With
 * {@code map mShade = shade} it tells whether the moss really is in the shade.
 */
final class Places {
    private Places() {
    }

    static Map<String, Object> look(ConfigPack pack, long seed, String arguments, Path out) throws Exception {
        String[] parts = arguments.split("\\|"), a = parts[0].split(",");
        int x = Integer.parseInt(a[0]), z = Integer.parseInt(a[1]), chunks = Integer.parseInt(a[2]);
        PreviewWorld world = Tour.scene(pack, seed, Math.floorDiv(x, 16) - chunks / 2, Math.floorDiv(z, 16) - chunks / 2, chunks, true).world();
        Map<String, NoiseSampler> maps = new LinkedHashMap<>(), all = pack.getContext().get(Landscape.class).overview().maps();
        for(int i = 3; i < a.length; i++) {
            String asked = a[i];
            String name = all.containsKey(asked) ? asked : all.keySet().stream().filter(asked::equalsIgnoreCase).findFirst().orElseThrow(
                () -> new IllegalArgumentException("the world file has no map \"" + asked + "\". It has: " + String.join(", ", all.keySet())));
            maps.put(name, all.get(name));
        }

        int size = world.size, columns = size * size;
        Map<String, double[]> values = new LinkedHashMap<>();
        maps.forEach((name, map) -> {
            double[] of = new double[columns];
            for(int i = 0; i < columns; i++) of[i] = map.noise(seed, world.minX + i % size, world.minZ + i / size);
            values.put(name, of);
        });
        List<Map<String, String>> notes = new ArrayList<>();
        notes.add(Main.note("OK", "everywhere: " + middle(values, new int[columns], 0, columns)));
        for(int k = 1; k < parts.length; k++) {
            int[] has = new int[columns];
            int count = 0;
            for(int i = 0; i < columns; i++) {
                int ground = world.ground[i];
                for(int y = ground - 1; y <= ground + 2; y++) {
                    if(BuiltInRegistries.BLOCK.getKey(world.local(i % size, y, i / size).getBlock()).getPath().contains(parts[k])) has[i] = 1;
                }
                count += has[i];
            }
            notes.add(Main.note(count == 0 ? "WARN" : "OK", parts[k] + " in " + count + " columns: " + middle(values, has, 1, count)));
        }
        return Map.of("notes", notes);
    }

    private static String middle(Map<String, double[]> values, int[] has, int wanted, int count) {
        StringBuilder text = new StringBuilder();
        values.forEach((name, of) -> {
            double[] here = java.util.stream.IntStream.range(0, of.length).filter(i -> has[i] == wanted).mapToDouble(i -> of[i]).sorted().toArray();
            if(here.length == 0) return;
            text.append(text.isEmpty() ? "" : ", ").append("%s %.2f (%.2f to %.2f)".formatted(name, here[here.length / 2], here[here.length / 10], here[here.length * 9 / 10]));
        });
        return text.toString();
    }
}
