package com.dfsek.terra.addons.noise.samplers.noise.fractal;

import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.util.MathUtil;

public class TerraceFractalSampler extends FractalNoiseFunction {
  
  private int steps = 3;
  
  public TerraceFractalSampler(NoiseSampler input) {
    super(input);
  }
  
  private double terrace(double n) {
    return Math.floor(n * steps) / steps;
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    double sum = 0;
    double amp = fractalBounding;
    
    for (int i = 0; i < octaves; i++) {
      double noise = input.noise(seed++, x, y);
      double t = terrace(noise);
      
      sum += t * amp;
      
      amp *= MathUtil.lerp(weightedStrength, 1.0, Math.abs(t));
      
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
      double t = terrace(noise);
      
      sum += t * amp;
      
      amp *= MathUtil.lerp(weightedStrength, 1.0, Math.abs(t));
      
      x *= lacunarity;
      y *= lacunarity;
      z *= lacunarity;
      amp *= gain;
    }
    
    return sum;
  }
  
  public void setSteps(int steps) {
    this.steps = steps;
  }
}
