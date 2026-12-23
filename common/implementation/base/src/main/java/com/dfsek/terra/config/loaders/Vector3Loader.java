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

package com.dfsek.terra.config.loaders;

import com.dfsek.tectonic.api.config.template.annotations.Value;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.dfsek.tectonic.api.depth.DepthTracker;
import com.dfsek.tectonic.api.exception.LoadException;
import com.dfsek.tectonic.api.loader.ConfigLoader;
import com.dfsek.tectonic.api.loader.type.TypeLoader;
import com.dfsek.tectonic.impl.MapConfiguration;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.util.vector.Vector3;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.AnnotatedType;
import java.util.Map;


public class Vector3Loader implements TypeLoader<Vector3> {
  @Override
  public Vector3 load(@NotNull AnnotatedType type, @NotNull Object o, @NotNull ConfigLoader configLoader, DepthTracker depthTracker)
    throws LoadException {
    if (o instanceof Map) {
      return configLoader.load(new Vector3MapTemplate(), new MapConfiguration((Map<String, Object>) o), depthTracker).get();
    } else if (o instanceof String str) {
      String[] split = str.split(",", 3);
      if (split.length != 3) {
        throw new LoadException("Vector3 string must have exactly 3 components separated by commas: x,y,z", depthTracker);
      }
      try {
        double x = Double.parseDouble(split[0].trim());
        double y = Double.parseDouble(split[1].trim());
        double z = Double.parseDouble(split[2].trim());
        return Vector3.of(x, y, z);
      } catch (NumberFormatException e) {
        throw new LoadException("Failed to parse Vector3 components: " + str, e, depthTracker);
      }
    } else {
      throw new LoadException("Invalid Vector3 format. Expected Map or String, got: " + o.getClass().getSimpleName(), depthTracker);
    }
  }
  
  /*
   * Template needed so keys can be meta annotated, otherwise the loader could just grab keys directly from the object
   */
  private static class Vector3MapTemplate implements ObjectTemplate<Vector3> {
    @Value("x")
    private @Meta double x;
    
    @Value("y")
    private @Meta double y;
    
    @Value("z")
    private @Meta double z;
    
    @Override
    public Vector3 get() {
      return Vector3.of(x, y, z);
    }
  }
}
