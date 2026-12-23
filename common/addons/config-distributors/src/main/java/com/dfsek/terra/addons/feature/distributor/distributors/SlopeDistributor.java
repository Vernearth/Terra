package com.dfsek.terra.addons.feature.distributor.distributors;

import com.dfsek.terra.api.structure.feature.Distributor;
import com.dfsek.terra.api.world.WritableWorld;

public class SlopeDistributor implements Distributor {
  
  private final double minSlope;
  private final double maxSlope;
  
  public SlopeDistributor(double minSlope, double maxSlope) {
    this.minSlope = Math.toRadians(minSlope);
    this.maxSlope = Math.toRadians(maxSlope);
  }
  
  @Override
  public boolean matches(WritableWorld world, int x, int z, long seed) {
    double dx = getSlopeAt(x + 1, z, world) - getSlopeAt(x - 1, z, world);
    double dz = getSlopeAt(x, z + 1, world) - getSlopeAt(x, z - 1, world);
    double slope = Math.atan(Math.sqrt(dx * dx + dz * dz));
    return slope >= minSlope && slope <= maxSlope;
  }
  
  @Override
  public boolean matches(int x, int z, long seed) {
    return false;
  }
  
  private double getSlopeAt(int x, int z, WritableWorld world) {
    return world.getHeightAt(x, z);
  }
}
