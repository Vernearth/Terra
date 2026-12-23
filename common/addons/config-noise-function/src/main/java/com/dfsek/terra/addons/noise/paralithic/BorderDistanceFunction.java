/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.paralithic;

import com.dfsek.paralithic.functions.dynamic.Context;
import com.dfsek.paralithic.functions.dynamic.KeyedContext;
import com.dfsek.paralithic.node.Statefulness;

import java.util.Arrays;

import com.dfsek.terra.addons.noise.world.Staged;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;


/**
 * borderDistance(x, z): how many blocks there are to the nearest other biome, up to 64. It looks at the biomes every 4
 * blocks, a square of 64 at a time, so all the columns of a few chunks share the work.
 */
class BorderDistanceFunction implements Staged {
    static final int MOST = 64;
    private static final int STEP = 4, CELLS = 16, REACH = MOST / STEP, KEPT = 64;

    private final ConfigPack pack;
    private final ThreadLocal<Squares> squares = ThreadLocal.withInitial(Squares::new);

    BorderDistanceFunction(ConfigPack pack) {
        this.pack = pack;
    }

    private static final class Squares {
        private final long[] seeds = new long[KEPT], places = new long[KEPT];
        private final float[][] distances = new float[KEPT][];
        private boolean busy = false;
    }

    @Override
    public double eval(double... args) {
        throw new UnsupportedOperationException("borderDistance needs the seed of a world.");
    }

    @Override
    public double eval(Context context, double... args) {
        return eval(context, args[0], args[1]);
    }

    @Override
    public double eval(Context context, double x, double z) {
        long seed = ((KeyedContext) context).key();
        double gx = x / STEP, gz = z / STEP;
        int x0 = (int) Math.floor(gx), z0 = (int) Math.floor(gz);
        double fx = gx - x0, fz = gz - z0;
        int sx = Math.floorDiv(x0, CELLS), sz = Math.floorDiv(z0, CELLS), cx = x0 - sx * CELLS, cz = z0 - sz * CELLS;
        float[] square = square(seed, sx, sz);
        double near = square[cx * (CELLS + 1) + cz] * (1 - fz) + square[cx * (CELLS + 1) + cz + 1] * fz;
        double far = square[(cx + 1) * (CELLS + 1) + cz] * (1 - fz) + square[(cx + 1) * (CELLS + 1) + cz + 1] * fz;
        return near * (1 - fx) + far * fx;
    }

    private float[] square(long seed, int sx, int sz) {
        Squares kept = squares.get();
        long place = (long) sx << 32 ^ sz & 0xFFFFFFFFL;
        int slot = (sx * 31 + sz & 0x7FFFFFFF) % KEPT;
        if(kept.distances[slot] != null && kept.places[slot] == place && kept.seeds[slot] == seed) return kept.distances[slot];
        if(kept.busy) throw new IllegalStateException("borderDistance can't be used in what decides where the biomes go: it would need itself.");
        kept.busy = true;
        try {
            float[] made = measure(seed, sx, sz);
            kept.distances[slot] = made;
            kept.places[slot] = place;
            kept.seeds[slot] = seed;
            return made;
        } finally {
            kept.busy = false;
        }
    }

    private float[] measure(long seed, int sx, int sz) {
        BiomeProvider provider = pack.getBiomeProvider();
        int side = CELLS + 1 + REACH * 2;
        Object[] biomes = new Object[side * side];
        for(int x = 0; x < side; x++) {
            for(int z = 0; z < side; z++) {
                biomes[x * side + z] = provider.getBiome((sx * CELLS + x - REACH) * STEP, 0, (sz * CELLS + z - REACH) * STEP, seed);
            }
        }
        float[] out = new float[(CELLS + 1) * (CELLS + 1)];
        Arrays.fill(out, MOST);
        for(int x = 0; x <= CELLS; x++) {
            for(int z = 0; z <= CELLS; z++) {
                Object here = biomes[(x + REACH) * side + z + REACH];
                int best = REACH * REACH;
                for(int dx = -REACH; dx <= REACH; dx++) {
                    if(dx * dx >= best) continue;
                    for(int dz = -REACH; dz <= REACH; dz++) {
                        int d = dx * dx + dz * dz;
                        if(d < best && biomes[(x + REACH + dx) * side + z + REACH + dz] != here) best = d;
                    }
                }
                // The border is between the two places, not at the other.
                if(best < REACH * REACH) out[x * (CELLS + 1) + z] = (float) Math.max(0, Math.sqrt(best) * STEP - STEP / 2.0);
            }
        }
        return out;
    }

    @Override
    public Stage stage() {
        return Stage.BIOMES;
    }

    @Override
    public String written() {
        return "borderDistance";
    }

    @Override
    public int getArgNumber() {
        return 2;
    }

    @Override
    public Statefulness statefulness() {
        return Statefulness.CONTEXTUAL;
    }
}
