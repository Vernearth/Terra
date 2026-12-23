package com.dfsek.terra.addons.noise.samplers.noise;

public class DiamondLatticeNoise extends NoiseFunction {
  
  private double diamondFrequency = 0.05;
  
  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    double v = Math.abs(x) + Math.abs(y);
    return Math.sin(v * diamondFrequency);
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y, double z) {
    double v = Math.abs(x) + Math.abs(y) + Math.abs(z);
    return Math.sin(v * diamondFrequency);
  }
  
  public void setDiamondFrequency(double diamondFrequency) {
    this.diamondFrequency = diamondFrequency;
  }
}
