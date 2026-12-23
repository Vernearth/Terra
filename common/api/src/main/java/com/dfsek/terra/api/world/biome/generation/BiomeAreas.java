package com.dfsek.terra.api.world.biome.generation;

import com.dfsek.terra.api.world.biome.Biome;


/**
 * Biomes of whole squares of the world, to look for one. Safe from any thread, and nothing is taken from or put into the caches that the
 * generation of chunks uses.
 */
public interface BiomeAreas {
    /** Side of a square, in blocks. */
    int areaSize();

    /** Blocks between the places of a square that are looked at. */
    int areaStep();

    /**
     * The biomes of a square, {@code n * n} of them with n = areaSize / areaStep rounded up: the one at {@code i * n + j} is at
     * {@code areaX * areaSize + i * areaStep, areaZ * areaSize + j * areaStep}. Borders can be a few blocks off.
     */
    Biome[] area(int areaX, int areaZ, long seed);

    /** What the biome of a column is at a height, for the ones that only exist under or over the ground. */
    default Biome atHeight(Biome column, int x, int y, int z, long seed) {
        return column;
    }

    /** Whether the biome only comes from {@link #atHeight}. */
    default boolean onlyAtHeight(Biome biome) {
        return false;
    }

    /** Of any provider. One that can't do it well is asked place by place. */
    static BiomeAreas of(BiomeProvider provider) {
        if(provider instanceof BiomeAreas areas) return areas;
        if(provider instanceof CachingBiomeProvider caching) return of(caching.getHandle());
        return new BiomeAreas() {
            @Override
            public int areaSize() {
                return 512;
            }

            @Override
            public int areaStep() {
                return 16;
            }

            @Override
            public Biome[] area(int areaX, int areaZ, long seed) {
                Biome[] found = new Biome[32 * 32];
                for(int i = 0; i < 32; i++) for(int j = 0; j < 32; j++) {
                    found[i * 32 + j] = provider.getBiome(areaX * 512 + i * 16, 64, areaZ * 512 + j * 16, seed);
                }
                return found;
            }
        };
    }
}
