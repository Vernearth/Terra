package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.bukkit.locate.BiomeLocator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;


/** {@code &}: how long the locator takes for every biome of the pack, and whether there is really no nearer place. */
final class LocateTest {
    private static final int RADIUS = 10000, CHECKED = 12, GRID = 16;

    private LocateTest() {
    }

    static Map<String, Object> run(ConfigPack pack, long seed) {
        var provider = pack.getBiomeProvider();
        List<Biome> biomes = new ArrayList<>(provider.stream().distinct().toList());
        biomes.sort(Comparator.comparing(Biome::getID));
        double[] alone = new double[biomes.size()], after = new double[biomes.size()];
        List<String> missing = new ArrayList<>();
        List<Map<String, String>> notes = new ArrayList<>();
        new BiomeLocator(provider, seed + 1, -64, 384).locate(0, 0, 6000, 1, 60000, biome -> false).join();
        for(int i = 0; i < 30; i++) new BiomeLocator(provider, seed + 2 + i, -64, 384).locate(0, 0, 2000, 1, 60000, biomes.get(i % biomes.size())::equals).join();
        var shared = new BiomeLocator(provider, seed, -64, 384);
        int checked = 0, wrong = 0;
        for(int i = 0; i < biomes.size(); i++) {
            Biome biome = biomes.get(i);
            var first = new BiomeLocator(provider, seed, -64, 384).locate(0, 0, RADIUS, 1, 60000, biome::equals).join();
            alone[i] = first.milliseconds();
            after[i] = shared.locate(0, 0, RADIUS, 1, 60000, biome::equals).join().milliseconds();
            if(first.places().isEmpty()) {
                missing.add(biome.getID());
                continue;
            }
            var found = first.places().getFirst();
            if(!found.ground()) continue;
            if(provider.getBiome(found.x(), 64, found.z(), seed) != biome && provider.getBaseBiome(found.x(), found.z(), seed).orElse(null) != biome) {
                notes.add(Main.note("FAIL", biome.getID() + " is not at " + found.x() + " " + found.z()));
                wrong++;
            }
            // By force: every place of a grid that is clearly nearer
            if(checked >= CHECKED || found.distance() > 5000) continue;
            checked++;
            double limit = found.distance() - 40;
            int side = (int) Math.max(0, limit) / GRID;
            long nearer = IntStream.rangeClosed(-side, side).parallel().filter(gx -> {
                for(int gz = -side; gz <= side; gz++) {
                    if(Math.hypot(gx * GRID, gz * GRID) < limit && provider.getBaseBiome(gx * GRID, gz * GRID, seed).orElseGet(() -> provider.getBiome(gx * GRID, 64, 0, seed)) == biome) return true;
                }
                return false;
            }).count();
            if(nearer > 0) {
                wrong++;
                notes.add(Main.note("FAIL", biome.getID() + " has a place nearer than " + Math.round(found.distance())));
            }
        }
        notes.addFirst(Main.note(wrong == 0 ? "OK" : "FAIL", "%d biomes within %d blocks. Alone: middle %.1f ms, slowest %.1f. With what others left: middle %.2f ms, slowest %.1f. %d compared with every place around: %d wrong"
            .formatted(biomes.size(), RADIUS, middle(alone), Arrays.stream(alone).max().orElse(0), middle(after), Arrays.stream(after).max().orElse(0), checked, wrong)));
        if(!missing.isEmpty()) notes.add(Main.note("OK", "Not there: " + String.join(", ", missing.subList(0, Math.min(12, missing.size())))));
        return Map.of("notes", notes);
    }

    private static double middle(double[] values) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        return sorted[sorted.length / 2];
    }
}
