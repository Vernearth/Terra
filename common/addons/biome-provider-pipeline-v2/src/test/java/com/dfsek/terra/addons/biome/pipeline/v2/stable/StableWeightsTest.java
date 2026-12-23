package com.dfsek.terra.addons.biome.pipeline.v2.stable;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import com.dfsek.terra.addons.biome.pipeline.v2.stable.StableWeights.Part;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


class StableWeightsTest {
    private static double share(List<Part> parts, String id) {
        return parts.stream().filter(part -> part.id().equals(id)).mapToDouble(Part::size).sum();
    }
    
    private static String[] sample(List<Part> parts, int samples) {
        String[] result = new String[samples];
        int part = 0;
        for (int i = 0; i < samples; i++) {
            while (part < parts.size() - 1 && (i + 0.5) / samples >= parts.get(part).to()) part++;
            result[i] = parts.get(part).id();
        }
        return result;
    }
    
    /** Hundreds of random edits in a row: every biome gets its share, and no more of the world changes than it has to. */
    @Test
    void onlyWhatHasToChangeChanges() {
        Random random = new Random(7);
        Map<String, Integer> weights = new TreeMap<>(Map.of("A", 2, "B", 1, "C", 5));
        List<Part> parts = StableWeights.move(List.of(new Part("A", 0, 1)), weights);
        for (int edit = 0; edit < 250; edit++) {
            Map<String, Integer> next = new TreeMap<>(weights);
            String id = "B" + random.nextInt(40);
            if (next.size() > 3 && random.nextInt(4) == 0) next.remove(new ArrayList<>(next.keySet()).get(random.nextInt(next.size())));
            else next.put(id, 1 + random.nextInt(9));
            List<Part> moved = StableWeights.move(parts, next);
            
            double total = next.values().stream().mapToInt(Integer::intValue).sum(), needed = 0, from = 0;
            for (Part part : moved) {
                assertEquals(from, part.from(), 1e-12);
                assertTrue(next.containsKey(part.id()), part.id());
                from = part.to();
            }
            assertEquals(1, from, 1e-9);
            for (String biome : next.keySet()) {
                assertEquals(next.get(biome) / total, share(moved, biome), 2e-3, biome);
                needed += Math.max(0, next.get(biome) / total - share(parts, biome));
            }
            int changed = 0, samples = 4000;
            String[] then = sample(parts, samples), now = sample(moved, samples);
            for (int i = 0; i < samples; i++) if (!then[i].equals(now[i])) changed++;
            assertEquals(needed, changed / (double) samples, 0.02);
            assertTrue(moved.size() < 4000, "parts: " + moved.size());
            weights = next;
            parts = moved;
        }
    }
}
