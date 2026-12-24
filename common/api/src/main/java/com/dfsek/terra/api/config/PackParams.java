package com.dfsek.terra.api.config;

import com.dfsek.terra.api.properties.Properties;

import it.unimi.dsi.fastutil.objects.Object2DoubleOpenHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;


/**
 * The numbers of a pack that can be tried in the game: every {@code param} of its expressions. In the context of the pack.
 * Another value is only for this run of the server, and the pack has to be loaded again to use it.
 *
 * @param all what the expressions that were compiled until now have
 */
public record PackParams(Supplier<List<Value>> all) implements Properties {
    private static final Map<String, Map<String, Double>> CHANGED = new ConcurrentHashMap<>();

    /** @param initial what the pack says, now what it has */
    public record Value(String name, double initial, double low, double high, double now) {
    }

    /** What is not as the pack says. */
    public static Map<String, Double> changed(String pack) {
        return CHANGED.getOrDefault(pack, Map.of());
    }

    public static void change(String pack, String name, double value) {
        CHANGED.compute(pack, (id, known) -> {
            Map<String, Double> values = new Object2DoubleOpenHashMap<>(known == null ? Map.of() : known);
            values.put(name, value);
            return Map.copyOf(values);
        });
    }

    /** Back to what the pack says. */
    public static void reset(String pack) {
        CHANGED.remove(pack);
    }
}
