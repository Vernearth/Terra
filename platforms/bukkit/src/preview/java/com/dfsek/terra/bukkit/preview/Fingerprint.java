package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.noise.TerrainSamplers;
import com.dfsek.terra.api.world.biome.Biome;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;


/**
 * The terrain of every biome in numbers, to compare one version of the plugin with another: {@code #PREFIX}, or {@code #}
 * for the whole pack, {@code #-} only for the time of whole chunks, {@code #=24} for the time of a big area. tools/terra-preview/compare.mjs reads what two runs wrote.
 */
final class Fingerprint {
    private static final int[][] CHUNKS = { { 18, -13 }, { -119, 46 }, { 262, 193 }, { -7000, 9000 } };
    
    static volatile double sink;
    
    static Map<String, Object> run(ConfigPack pack, long seed, String prefix, Path out) throws Exception {
        Map<String, Double> times = new TreeMap<>();
        if(prefix.startsWith("=")) {
            // Only the time of one big area, #=24 for 24 chunks to a side: what is made for the chunks around counts little, as when players explore.
            int side = Integer.parseInt(prefix.substring(1));
            new PreviewWorld(pack, pack.getBiomeProvider(), seed, -4200, -4200, 8, -64, 320, null).time();
            double time = new PreviewWorld(pack, pack.getBiomeProvider(), seed, 300, 170, side, -64, 320, null).time();
            return Map.of("notes", List.of(Main.note("OK", "%.2f ms for each of %d chunks".formatted(time, side * side))), "ms", Map.of("(whole chunk)", time));
        }
        if(prefix.startsWith("~")) {
            // A flight over a strip, #~40 for 40 chunks to a side: the number at the end changes with any block
            int side = Integer.parseInt(prefix.substring(1));
            new PreviewWorld(pack, pack.getBiomeProvider(), seed, -4200, -4200, 16, -64, 320, null).fly(8);
            var world = new PreviewWorld(pack, pack.getBiomeProvider(), seed, 300, 170, side, -64, 320, null);
            double[] time = world.fly(8);
            return Map.of("notes", List.of(Main.note("OK", "%.2f ms for each of %d chunks: %.2f the land, %.2f what is planted; blocks %08x"
                .formatted(time[0] + time[1], side * side, time[0], time[1], Arrays.hashCode(world.blocks)))));
        }
        List<Biome> biomes = new ArrayList<>();
        biomes.addAll(pack.getRegistry(Biome.class).entries());
        biomes.removeIf(biome -> !biome.getID().toUpperCase(Locale.ROOT).startsWith(prefix) || !biome.getContext().has(TerrainSamplers.class));
        biomes.sort(Comparator.comparing(Biome::getID));
        double all = 0;
        try(var to = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(out.resolve("fingerprint.bin"))))) {
            var provider = pack.getBiomeProvider();
            to.writeUTF("(biomes)");
            to.writeInt(4096);
            for(int x = 0; x < 64; x++) for(int z = 0; z < 64; z++) to.writeDouble(provider.getBiome(x * 173 - 5000, 70, z * 173 - 5000, seed).getID().hashCode());
            for(Biome biome : biomes) {
                TerrainSamplers terrain = biome.getContext().get(TerrainSamplers.class);
                List<Double> values = new ArrayList<>();
                double best = Double.MAX_VALUE;
                for(int round = 0; round < 6; round++) {
                    values.clear();
                    long start = System.nanoTime();
                    for(int[] chunk : CHUNKS) {
                        // As the generator asks: every 4 blocks to the sides, all of y before the next column.
                        for(int x = 0; x <= 16; x += 4) for(int z = 0; z <= 16; z += 4) {
                            for(int y = -64; y < 320; y += 4) values.add(terrain.base().noise(seed, chunk[0] * 16 + x, y, chunk[1] * 16 + z));
                            values.add(terrain.elevation().noise(seed, chunk[0] * 16 + x, chunk[1] * 16 + z));
                            if(terrain.carving() != NoiseSampler.zero()) for(int y = -64; y < 320; y += 4) values.add(terrain.carving().noise(seed, chunk[0] * 16 + x, y, chunk[1] * 16 + z));
                        }
                    }
                    best = Math.min(best, (System.nanoTime() - start) / 1e6 / CHUNKS.length);
                }
                to.writeUTF(biome.getID());
                to.writeInt(values.size());
                for(double value : values) to.writeDouble(value);
                times.put(biome.getID(), best);
                all += best;
            }
            // Whole chunks with the biomes where they really are, borders and all: the middle one of eight areas.
            double[] chunks = new double[prefix.isEmpty() || prefix.equals("-") ? 8 : 0];
            double plants = 0;
            for(int i = -1; chunks.length > 0 && i < chunks.length; i++) {
                var world = new PreviewWorld(pack, pack.getBiomeProvider(), seed, 300 * i - 900, 170 * i - 500, 8, -64, 320, null);
                double time = world.time();
                if(i < 0) continue;
                chunks[i] = time;
                blocks(to, "blocks of area " + i, world);
                // The same with trees, plants and structures, one area of two.
                if(i % 2 == 0) {
                    var planted = new PreviewWorld(pack, pack.getBiomeProvider(), seed, 300 * i - 900, 170 * i - 500, 5, -64, 320, null);
                    planted.generate(true, 1);
                    plants += planted.plantTime;
                    blocks(to, "plants of area " + i, planted);
                }
            }
            if(chunks.length > 0) times.put("(with plants)", plants / 4);
            if(chunks.length > 0) times.put("(whole chunk)", Arrays.stream(chunks).average().getAsDouble());
        }
        return Map.of("notes", List.of(Main.note("OK", biomes.size() + " biomes, %.3f ms for the noise of a chunk on average".formatted(all / Math.max(1, biomes.size()))), Main.note("OK", "whole chunks: %.2f ms; plants and structures: %.2f ms".formatted(times.getOrDefault("(whole chunk)", 0.0), times.getOrDefault("(with plants)", 0.0)))), "ms", times);
    }
    
    /** Every block, a number for each part. */
    private static void blocks(DataOutputStream to, String name, PreviewWorld world) throws java.io.IOException {
        to.writeUTF("(" + name + ")");
        int each = world.blocks.length / 1024;
        to.writeInt(1024);
        for(int part = 0; part < 1024; part++) {
            int hash = 7;
            for(int at = part * each; at < (part + 1) * each; at++) hash = hash * 31 + world.blocks[at];
            to.writeDouble(hash);
        }
    }
}
