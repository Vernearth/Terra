package com.dfsek.terra.addons.noise.samplers.noise.fractal;

import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.util.MathUtil;

public class PulseFractalSampler extends FractalNoiseFunction {
  
  private double pulseFrequency = 6.0;
  
  public PulseFractalSampler(NoiseSampler input) {
    super(input);
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    double sum = 0;
    double amp = fractalBounding;
    
    for (int i = 0; i < octaves; i++) {
      double noise = input.noise(seed++, x, y);
      double pulse = Math.sin(noise * pulseFrequency);
      
      sum += pulse * amp;
      
      amp *= MathUtil.lerp(weightedStrength, 1.0, Math.abs(pulse));
      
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
      double pulse = Math.sin(noise * pulseFrequency);
      
      sum += pulse * amp;
      
      amp *= MathUtil.lerp(weightedStrength, 1.0, Math.abs(pulse));
      
      x *= lacunarity;
      y *= lacunarity;
      z *= lacunarity;
      amp *= gain;
    }
    
    return sum;
  }
  
  public void setPulseFrequency(double pulseFrequency) {
    this.pulseFrequency = pulseFrequency;
  }
}
