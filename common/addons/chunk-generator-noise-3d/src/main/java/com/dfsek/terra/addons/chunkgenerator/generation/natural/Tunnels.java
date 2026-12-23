package com.dfsek.terra.addons.chunkgenerator.generation.natural;

import com.dfsek.terra.api.noise.NoiseSampler;


/**
 * Ways through the rock that know where they go: in each column everything above the floor and up to the roof is open, and the land above the
 * roof stays. Where the land is lower than the roof the tunnel comes out, and its mouth is there.
 * <p>
 * The water of {@link Waters} runs in them too. Without a tunnel it lies under the open sky and cuts all the land above it.
 *
 * @param floor the highest block under the open space of each column, or anything not below the roof where there is no tunnel
 * @param roof  the highest open block
 */
public record Tunnels(NoiseSampler floor, NoiseSampler roof) {
    /** Blocks of rock between a tunnel and the other caves above it. */
    private static final int ROCK = 4;

    public Column column(long seed, int x, int z) {
        double top = roof.noise(seed, x, z);
        if(!(top > -1000)) return null;
        int high = (int) Math.floor(top), low = (int) Math.floor(floor.noise(seed, x, z));
        return high > low ? new Column(low, high) : null;
    }

    /** Blocks around a tunnel whose rock belongs to it. */
    static final int LINING = 3;

    /** The tunnels of a chunk, with the rock around them: that of the next chunks too. */
    public Chunk chunk(long seed, int minX, int minZ) {
        Chunk chunk = new Chunk(new Column[Chunk.SIDE * Chunk.SIDE], new int[256], new int[256]);
        boolean any = false;
        for(int x = 0; x < Chunk.SIDE; x++) for(int z = 0; z < Chunk.SIDE; z++) {
            any |= (chunk.columns[x * Chunk.SIDE + z] = column(seed, minX + x - LINING, minZ + z - LINING)) != null;
        }
        if(!any) return null;
        for(int x = 0; x < 16; x++) for(int z = 0; z < 16; z++) {
            int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            for(int dx = 0; dx <= LINING * 2; dx++) for(int dz = 0; dz <= LINING * 2; dz++) {
                Column near = chunk.columns[(x + dx) * Chunk.SIDE + z + dz];
                if(near == null) continue;
                low = Math.min(low, near.floor);
                high = Math.max(high, near.roof);
            }
            chunk.low[x << 4 | z] = low;
            chunk.high[x << 4 | z] = high;
        }
        return chunk;
    }

    public record Chunk(Column[] columns, int[] low, int[] high) {
        private static final int SIDE = 16 + LINING * 2;

        /** The tunnel of a column of the chunk, or null. */
        public Column column(int x, int z) {
            return columns[(x + LINING) * SIDE + z + LINING];
        }

        /** Whether the rock there is seen from a tunnel, or nearly: -1 for a wall, -2 for a roof, 0 for what no tunnel comes near to. */
        public int lining(int x, int y, int z) {
            int at = x << 4 | z;
            if(high[at] == Integer.MIN_VALUE || y <= low[at] - 1 || y > high[at] + LINING) return 0;
            Column own = column(x, z);
            return own != null && y > own.roof ? -2 : -1;
        }
    }

    public record Column(int floor, int roof) {
        public boolean open(int y) {
            return y > floor && y <= roof;
        }

        /** Whether the land goes on over it. */
        public boolean covered(int ground) {
            return ground > roof;
        }

        /** Whether another cave can open above it. */
        public boolean caves(int y) {
            return y > roof + ROCK;
        }

        /** The height of the ground that is seen from the sky. */
        public int surface(int ground) {
            return covered(ground) ? ground : Math.min(ground, floor);
        }
    }
}
