package com.dfsek.terra.addons.feature.distributor.config;

import com.dfsek.tectonic.api.config.template.annotations.Value;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.dfsek.terra.addons.feature.distributor.distributors.SlopeDistributor;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.structure.feature.Distributor;

public class SlopeDistributorTemplate implements ObjectTemplate<Distributor> {
  @Value("min")
  private @Meta double minSlope;
  
  @Value("max")
  private @Meta double maxSlope;
  
  @Override
  public Distributor get() {
    return new SlopeDistributor(minSlope, maxSlope);
  }
}
