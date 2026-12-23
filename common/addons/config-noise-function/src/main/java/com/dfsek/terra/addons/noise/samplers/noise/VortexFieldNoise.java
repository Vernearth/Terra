package com.dfsek.terra.addons.noise.samplers.noise;

public class VortexFieldNoise extends NoiseFunction {
  
  private double vortexFrequency = 0.02;
  
  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    return Math.sin((x * y) * vortexFrequency);
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y, double z) {
    return Math.sin((x * z - y) * vortexFrequency);
  }
  
  public void setVortexFrequency(double vortexFrequency) {
    this.vortexFrequency = vortexFrequency;
  }
}
