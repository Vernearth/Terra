/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.feature.locator.config.pattern;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.dfsek.terra.addons.feature.locator.patterns.*;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.util.Range;


public class SingleBlockMatchPatternTemplate implements ObjectTemplate<Pattern> {
  @Value("block")
  private @Meta BlockState block;
  
  @Value("offset")
  private @Meta Range offset;
  
  @Value("any-match")
  @Default
  private boolean anyMatch = false;
  
  @Override
  public Pattern get() {
    return new MatchPattern(offset, block::matches, anyMatch);
  }
}
