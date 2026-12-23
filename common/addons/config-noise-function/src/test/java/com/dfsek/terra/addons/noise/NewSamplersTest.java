package com.dfsek.terra.addons.noise;

import org.junit.jupiter.api.Test;

import com.dfsek.terra.addons.noise.normalizer.*;
import com.dfsek.terra.addons.noise.samplers.BlendSampler;
import com.dfsek.terra.addons.noise.samplers.noise.CheckerboardNoise;
import com.dfsek.terra.addons.noise.samplers.noise.FoldedPlaneNoise;
import com.dfsek.terra.addons.noise.samplers.noise.fractal.BillowFractalSampler;
import com.dfsek.terra.addons.noise.samplers.noise.fractal.HybridMultiFractalSampler;
import com.dfsek.terra.addons.noise.samplers.noise.simplex.OpenSimplex2Sampler;
import com.dfsek.terra.api.noise.NoiseSampler;

import static org.junit.jupiter.api.Assertions.*;


class NewSamplersTest {
    private static final NoiseSampler SIMPLEX = new OpenSimplex2Sampler();

    private static NoiseSampler constant(double v) {
        return new NoiseSampler() {
            public double noise(long seed, double x, double y) { return v; }
            public double noise(long seed, double x, double y, double z) { return v; }
        };
    }

    private static void assertInRange(NoiseSampler s) {
        for(int i = -200; i < 200; i += 3) for(int j = -200; j < 200; j += 7) {
            double v2 = s.noise(42, i * 1.3, j * 0.7);
            double v3 = s.noise(42, i * 1.3, j * 0.5, i * 0.9);
            assertTrue(v2 >= -1.0001 && v2 <= 1.0001, "2D out of range: " + v2);
            assertTrue(v3 >= -1.0001 && v3 <= 1.0001, "3D out of range: " + v3);
        }
    }

    @Test
    void foldedPlaneIsSymmetricForNegativeCoordinates() {
        FoldedPlaneNoise n = new FoldedPlaneNoise();
        n.setFrequency(1);
        for(double v = 0.5; v < 200; v += 3.7) {
            // positive side keeps the exact old values; negative side now wraps like it
            double expected = Math.abs((v % 40) - 20) / 20 - 1;
            assertEquals(expected, n.noise(0, v, v), 1e-12);
            assertEquals(n.noise(0, v, v), n.noise(0, v - 40 * 10, v - 40 * 10), 1e-9);
            assertTrue(n.noise(0, -v, -v) <= 0 && n.noise(0, -v, -v) >= -1);
        }
    }

    @Test
    void fractalsStayInRange() {
        BillowFractalSampler billow = new BillowFractalSampler(SIMPLEX);
        billow.setOctaves(5);
        assertInRange(billow);
        HybridMultiFractalSampler hybrid = new HybridMultiFractalSampler(SIMPLEX);
        hybrid.setOctaves(6);
        assertInRange(hybrid);
    }

    @Test
    void normalizers() {
        assertEquals(0.5, new AbsNormalizer(constant(-0.5), false).noise(0, 1, 1));
        assertEquals(0.0, new AbsNormalizer(constant(-0.5), true).noise(0, 1, 1));
        assertEquals(-0.3, new InvertNormalizer(constant(0.3)).noise(0, 1, 1));
        assertEquals(-0.25, new PowerNormalizer(constant(-0.5), 2).noise(0, 1, 1), 1e-12);
        assertEquals(-1, new SmoothstepNormalizer(constant(-0.9), -0.5, 0.5).noise(0, 1, 1));
        assertEquals(1, new SmoothstepNormalizer(constant(0.9), -0.5, 0.5).noise(0, 1, 1));
        assertEquals(0, new SmoothstepNormalizer(constant(0), -0.5, 0.5).noise(0, 1, 1), 1e-12);
    }

    @Test
    void blendPicksAndMixes() {
        NoiseSampler a = constant(-1), b = constant(1);
        assertEquals(-1, new BlendSampler(a, b, constant(-0.5), -0.1, 0.1).noise(0, 0, 0));
        assertEquals(1, new BlendSampler(a, b, constant(0.5), -0.1, 0.1).noise(0, 0, 0, 0));
        assertEquals(0, new BlendSampler(a, b, constant(0), -0.1, 0.1).noise(0, 0, 0), 1e-12);
    }

    @Test
    void checkerboardAlternates() {
        CheckerboardNoise c = new CheckerboardNoise();
        c.setFrequency(1);
        assertEquals(1, c.noise(0, 0.5, 0.5));
        assertEquals(-1, c.noise(0, 1.5, 0.5));
        assertEquals(-1, c.noise(0, -0.5, 0.5));
        assertEquals(1, c.noise(0, -0.5, -0.5));
    }
}
