package com.dfsek.terra.addons.noise.samplers.noise.fractal;

import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.util.MathUtil;

public class SpiralFoldFractalSampler extends FractalNoiseFunction {
  
  private double spiralStrength = 0.5;
  
  public SpiralFoldFractalSampler(NoiseSampler input) {
    super(input);
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    double sum = 0;
    double amp = fractalBounding;
    
    for (int i = 0; i < octaves; i++) {
      double r = Math.sqrt(x * x + y * y);
      double nx = x + r * spiralStrength;
      double ny = y + r * spiralStrength;
      
      double noise = input.noise(seed++, nx, ny);
      
      sum += noise * amp;
      
      amp *= MathUtil.lerp(weightedStrength, 1.0, Math.abs(noise));
      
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
      double r = Math.sqrt(x * x + z * z);
      double nx = x + r * spiralStrength;
      double nz = z + r * spiralStrength;
      
      double noise = input.noise(seed++, nx, y, nz);
      
      sum += noise * amp;
      
      amp *= MathUtil.lerp(weightedStrength, 1.0, Math.abs(noise));
      
      x *= lacunarity;
      y *= lacunarity;
      z *= lacunarity;
      amp *= gain;
    }
    
    return sum;
  }
  
  public void setSpiralStrength(double spiralStrength) {
    this.spiralStrength = spiralStrength;
  }
}
