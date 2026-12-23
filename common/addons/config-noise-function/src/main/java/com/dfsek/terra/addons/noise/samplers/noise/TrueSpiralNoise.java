package com.dfsek.terra.addons.noise.samplers.noise;

public class TrueSpiralNoise extends NoiseFunction {
  
  private double twists = 4.0;
  private double radialFreq = 0.15;
  
  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    double theta = Math.atan2(y, x);
    double r = Math.sqrt(x * x + y * y);
    return Math.sin(theta * twists + r * radialFreq);
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y, double z) {
    double theta = Math.atan2(z, x);
    double r = Math.sqrt(x * x + z * z);
    return Math.sin(theta * twists + r * radialFreq);
  }
  
  public void setTwists(double twists) {
    this.twists = twists;
  }
  
  public void setRadialFreq(double radialFreq) {
    this.radialFreq = radialFreq;
  }
}
