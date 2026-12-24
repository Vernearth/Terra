package com.dfsek.terra.addons.biome.pipeline.v2.stable;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import it.unimi.dsi.fastutil.objects.Object2DoubleLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectRBTreeMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.dfsek.terra.addons.biome.pipeline.v2.api.biome.PipelineBiome;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.util.collection.ProbabilityCollection;


/**
 * Keeps the biomes of a world where they are when the pack changes.
 * <p>
 * A weighted list turns the noise into a position of the list, so one more biome or one different weight moves every
 * position after it and most of the world changes. Here each list remembers which part of the noise belongs to each biome.
 * When the weights change, a biome that shrinks gives away only what it loses, and a biome that grows only takes that:
 * the rest of the world stays as it was. The parts are saved by pack, in {@code plugins/Terra/layouts}.
 * <p>
 * Only for noise where the order means nothing, such as the cells of CELLULAR. In a smooth noise the neighbours in the
 * list are neighbours in the world (cold, temperate, hot), and there a new weight only moves the borders a little.
 */
public final class StableWeights {
    private static final Logger LOGGER = LoggerFactory.getLogger(StableWeights.class);
    /** Layouts remembered by list: going back to older weights brings the older world back. */
    private static final int HISTORY = 12;
    /** Smallest part worth keeping: one cell in twenty thousand. */
    private static final double THIN = 5e-5;

    /** A piece of the noise (0 to 1) that belongs to a biome. */
    record Part(String id, double from, double to) {
        double size() {
            return to - from;
        }
    }

    /** {@code weights} of a list when it had these parts. */
    private record Layout(String weights, List<Part> parts) {
    }

    private final Path file;
    private final Map<String, List<Layout>> saved = new Object2ObjectRBTreeMap<>();
    private final Map<String, Integer> uses = new Object2IntOpenHashMap<>();
    private boolean changed;

    public StableWeights(Path file) {
        this.file = file;
        if (!Files.exists(file)) return;
        try {
            for (String line : Files.readAllLines(file)) {
                String[] columns = line.split("\t");
                if (line.startsWith("#") || columns.length != 3) continue;
                List<Part> parts = new ObjectArrayList<>();
                double from = 0;
                for (String part : columns[2].split(" ")) {
                    int equals = part.lastIndexOf('=');
                    double to = Double.parseDouble(part.substring(equals + 1));
                    parts.add(new Part(part.substring(0, equals), from, to));
                    from = to;
                }
                saved.computeIfAbsent(columns[0], key -> new ObjectArrayList<>()).add(new Layout(columns[1], parts));
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not read {}: the biomes may change place once. {}", file, e.toString());
            saved.clear();
        }
    }

    /**
     * The same biomes and weights, in the places they had.
     *
     * @param list what the list is for, the same after the pack changes (a stage and its tags)
     */
    public ProbabilityCollection<PipelineBiome> keep(String list, NoiseSampler sampler, ProbabilityCollection<PipelineBiome> biomes) {
        if (biomes.getContents().size() < 2 || !isScattered(sampler)) return biomes;
        String key = list.replaceAll("\\s+", "_") + "#" + uses.merge(list, 1, Integer::sum);

        Map<String, PipelineBiome> byId = new Object2ObjectLinkedOpenHashMap<>();
        Map<String, Integer> weights = new TreeMap<>();
        for (PipelineBiome biome : biomes.slots()) {
            byId.put(id(biome), biome);
            weights.merge(id(biome), 1, Integer::sum);
        }

        List<Layout> history = saved.computeIfAbsent(key, k -> new ObjectArrayList<>());
        String now = weights.toString().replace(" ", "");
        if (history.isEmpty()) { // first time: what the list gives by itself
            List<Part> parts = new ObjectArrayList<>();
            List<PipelineBiome> slots = biomes.slots();
            for (int i = 0; i < slots.size(); i++) append(parts, id(slots.get(i)), i / (double) slots.size(), (i + 1) / (double) slots.size());
            remember(history, now, parts);
        } else if (!history.getLast().weights.equals(now)) {
            List<Part> parts = history.stream().filter(layout -> layout.weights.equals(now)).map(Layout::parts).findFirst()
                .orElseGet(() -> move(history.getLast().parts, weights));
            remember(history, now, parts);
        }
        return new Parts(biomes, history.getLast().parts, byId);
    }

    private void remember(List<Layout> history, String weights, List<Part> parts) {
        history.removeIf(layout -> layout.weights.equals(weights));
        history.add(new Layout(weights, parts));
        // The first one is the world as it was born.
        while (history.size() > HISTORY) history.remove(1);
        changed = true;
    }

    private static String id(PipelineBiome biome) {
        return biome.isSelf() ? "SELF" : biome.getID();
    }

    /** From {@code parts} to the new weights, changing as little as possible. */
    static List<Part> move(List<Part> parts, Map<String, Integer> weights) {
        double total = weights.values().stream().mapToInt(Integer::intValue).sum();
        Map<String, Double> has = new Object2DoubleOpenHashMap<>();
        for (Part part : parts) has.merge(part.id, part.size(), Double::sum);
        Map<String, Double> takes = new Object2DoubleLinkedOpenHashMap<>();
        weights.forEach((id, weight) -> {
            double more = weight / total - has.getOrDefault(id, 0.0);
            if (more > 1e-9) takes.put(id, more);
        });

        List<Part> result = new ObjectArrayList<>();
        Map<String, Double> gives = new Object2DoubleOpenHashMap<>();
        has.forEach((id, size) -> gives.put(id, Math.max(0, size - weights.getOrDefault(id, 0) / total)));
        var takers = new ObjectArrayList<>(takes.entrySet());
        double from = 0;
        for (Part part : parts) {
            boolean gone = !weights.containsKey(part.id);
            double give = gone ? part.size() : Math.min(part.size(), gives.get(part.id));
            if (!gone) {
                if (give < 1e-9) give = 0;
                gives.merge(part.id, -give, Double::sum);
                from = append(result, part.id, from, part.to - give);
            } else {
                give = part.to - from; // not even a rounding error of it can stay
            }
            while (give > 1e-12 && !takers.isEmpty()) {
                var taker = takers.getFirst();
                double size = Math.min(give, taker.getValue());
                from = append(result, taker.getKey(), from, from + size);
                give -= size;
                taker.setValue(taker.getValue() - size);
                if (taker.getValue() < 1e-9) takers.removeFirst();
            }
            if (from < part.to && !result.isEmpty()) { // rounding
                Part last = result.removeLast();
                result.add(new Part(last.id, last.from, part.to));
                from = part.to;
            }
        }
        // Slices too thin to be seen would pile up after many changes: they go to the part before them.
        List<Part> clean = new ObjectArrayList<>();
        from = 0;
        for (Part part : result) {
            boolean thin = part.size() < THIN && !clean.isEmpty();
            from = append(clean, thin ? clean.getLast().id : part.id, from, part.to);
        }
        return clean;
    }

    private static double append(List<Part> parts, String id, double from, double to) {
        if (to <= from) return from;
        if (!parts.isEmpty() && parts.getLast().id.equals(id)) parts.add(new Part(id, parts.removeLast().from, to));
        else parts.add(new Part(id, from, to));
        return to;
    }

    /**
     * Whether the value says nothing about the values around it: the same in a whole cell and unrelated in the next, or
     * different in every block.
     */
    static boolean isScattered(NoiseSampler sampler) {
        int smooth = 0, scattered = 0;
        for (int i = 0; i < 400; i++) {
            double x = i * 7919.0 % 100003, z = i * 104729.0 % 100019;
            double step = Math.abs(sampler.noise(1, x, z) - sampler.noise(1, x + 1, z));
            if (step == 0 || step > 0.2) scattered++;
            else smooth++;
        }
        return scattered > smooth * 9;
    }

    /** After the pack loaded: a pack with an error must not move anything. */
    public void save() {
        if (!changed) return;
        StringBuilder out = new StringBuilder("# Where the biomes of this pack are, so that changing a weight does not move all of them.\n"
                                              + "# Don't edit. Deleting this file gives new chunks a new layout.\n");
        saved.forEach((key, history) -> history.forEach(layout -> {
            out.append(key).append('\t').append(layout.weights).append('\t');
            for (int i = 0; i < layout.parts.size(); i++) {
                Part part = layout.parts.get(i);
                out.append(i == 0 ? "" : " ").append(part.id).append('=').append(i == layout.parts.size() - 1 ? 1.0 : part.to);
            }
            out.append('\n');
        }));
        try {
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temporary, out);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            changed = false;
        } catch (IOException e) {
            LOGGER.error("Could not save {}: the next change of the pack will move the biomes", file, e);
        }
    }

    /** A weighted list that looks the noise up in parts instead of positions. */
    private static final class Parts extends ProbabilityCollection<PipelineBiome> {
        private final double[] ends;
        private final PipelineBiome[] owners;

        private Parts(ProbabilityCollection<PipelineBiome> biomes, List<Part> parts, Map<String, PipelineBiome> byId) {
            Map<PipelineBiome, Integer> weights = new Object2IntLinkedOpenHashMap<>();
            for (PipelineBiome biome : biomes.slots()) weights.merge(biome, 1, Integer::sum);
            weights.forEach(this::add);
            ends = parts.stream().mapToDouble(Part::to).toArray();
            owners = parts.stream().map(part -> byId.get(part.id)).toArray(PipelineBiome[]::new);
        }

        @Override
        public PipelineBiome get(NoiseSampler sampler, double x, double z, long seed) {
            double value = (sampler.noise(seed, x, z) + 1) / 2;
            int low = 0, high = ends.length - 1;
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (value < ends[middle]) high = middle;
                else low = middle + 1;
            }
            return owners[low];
        }
    }
}
