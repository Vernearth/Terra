package com.dfsek.terra.addons.biome.extrusion.api;

import com.dfsek.terra.api.world.biome.Biome;

import java.util.Collection;


public interface Extrusion {
    Biome extrude(Biome original, int x, int y, int z, long seed);

    Collection<Biome> getBiomes();

    /** The same for one column, where it can remember what it found. Only for one thread. */
    default InColumn inColumn(int x, int z, long seed) {
        return new InColumn() {
            private int y;

            @Override
            public Biome extrude(Biome original, int y) {
                this.y = y;
                return Extrusion.this.extrude(original, x, y, z, seed);
            }

            @Override
            public int from() {
                return y;
            }

            @Override
            public int to() {
                return y;
            }
        };
    }

    /** An extrusion in one column. */
    interface InColumn {
        Biome extrude(Biome original, int y);

        /** The lowest height where the biome given last comes out the same, for the same original. */
        int from();

        /** The highest one. */
        int to();
    }
}
