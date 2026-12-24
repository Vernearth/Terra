package com.dfsek.terra.addons.chunkgenerator.generation.natural;

import java.util.List;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.noise.NoiseSampler;


/**
 * Caves one over the other: each storey has a floor and a roof in each column, like the {@link Tunnels}, and can have water or lava that stands
 * at a height of its own. What two storeys open together is one place, so a floor that goes down into the storey below is a way to it.
 * <p>
 * A fluid never runs: where the next column is open at its height and has none, rock takes its place.
 *
 * @param floors the highest block under the open space of each storey
 * @param roofs  the highest open block, or -1000 where there is nothing
 * @param fluids the highest block of the fluid of each storey, or -1000. May be shorter than the others
 * @param lava   which of them, counted from 0, has lava instead of water. -1 is none
 */
public record Storeys(List<NoiseSampler> floors, List<NoiseSampler> roofs, List<NoiseSampler> fluids, int lava, BlockState molten) {
    /** Blocks around the open space whose rock belongs to it, and that no other cave opens. */
    private static final int LINING = 3;
    private static final int NONE = -1000;

    public static final int CLOSED = 0, OPEN = 1, WATER = 2, LAVA = 3;

    public Storeys {
        if(floors.size() != roofs.size()) throw new IllegalArgumentException("natural.storeys needs as many roofs as floors");
    }

    public Chunk chunk(long seed, int minX, int minZ, int minY, int maxY) {
        int count = floors.size(), height = maxY - minY;
        // floor, roof and fluid of each storey of each column, with those around the chunk
        int[] shape = new int[Chunk.SIDE * Chunk.SIDE * count * 3];
        boolean any = false;
        int highest = NONE;
        for(int x = 0; x < Chunk.SIDE; x++) for(int z = 0; z < Chunk.SIDE; z++) {
            int cx = minX + x - LINING, cz = minZ + z - LINING;
            for(int i = 0; i < count; i++) {
                int at = ((x * Chunk.SIDE + z) * count + i) * 3;
                double top = roofs.get(i).noise(seed, cx, cz);
                shape[at + 1] = shape[at + 2] = NONE;
                if(!(top > NONE)) continue;
                int low = Math.max(minY, (int) Math.floor(floors.get(i).noise(seed, cx, cz))), high = Math.min(maxY - 1, (int) Math.floor(top));
                if(high <= low) continue;
                shape[at] = low;
                shape[at + 1] = high;
                if(i < fluids.size()) shape[at + 2] = Math.max(NONE, (int) Math.floor(fluids.get(i).noise(seed, cx, cz)));
                any = true;
                highest = Math.max(highest, high);
            }
        }
        if(!any) return null;
        byte[] kinds = new byte[Chunk.SIDE * Chunk.SIDE * height];
        for(int column = 0; column < Chunk.SIDE * Chunk.SIDE; column++) {
            for(int i = 0; i < count; i++) {
                int at = (column * count + i) * 3;
                if(shape[at + 1] == NONE) continue;
                for(int y = shape[at] + 1; y <= shape[at + 1]; y++) {
                    byte kind = (byte) (y > shape[at + 2] ? OPEN : i == lava ? LAVA : WATER);
                    int k = column * height + y - minY;
                    if(kinds[k] < kind) kinds[k] = kind;
                }
            }
        }
        return new Chunk(kinds, height, minY, highest);
    }

    /** The storeys of a chunk. The heights are those of the world. */
    public record Chunk(byte[] kinds, int height, int minY, int highest) {
        private static final int SIDE = 16 + LINING * 2;

        private int kind(int column, int y) {
            return y < minY || y >= minY + height ? CLOSED : kinds[column * height + y - minY];
        }

        /** What is there: {@link #CLOSED}, {@link #OPEN}, {@link #WATER} or {@link #LAVA}. */
        public int at(int x, int y, int z) {
            if(y > highest) return CLOSED;
            int column = (x + LINING) * SIDE + z + LINING, own = kind(column, y);
            if(own < WATER) return own;
            // Water beside air would run, and beside lava it would turn to stone
            return holds(own, column + SIDE, y) && holds(own, column - SIDE, y) && holds(own, column + 1, y) && holds(own, column - 1, y) &&
                   holds(own, column, y - 1) ? own : CLOSED;
        }

        private boolean holds(int own, int column, int y) {
            int other = kind(column, y);
            return other == CLOSED || other == own;
        }

        /** Whether the rock there is seen from a storey, or nearly: -1 for a wall, -2 for a roof, 0 for what is far from all of them. */
        public int lining(int x, int y, int z) {
            if(y > highest + LINING) return 0;
            int column = (x + LINING) * SIDE + z + LINING;
            for(int down = 1; down <= LINING; down++) if(kind(column, y - down) != CLOSED) return -2;
            for(int far = 1; far <= LINING; far++) {
                if(kind(column + far * SIDE, y) != CLOSED || kind(column - far * SIDE, y) != CLOSED || kind(column + far, y) != CLOSED || kind(column - far, y) != CLOSED) return -1;
            }
            return kind(column, y + 1) != CLOSED || kind(column, y + 2) != CLOSED ? -1 : 0;
        }

        /** Whether another cave can open the rock there: not where a fluid would run into it. */
        public boolean caves(int x, int y, int z) {
            if(y > highest + LINING) return true;
            int column = (x + LINING) * SIDE + z + LINING;
            for(int up = 0; up <= 1; up++) {
                if(kind(column, y + up) >= WATER) return false;
                for(int far = 1; far <= 2; far++) {
                    if(kind(column + far * SIDE, y + up) >= WATER || kind(column - far * SIDE, y + up) >= WATER || kind(column + far, y + up) >= WATER ||
                       kind(column - far, y + up) >= WATER) return false;
                }
            }
            return true;
        }
    }
}
