/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2BooleanOpenHashMap;
import java.util.*;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

import com.dfsek.terra.addons.noise.world.Staged.Stage;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;


/** How far the other biomes are. It looks at them every 4 blocks, a square of 64 at a time, as borderDistance does. */
final class NearbyBiomes {
    static final int MOST = 64;
    private static final int STEP = 4, CELLS = 16, REACH = MOST / STEP, NODES = CELLS + 1, SIDE = NODES + REACH * 2;

    private final ConfigPack pack;
    private final int height;
    private final ThreadLocal<Boolean> looking = ThreadLocal.withInitial(() -> false);
    private final Tiles<Biome[]> squares = new Tiles<>(8, this::look);
    /** What the expressions ask for, to know that it exists when the biomes are loaded. */
    private final Map<String, String> biomes = new Object2ObjectLinkedOpenHashMap<>(), tags = new Object2ObjectLinkedOpenHashMap<>();
    private final Map<String, PlaceFunction> known = new Object2ObjectOpenHashMap<>();

    /** @param height where to look at the biomes, for packs that have some below others */
    NearbyBiomes(ConfigPack pack, int height) {
        this.pack = pack;
        this.height = height;
    }

    /** The names that were asked for, with how they were written. */
    synchronized Map<String, String> biomes() {
        return new Object2ObjectLinkedOpenHashMap<>(biomes);
    }

    synchronized Map<String, String> tags() {
        return new Object2ObjectLinkedOpenHashMap<>(tags);
    }

    synchronized PlaceFunction toBiome(String id) {
        String written = "biomeDistance(" + id + ")";
        biomes.put(id, written);
        return known.computeIfAbsent(written, w -> distance(w, biome -> biome.getID().equals(id)));
    }

    synchronized PlaceFunction toTag(String tag) {
        String written = "tagDistance(\"" + tag + "\")";
        tags.put(tag, written);
        return known.computeIfAbsent(written, w -> distance(w, biome -> biome.getTags().contains(tag)));
    }

    private PlaceFunction distance(String written, Predicate<Biome> wanted) {
        Tiles<float[]> distances = new Tiles<>(8, (seed, sx, sz) -> measure(squares.get(seed, sx, sz), wanted));
        return PlaceFunction.column(written, Stage.BIOMES, (context, args) -> {
            double gx = args[0] / STEP, gz = args[1] / STEP;
            int x0 = (int) Math.floor(gx), z0 = (int) Math.floor(gz);
            double fx = gx - x0, fz = gz - z0;
            float[] square = distances.get(context.world(), x0 >> 4, z0 >> 4);
            int at = (x0 & 15) * NODES + (z0 & 15);
            double near = square[at] * (1 - fz) + square[at + 1] * fz;
            double far = square[at + NODES] * (1 - fz) + square[at + NODES + 1] * fz;
            return near * (1 - fx) + far * fx;
        });
    }

    private static float[] measure(Biome[] biomes, Predicate<Biome> wanted) {
        Map<Biome, Boolean> answers = new Reference2BooleanOpenHashMap<>();
        boolean[] is = new boolean[biomes.length];
        for(int i = 0; i < is.length; i++) is[i] = answers.computeIfAbsent(biomes[i], wanted::test);
        float[] out = new float[NODES * NODES];
        for(int x = 0; x < NODES; x++) for(int z = 0; z < NODES; z++) {
            int best = REACH * REACH, here = (x + REACH) * SIDE + z + REACH;
            if(is[here]) continue;
            for(int dx = -REACH; dx <= REACH; dx++) {
                if(dx * dx >= best) continue;
                for(int dz = -REACH; dz <= REACH; dz++) {
                    int d = dx * dx + dz * dz;
                    if(d < best && is[here + dx * SIDE + dz]) best = d;
                }
            }
            // The border is between the two places, not at the other.
            out[x * NODES + z] = best == REACH * REACH ? MOST : (float) (Math.sqrt(best) * STEP - STEP / 2.0);
        }
        return out;
    }

    /** The other biome that is nearest, or the one of the place when there is none up to 64 blocks away. */
    PlaceFunction nearest(ToIntFunction<Biome> number) {
        Tiles<Biome[]> nearest = new Tiles<>(8, (seed, sx, sz) -> {
            Biome[] biomes = squares.get(seed, sx, sz), out = new Biome[NODES * NODES];
            for(int x = 0; x < NODES; x++) for(int z = 0; z < NODES; z++) {
                int best = REACH * REACH, here = (x + REACH) * SIDE + z + REACH;
                Biome found = biomes[here];
                for(int dx = -REACH; dx <= REACH; dx++) {
                    if(dx * dx >= best) continue;
                    for(int dz = -REACH; dz <= REACH; dz++) {
                        int d = dx * dx + dz * dz;
                        Biome other = biomes[here + dx * SIDE + dz];
                        if(d < best && other != biomes[here]) {
                            best = d;
                            found = other;
                        }
                    }
                }
                out[x * NODES + z] = found;
            }
            return out;
        });
        return PlaceFunction.column("nearestBiome", Stage.BIOMES, (context, args) -> {
            int x = (int) Math.floor(args[0] / STEP + 0.5), z = (int) Math.floor(args[1] / STEP + 0.5);
            return number.applyAsInt(nearest.get(context.world(), x >> 4, z >> 4)[(x & 15) * NODES + (z & 15)]);
        });
    }

    private Biome[] look(long seed, int sx, int sz) {
        if(looking.get()) throw circle();
        looking.set(true);
        try {
            BiomeProvider provider = pack.getBiomeProvider();
            Biome[] biomes = new Biome[SIDE * SIDE];
            for(int x = 0; x < SIDE; x++) for(int z = 0; z < SIDE; z++) {
                biomes[x * SIDE + z] = provider.getBiome((sx * CELLS + x - REACH) * STEP, height, (sz * CELLS + z - REACH) * STEP, seed);
            }
            return biomes;
        } catch(IllegalStateException e) {
            // What the cache of the biomes says when a biome needs itself.
            throw "Recursive update".equals(e.getMessage()) ? circle() : e;
        } finally {
            looking.set(false);
        }
    }

    private static IllegalStateException circle() {
        return new IllegalStateException("biomeDistance, tagDistance and nearestBiome can't be used in what decides where the biomes go: they would need themselves.");
    }
}
