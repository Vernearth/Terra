package com.dfsek.terra.addons.noise.samplers.noise;

public class FoldedPlaneNoise extends NoiseFunction {
  
  private double scale = 40.0;
  
  private double fold(double v) {
    double m = v % scale;
    // Java's % keeps the sign: wrap negative coordinates into [0, scale) like the positive ones
    if (m < 0) m += scale;
    return Math.abs(m - scale * 0.5) / (scale * 0.5) - 1.0;
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    return (fold(x) + fold(y)) * 0.5;
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y, double z) {
    return (fold(x) + fold(y) + fold(z)) / 3.0;
  }
  
  public void setScale(double scale) {
    this.scale = scale;
  }
}
