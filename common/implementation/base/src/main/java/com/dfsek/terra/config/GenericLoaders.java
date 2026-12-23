/*
 * This file is part of Terra.
 *
 * Terra is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Terra is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Terra.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.dfsek.terra.config;

import ca.solostudios.strata.version.*;
import com.dfsek.paralithic.eval.parser.Parser.ParseOptions;
import com.dfsek.tectonic.api.TypeRegistry;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.addon.BaseAddon;
import com.dfsek.terra.api.block.*;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.tectonic.LoaderRegistrar;
import com.dfsek.terra.api.util.Range;
import com.dfsek.terra.api.util.collection.*;
import com.dfsek.terra.api.util.vector.Vector3;
import com.dfsek.terra.config.loaders.*;

import java.util.LinkedHashMap;


public class GenericLoaders implements LoaderRegistrar {
  private final Platform platform;
  
  public GenericLoaders(Platform platform) {
    this.platform = platform;
  }
  
  @Override
  public void register(TypeRegistry registry) {
    registry.registerLoader(ProbabilityCollection.class, new ProbabilityCollectionLoader())
      .registerLoader(Range.class, new RangeLoader())
      .registerLoader(Version.class, new VersionLoader())
      .registerLoader(MaterialSet.class, new MaterialSetLoader())
      .registerLoader(MaterialSetFilter.class, new MaterialSetFilterLoader())
      //.registerLoader(Condition.class, new ConditionLoader())
      .registerLoader(VersionRange.class, new VersionRangeLoader())
      .registerLoader(LinkedHashMap.class, new LinkedHashMapLoader())
      .registerLoader(Vector3.class, new Vector3Loader())
      .registerLoader(ParseOptions.class, ExpressionParserOptionsTemplate::new);
    
    if (platform != null) {
      registry.registerLoader(BaseAddon.class, platform.getAddons())
        .registerLoader(BlockType.class, (type, object, configLoader, depthTracker) -> platform.getWorldHandle().createBlockState((String) object).getBlockType())
        .registerLoader(BlockState.class, (type, object, configLoader, depthTracker) -> platform.getWorldHandle().createBlockState((String) object))
        .registerLoader(Tag.class, (type, object, configLoader, depthTracker) -> platform.getWorldHandle().createTag((String) object));
    }
  }
}
