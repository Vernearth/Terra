package com.dfsek.terra.addons.noise;

import org.junit.jupiter.api.Test;

import java.util.function.DoubleBinaryOperator;

import com.dfsek.terra.addons.noise.samplers.noise.*;
import com.dfsek.terra.api.noise.NoiseSampler;

import static org.junit.jupiter.api.Assertions.assertEquals;


/**
 * Pins the exact output of the custom noises, so a refactor or optimization that changes world generation fails here.
 * Every comparison is bit-for-bit (raw long bits), not "close enough".
 */
class NoiseRegressionTest {
    private interface Ref3 { double at(double x, double y, double z); }

    private static void same(double expected, double actual, String what) {
        assertEquals(Double.doubleToRawLongBits(expected), Double.doubleToRawLongBits(actual),
            what + ": expected " + expected + " got " + actual);
    }

    /** f = frequency 1, so the sampler sees the raw coordinates. */
    private static void check(NoiseFunction n, DoubleBinaryOperator ref2, Ref3 ref3) {
        n.setFrequency(1);
        for(double x = -317.25; x < 317; x += 13.7) for(double y = -211.5; y < 211; y += 17.3) {
            same(ref2.applyAsDouble(x, y), n.noise(7, x, y), n.getClass().getSimpleName() + " 2D " + x + "," + y);
            same(ref3.at(x, y * 0.5, y - x), n.noise(7, x, y * 0.5, y - x), n.getClass().getSimpleName() + " 3D");
        }
    }

    @Test
    void trigonometricNoises() {
        check(new WaveInterferenceNoise(),
            (x, y) -> (Math.sin(x * 0.05) + Math.sin(y * 0.07) + Math.sin((x + y) * 0.09)) / 3.0,
            (x, y, z) -> (Math.sin(x * 0.05) + Math.sin(y * 0.07) + Math.sin(z * 0.09)) / 3.0);
        check(new RadialShellNoise(),
            (x, y) -> Math.sin(Math.sqrt(x * x + y * y) * 0.1),
            (x, y, z) -> Math.sin(Math.sqrt(x * x + y * y + z * z) * 0.1));
        check(new DiamondLatticeNoise(),
            (x, y) -> Math.sin((Math.abs(x) + Math.abs(y)) * 0.05),
            (x, y, z) -> Math.sin((Math.abs(x) + Math.abs(y) + Math.abs(z)) * 0.05));
        check(new GravityWellNoise(),
            (x, y) -> 1.0 / (1.0 + (x * x + y * y) * 0.002) * 2 - 1,
            (x, y, z) -> 1.0 / (1.0 + (x * x + y * y + z * z) * 0.002) * 2 - 1);
        check(new VortexFieldNoise(),
            (x, y) -> Math.sin((x * y) * 0.02),
            (x, y, z) -> Math.sin((x * z - y) * 0.02));
        check(new TrueSpiralNoise(),
            (x, y) -> Math.sin(Math.atan2(y, x) * 4.0 + Math.sqrt(x * x + y * y) * 0.15),
            (x, y, z) -> Math.sin(Math.atan2(z, x) * 4.0 + Math.sqrt(x * x + z * z) * 0.15));
        check(new MoirePatternNoise(),
            (x, y) -> (Math.sin(x * 0.07) + Math.sin(y * 0.073)) * 0.5,
            (x, y, z) -> (Math.sin(x * 0.07) + Math.sin(y * 0.073) + Math.sin(z * 0.07)) / 3.0);
    }

    @Test
    void gaborMatchesTheOriginalBitForBit() {
        for(boolean isotropic : new boolean[]{ true, false }) {
            GaborNoiseSampler now = new GaborNoiseSampler();
            LegacyGaborNoiseSampler old = new LegacyGaborNoiseSampler();
            for(var g : new Object[]{ now, old }) {
                if(g instanceof GaborNoiseSampler s) { s.setIsotropic(isotropic); s.setA(0.07); s.setFrequency0(0.4); s.setRotation(0.3); s.setDeviation(1.3); s.setImpulsesPerKernel(48); }
                else { var s = (LegacyGaborNoiseSampler) g; s.setIsotropic(isotropic); s.setA(0.07); s.setFrequency0(0.4); s.setRotation(0.3); s.setDeviation(1.3); s.setImpulsesPerKernel(48); }
            }
            for(NoiseSampler[] pair : new NoiseSampler[][]{ { now, old } }) {
                for(double x = -900; x < 900; x += 37.3) for(double z = -900; z < 900; z += 41.9) {
                    same(pair[1].noise(1234, x, z), pair[0].noise(1234, x, z), "gabor 2D iso=" + isotropic);
                    same(pair[1].noise(99, x, 64, z), pair[0].noise(99, x, 64, z), "gabor 3D iso=" + isotropic);
                }
            }
        }
    }
}
