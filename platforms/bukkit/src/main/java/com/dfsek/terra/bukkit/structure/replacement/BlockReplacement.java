package com.dfsek.terra.bukkit.structure.replacement;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.util.collection.ProbabilityCollection;
import com.dfsek.terra.api.util.generic.pair.Pair;

import java.util.Random;

public class BlockReplacement {
  
  public ProbabilityCollection<BlockState> replacements;
  public PositionAwareCondition condition;
  public double chance = 1.0;
  public boolean applyUpdate = false;
  
  public boolean canReplace(BlockState existing, int posX, int posY, int posZ, int originX, int originY, int originZ) {
    return condition.test(existing, posX, posY, posZ, originX, originY, originZ);
  }
  
  public Pair<BlockState, Boolean> getReplacement(BlockState existing, Random random) {
    return Pair.of(replacements.get(random), applyUpdate);
  }
  
  public boolean testChance(Random random) {
    if (chance >= 1.0) return true;
    if (chance <= 0.0) return false;
    return random.nextDouble() <= chance;
  }
}

