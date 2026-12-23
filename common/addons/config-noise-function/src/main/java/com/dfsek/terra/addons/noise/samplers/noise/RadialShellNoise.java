package com.dfsek.terra.addons.noise.samplers.noise;

public class RadialShellNoise extends NoiseFunction {
  
  private double radialFrequency = 0.1;
  
  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    double r = Math.sqrt(x * x + y * y);
    return Math.sin(r * radialFrequency);
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y, double z) {
    double r = Math.sqrt(x * x + y * y + z * z);
    return Math.sin(r * radialFrequency);
  }
  
  public void setRadialFrequency(double radialFrequency) {
    this.radialFrequency = radialFrequency;
  }
}
