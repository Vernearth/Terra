package com.dfsek.terra.addons.noise.samplers.noise;

public class WaveInterferenceNoise extends NoiseFunction {
  
  private double freqX = 0.05;
  private double freqY = 0.07;
  private double freqZ = 0.09;
  
  @Override
  public double getNoiseRaw(long seed, double x, double y) {
    double v = Math.sin(x * freqX) + Math.sin(y * freqY) + Math.sin((x + y) * freqZ);
    return v / 3.0;
  }
  
  @Override
  public double getNoiseRaw(long seed, double x, double y, double z) {
    double v = Math.sin(x * freqX) + Math.sin(y * freqY) + Math.sin(z * freqZ);
    return v / 3.0;
  }
  
  public void setFreqX(double freqX) {
    this.freqX = freqX;
  }
  
  public void setFreqY(double freqY) {
    this.freqY = freqY;
  }
  
  public void setFreqZ(double freqZ) {
    this.freqZ = freqZ;
  }
}
