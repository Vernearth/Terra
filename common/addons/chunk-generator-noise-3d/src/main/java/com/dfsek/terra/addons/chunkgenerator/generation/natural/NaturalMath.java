package com.dfsek.terra.addons.chunkgenerator.generation.natural;

public final class NaturalMath {
    private NaturalMath() {
    }

    /** Hermite smoothstep of t clamped to [0, 1]: zero slope at both ends. */
    public static double smoothstep(double t) {
        if(t <= 0) return 0;
        if(t >= 1) return 1;
        return t * t * (3 - 2 * t);
    }
}
