package com.dfsek.terra.addons.noise.world;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Arrays;


/**
 * A value for each column of the last chunks that were asked for. A chunk gets its room when it is asked for a second time: what looks at one
 * place far away does not throw out the chunks that are being made.
 * <p>
 * The regions look at every 8th block of an area far larger than that, and several of them at the same ones: those have a room of their own.
 */
abstract class ColumnValues {
    private static final int BITS = 11, MASK = (1 << BITS) - 1, TURN = 47;
    private static final int WIDE_BITS = 9, WIDE_MASK = (1 << WIDE_BITS) - 1, WIDE_TURN = 67;
    private static final VarHandle VALUES = MethodHandles.arrayElementVarHandle(double[].class);
    private static final VarHandle PARTS = MethodHandles.arrayElementVarHandle(Part[].class);
    private static final VarHandle ASKED = MethodHandles.arrayElementVarHandle(long[].class);

    private static final class Part {
        private final long seed;
        private final int x, z;
        private final double[] values = new double[256];

        private Part(long seed, int x, int z) {
            this.seed = seed;
            this.x = x;
            this.z = z;
            Arrays.fill(values, Double.NaN);
        }

        private boolean is(long seed, int x, int z) {
            return this.x == x && this.z == z && this.seed == seed;
        }
    }

    private final Part[] parts = new Part[1 << BITS];
    private final long[] asked = new long[1 << BITS];
    /** Every 8th block, 16 x 16 of them together. */
    private final Part[] wide = new Part[1 << WIDE_BITS];

    /** The value itself: always the same for the same column. */
    abstract double make(long seed, int x, int z);

    double at(long seed, int x, int z) {
        Part part;
        int at;
        if(((x | z) & 7) == 0) {
            part = wide(seed, x >> 7, z >> 7);
            at = (x >> 3 & 15) << 4 | z >> 3 & 15;
        } else {
            part = part(seed, x >> 4, z >> 4);
            if(part == null) return make(seed, x, z);
            at = (x & 15) << 4 | z & 15;
        }
        double known = (double) VALUES.getOpaque(part.values, at);
        if(known != known) VALUES.setOpaque(part.values, at, known = make(seed, x, z));
        return known;
    }

    private Part part(long seed, int x, int z) {
        int at = x + z * TURN & MASK;
        Part part = (Part) PARTS.getAcquire(parts, at);
        if(part != null && part.is(seed, x, z)) return part;
        long key = (seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL) | 1;
        if((long) ASKED.getOpaque(asked, at) != key) {
            ASKED.setOpaque(asked, at, key);
            return null;
        }
        return put(parts, at, part, seed, x, z);
    }

    private Part wide(long seed, int x, int z) {
        int at = x + z * WIDE_TURN & WIDE_MASK;
        Part part = (Part) PARTS.getAcquire(wide, at);
        return part != null && part.is(seed, x, z) ? part : put(wide, at, part, seed, x, z);
    }

    private static Part put(Part[] parts, int at, Part part, long seed, int x, int z) {
        Part mine = new Part(seed, x, z), now = (Part) PARTS.compareAndExchange(parts, at, part, mine);
        // Another thread may have come first with the same one: what it writes there counts
        return now != part && now != null && now.is(seed, x, z) ? now : mine;
    }
}
