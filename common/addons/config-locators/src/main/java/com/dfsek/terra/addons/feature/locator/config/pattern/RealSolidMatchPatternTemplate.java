package com.dfsek.terra.addons.feature.locator.config.pattern;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.dfsek.terra.addons.feature.locator.patterns.*;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.util.Range;

public class RealSolidMatchPatternTemplate implements ObjectTemplate<Pattern> {
  @Value("offset")
  private Range offset;
  
  @Value("any-match")
  @Default
  private boolean anyMatch = false;
  
  @Override
  public Pattern get() {
    return new MatchPattern(offset, BlockState::isSolid, anyMatch);
  }
}
