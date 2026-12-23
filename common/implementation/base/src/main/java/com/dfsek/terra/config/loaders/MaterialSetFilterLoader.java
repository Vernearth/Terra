package com.dfsek.terra.config.loaders;

import com.dfsek.tectonic.api.depth.DepthTracker;
import com.dfsek.tectonic.api.exception.LoadException;
import com.dfsek.tectonic.api.loader.ConfigLoader;
import com.dfsek.tectonic.api.loader.type.TypeLoader;
import com.dfsek.terra.api.block.BlockType;
import com.dfsek.terra.api.util.collection.MaterialSetFilter;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.AnnotatedType;
import java.util.*;

public class MaterialSetFilterLoader implements TypeLoader<MaterialSetFilter> {
  @Override
  public MaterialSetFilter load(@NotNull AnnotatedType type, @NotNull Object o, @NotNull ConfigLoader configLoader, DepthTracker depthTracker) throws LoadException {
    if (o instanceof Map<?, ?> map) {
      boolean isWhitelist = true;
      
      if (map.containsKey("mode")) {
        String mode = String.valueOf(map.get("mode")).toLowerCase();
        if ("blacklist".equals(mode) || "false".equals(mode)) {
          isWhitelist = false;
        }
      }
      
      Object materialsObj = map.get("materials");
      if (materialsObj == null) {
        throw new LoadException("Missing 'materials' key in MaterialSetFilter configuration", depthTracker);
      }
      
      return loadFromList(materialsObj, configLoader, depthTracker, isWhitelist);
    }
    
    return loadFromList(o, configLoader, depthTracker, true);
  }
  
  private MaterialSetFilter loadFromList(Object listObj, ConfigLoader configLoader, DepthTracker depthTracker, boolean isWhitelist) throws LoadException {
    if (!(listObj instanceof List)) {
      throw new LoadException("Expected list of materials or configuration object, got " + listObj.getClass().getSimpleName(), depthTracker);
    }
    
    List<String> stringData = (List<String>) listObj;
    if (stringData.isEmpty()) {
      return null;
    }
    
    MaterialSetFilter filter = new MaterialSetFilter(isWhitelist);
    
    if (stringData.size() == 1) {
      filter.add(configLoader.loadType(BlockType.class, stringData.get(0), depthTracker));
      return filter;
    }
    
    for (String string : stringData) {
      try {
        filter.add(configLoader.loadType(BlockType.class, string, depthTracker));
      } catch (NullPointerException e) {
        throw new LoadException("Invalid data identifier \"" + string + "\"", e, depthTracker);
      }
    }
    
    return filter;
  }
}
