package com.dfsek.terra.addons.noise.samplers.noise.fractal;

import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.util.MathUtil;

public class PrismFractalSampler extends FractalNoiseFunction {
  
  public PrismFractalSampler(NoiseSampler input) {
    super(input);
  }
  
  private static double prism(double n) {
    return Math.signum(n) * n * n;
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    double sum = 0;
    double amp = fractalBounding;
    
    for (int i = 0; i < octaves; i++) {
      double noise = input.noise(seed++, x, y);
      double transformed = prism(noise);
      
      sum += transformed * amp;
      
      amp *= MathUtil.lerp(weightedStrength, 1.0, Math.abs(transformed));
      
      x *= lacunarity;
      y *= lacunarity;
      amp *= gain;
    }
    
    return sum;
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y, double z) {
    double sum = 0;
    double amp = fractalBounding;
    
    for (int i = 0; i < octaves; i++) {
      double noise = input.noise(seed++, x, y, z);
      double transformed = prism(noise);
      
      sum += transformed * amp;
      
      amp *= MathUtil.lerp(weightedStrength, 1.0, Math.abs(transformed));
      
      x *= lacunarity;
      y *= lacunarity;
      z *= lacunarity;
      amp *= gain;
    }
    
    return sum;
  }
}
