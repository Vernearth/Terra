package com.dfsek.terra.addons.noise.samplers.noise;

public class MoirePatternNoise extends NoiseFunction {
  
  private double f1 = 0.07;
  private double f2 = 0.073;
  
  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    return (Math.sin(x * f1) + Math.sin(y * f2)) * 0.5;
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y, double z) {
    return (Math.sin(x * f1) + Math.sin(y * f2) + Math.sin(z * f1)) / 3.0;
  }
  
  public void setF1(double f1) {
    this.f1 = f1;
  }
  
  public void setF2(double f2) {
    this.f2 = f2;
  }
}
