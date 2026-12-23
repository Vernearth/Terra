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

import com.dfsek.tectonic.api.depth.DepthTracker;
import com.dfsek.tectonic.api.exception.LoadException;
import com.dfsek.tectonic.api.loader.ConfigLoader;
import com.dfsek.tectonic.api.loader.type.TypeLoader;
import com.dfsek.terra.api.util.collection.ProbabilityCollection;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.*;
import java.util.*;
import java.util.Map.Entry;


@SuppressWarnings("unchecked")
public class ProbabilityCollectionLoader implements TypeLoader<ProbabilityCollection<Object>> {
  @Override
  public ProbabilityCollection<Object> load(@NotNull AnnotatedType type, @NotNull Object o, @NotNull ConfigLoader configLoader,
                                            DepthTracker depthTracker) throws LoadException {
    ProbabilityCollection<Object> collection = new ProbabilityCollection<>();
    
    if (type instanceof AnnotatedParameterizedType pType) {
      AnnotatedType generic = pType.getAnnotatedActualTypeArguments()[0];
      switch (o) {
        case Map map1 -> {
          Map<Object, Object> map = (Map<Object, Object>) o;
          if (map.size() == 1) {
            Object onlyKey = map.keySet().iterator().next();
            return new ProbabilityCollection.Singleton<>(configLoader.loadType(generic, onlyKey, depthTracker));
          }
          for (Entry<Object, Object> entry : map.entrySet()) {
            collection.add(configLoader.loadType(generic, entry.getKey(), depthTracker.entry((String) entry.getKey())),
              configLoader.loadType(Integer.class, entry.getValue(), depthTracker.entry((String) entry.getKey())));
          }
        }
        case List list1 -> {
          List<Map<Object, Object>> list = (List<Map<Object, Object>>) o;
          if (list.size() == 1) {
            Map<Object, Object> map = list.getFirst();
            if (map.size() == 1) {
              for (Object value : map.keySet()) {
                return new ProbabilityCollection.Singleton<>(configLoader.loadType(generic, value, depthTracker));
              }
            }
          }
          for (int i = 0; i < list.size(); i++) {
            Map<Object, Object> map = list.get(i);
            for (Entry<Object, Object> entry : map.entrySet()) {
              if (entry.getValue() == null)
                throw new LoadException("No probability defined for entry \"" + entry.getKey() + "\"",
                  depthTracker);
              Object val = configLoader.loadType(generic, entry.getKey(), depthTracker.index(i).entry((String) entry.getKey()));
              collection.add(val,
                configLoader.loadType(Integer.class, entry.getValue(), depthTracker.entry((String) entry.getKey())));
            }
          }
        }
        case String s -> {
          return new ProbabilityCollection.Singleton<>(configLoader.loadType(generic, o, depthTracker));
        }
        default -> throw new LoadException("Malformed Probability Collection: " + o, depthTracker);
      }
    } else throw new LoadException("Unable to load config! Could not retrieve parameterized type: " + type, depthTracker);
    
    
    return collection;
  }
  
}
