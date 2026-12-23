/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.samplers.noise;

import com.dfsek.terra.addons.noise.samplers.noise.random.WhiteNoiseSampler;
import com.dfsek.terra.api.util.MathUtil;


public class GaborNoiseSampler extends NoiseFunction {
    private final WhiteNoiseSampler rand;
    private double k = 1.0;
    private double a = 0.1;
    private double f0 = 0.625;
    private double kernelRadius = (Math.sqrt(-Math.log(0.05) / Math.PI) / a);
    private double impulsesPerKernel = 64.0d;
    private double impulseDensity = (impulsesPerKernel / (Math.PI * kernelRadius * kernelRadius));
    private double impulsesPerCell = impulseDensity * kernelRadius * kernelRadius;
    private double g = Math.exp(-impulsesPerCell);
    private double omega0 = Math.PI * 0.25;
    private boolean isotropic = true;
    // Constants of gabor(), refreshed by the setters. Each one is computed with the exact same expression the
    // kernel used inline (same operation order), so the output is bit-for-bit identical.
    private double expFactor = -Math.PI * (a * a);
    private double waveFactor = 2 * Math.PI * f0;
    private double cosOmega0 = MathUtil.cos(omega0);
    private double sinOmega0 = MathUtil.sin(omega0);


    public GaborNoiseSampler() {
        rand = new WhiteNoiseSampler();
    }

    private void recalculateKernel() {
        expFactor = -Math.PI * (a * a);
        waveFactor = 2 * Math.PI * f0;
        cosOmega0 = MathUtil.cos(omega0);
        sinOmega0 = MathUtil.sin(omega0);
    }

    private void recalculateRadiusAndDensity() {
        kernelRadius = (Math.sqrt(-Math.log(0.05) / Math.PI) / this.a);
        impulseDensity = (impulsesPerKernel / (Math.PI * kernelRadius * kernelRadius));
        impulsesPerCell = impulseDensity * kernelRadius * kernelRadius;
        g = Math.exp(-impulsesPerCell);
    }

    private double gaborNoise(long seed, double x, double y) {
        x /= kernelRadius;
        y /= kernelRadius;
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        double xf = x - xi;
        double yf = y - yi;
        double noise = 0;
        for(int dx = -1; dx <= 1; dx++) {
            for(int dz = -1; dz <= 1; dz++) {
                noise += calculateCell(seed, xi + dx, yi + dz, xf - dx, yf - dz);
            }
        }
        return noise;
    }

    private double calculateCell(long seed, int xi, int yi, double x, double y) {
        long mashedSeed = MathUtil.murmur64(31L * xi + yi) + seed;

        double gaussianSource = (rand.getNoiseRaw(mashedSeed++) + 1) / 2;
        int impulses = 0;
        while(gaussianSource > g) {
            impulses++;
            gaussianSource *= (rand.getNoiseRaw(mashedSeed++) + 1) / 2;
        }

        if(impulses == 0) return 0;
        // the kernel position does not change between impulses: scale and square it once per cell
        double kx = x * kernelRadius;
        double ky = y * kernelRadius;
        double envelope = Math.exp(expFactor * (kx * kx + ky * ky));
        double noise = 0;
        for(int i = 0; i < impulses; i++) {
            double weight = rand.getNoiseRaw(mashedSeed++);
            double wave;
            if(isotropic) {
                double omega = (rand.getNoiseRaw(mashedSeed++) + 1) * Math.PI;
                wave = waveFactor * (kx * MathUtil.cos(omega) + ky * MathUtil.sin(omega));
            } else {
                wave = waveFactor * (kx * cosOmega0 + ky * sinOmega0);
            }
            noise += weight * (k * (envelope * MathUtil.cos(wave)));
        }
        return noise;
    }

    public void setA(double a) {
        this.a = a;
        recalculateRadiusAndDensity();
        recalculateKernel();
    }

    public void setDeviation(double k) {
        this.k = k;
    }

    public void setFrequency0(double f0) {
        this.f0 = f0;
        recalculateKernel();
    }

    public void setImpulsesPerKernel(double impulsesPerKernel) {
        this.impulsesPerKernel = impulsesPerKernel;
        recalculateRadiusAndDensity();
    }

    public void setIsotropic(boolean isotropic) {
        this.isotropic = isotropic;
    }

    public void setRotation(double omega0) {
        this.omega0 = Math.PI * omega0;
        recalculateKernel();
    }

    @Override
    public double getNoiseRaw(long seed, double x, double z) {
        return gaborNoise(seed, x, z);
    }

    @Override
    public double getNoiseRaw(long seed, double x, double y, double z) {
        return gaborNoise(seed, x, z);
    }
}
