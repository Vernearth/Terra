package com.dfsek.terra.config.loaders;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.dfsek.tectonic.api.depth.DepthTracker;
import com.dfsek.tectonic.api.exception.LoadException;
import com.dfsek.tectonic.api.loader.ConfigLoader;
import com.dfsek.tectonic.api.loader.type.TypeLoader;
import com.dfsek.tectonic.impl.MapConfiguration;
import com.dfsek.terra.api.block.*;
import com.dfsek.terra.api.config.meta.Meta;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.AnnotatedType;
import java.util.*;

public class ConditionLoader implements TypeLoader<Condition> {
  
  @Override
  public Condition load(@NotNull AnnotatedType annotatedType, @NotNull Object o, @NotNull ConfigLoader loader, DepthTracker depthTracker) throws LoadException {
    if (o instanceof String str) {
      return switch (str.toLowerCase()) {
        case "always" -> Condition.always();
        case "is_air" -> Condition.isAir();
        case "is_solid" -> Condition.isSolid();
        case "is_liquid" -> Condition.isLiquid();
        default -> throw new IllegalArgumentException("Invalid inline condition type: " + str + ". Try using as Map configuration if you want more powerful conditions");
      };
    } else if (o instanceof Map map) {
      return  loader.load(new ConditionTemplate(), new MapConfiguration(map), depthTracker).get();
    }
    throw new IllegalArgumentException("Invalid condition configuration");
  }
  
  public static class ConditionTemplate implements ObjectTemplate<Condition> {
    @Value("type")
    @Description("Condition type (always, is_air, is_solid, is_liquid, is, is_tagged, and, or)")
    private String type;
    
    @Value("tag")
    @Description("Tag for conditions of type 'is_tagged'")
    @Default
    private String tag;
    
    @Value("block")
    @Description("Block type for conditions of type 'is'")
    @Default
    private BlockType blockType;
    
    @Value("conditions")
    @Description("List of conditions for the logical operators 'and' and 'or'")
    @Default
    private List<@Meta Condition> conditions;
    
    @Override
    public Condition get() {
      return switch (type.toLowerCase()) {
        case "always" -> Condition.always();
        case "is_air" -> Condition.isAir();
        case "is_solid" -> Condition.isSolid();
        case "is_liquid" -> Condition.isLiquid();
        case "is" -> {
          if (blockType == null) {
            throw new IllegalArgumentException("'block' must be specified for 'is' condition");
          }
          yield Condition.is(blockType);
        }
//        case "is_tagged" -> {
//          if (tag == null) {
//            throw new IllegalArgumentException("'tag' must be specified for 'is_tagged' condition");
//          }
//          yield Condition.isTagged(tag);
//        }
        case "and" -> {
          if (conditions == null || conditions.isEmpty()) {
            throw new IllegalArgumentException("'conditions' must be specified for 'and' condition");
          }
          yield Condition.and(conditions.toArray(new Condition[0]));
        }
        case "or" -> {
          if (conditions == null || conditions.isEmpty()) {
            throw new IllegalArgumentException("'conditions' must be specified for 'or' condition");
          }
          yield Condition.or(conditions.toArray(new Condition[0]));
        }
        default -> throw new IllegalArgumentException("Unknown condition type: " + type);
      };
    }
  }
}
