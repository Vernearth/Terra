package com.dfsek.terra.addons.noise.samplers.noise;

public class GravityWellNoise extends NoiseFunction {
  
  private double strength = 0.002;
  
  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    double r2 = x * x + y * y;
    return 1.0 / (1.0 + r2 * strength) * 2 - 1;
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y, double z) {
    double r2 = x * x + y * y + z * z;
    return 1.0 / (1.0 + r2 * strength) * 2 - 1;
  }
  
  public void setStrength(double strength) {
    this.strength = strength;
  }
}
