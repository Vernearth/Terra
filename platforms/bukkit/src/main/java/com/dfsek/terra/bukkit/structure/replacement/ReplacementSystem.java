package com.dfsek.terra.bukkit.structure.replacement;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.util.generic.pair.Pair;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.*;

public class ReplacementSystem implements ObjectTemplate<ReplacementSystem> {
  @Value("rules")
  @Default
  public @Meta List<@Meta ReplacementRule> rules = new ObjectArrayList<>();
  
  public Pair<BlockState, Boolean> getReplacement(List<@Meta ReplacementRule> rules, BlockState existing, int posX, int posY, int posZ, int originX, int originY, int originZ, Random random) {
    for (var rule : rules) {
      if (rule.matches(existing, posX, posY, posZ, originX, originY, originZ)) {
        return rule.getReplacement(existing, posX, posY, posZ, originX, originY, originZ, random);
      }
    }
    
    return Pair.of(existing, false);
  }
  
  public List<ReplacementRule> getRules() {
    return rules;
  }
  
  public List<ReplacementRule> getOneTryRules(Random random) {
    List<ReplacementRule> result = new ObjectArrayList<>(rules.size());
    for (var rule : rules) {
      if (rule.testChance(random)) {
        result.add(rule);
      }
    }
    
    return result;
  }
  
  public void addRule(ReplacementRule rule) {
    rules.add(rule);
  }
  
  @Override
  public ReplacementSystem get() {
    return this;
  }
}
