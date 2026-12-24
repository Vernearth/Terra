package com.dfsek.terra.bukkit.structure.replacement;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.util.generic.pair.Pair;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.*;

public class ReplacementRule {
  public List<BlockReplacement> replacements = new ObjectArrayList<>();
  private PositionAwareCondition condition;
  public double chance = 1.0;
  
  /**
   * Sets the condition for this rule.
   * If the provided condition is not PositionAware, it will be wrapped.
   */
  public void setCondition(PositionAwareCondition condition) {
    this.condition = condition;
  }
  
  /**
   * Gets the condition for this rule.
   */
  public PositionAwareCondition getCondition() {
    return condition;
  }
  
  public boolean testChance(Random random) {
    if (chance >= 1.0) return true;
    if (chance <= 0.0) return false;
    return random.nextDouble() <= chance;
  }
  
  /**
   * Checks if the block matches the condition with position information.
   *
   * @param existing The block state to test
   * @return true if the condition is met, false otherwise
   */
  public boolean matches(BlockState existing, int posX, int posY, int posZ, int originX, int originY, int originZ) {
    return condition.test(existing, posX, posY, posZ, originX, originY, originZ);
  }
  
  /**
   * Gets a replacement for the given block state, using position information if available.
   *
   * @param existing The existing block state
   * @param random   The random number generator to use for chance-based replacements
   * @return A pair containing the replacement block state and a boolean indicating if a replacement was made
   */
  public Pair<BlockState, Boolean> getReplacement(BlockState existing, int posX, int posY, int posZ, int originX, int originY, int originZ, Random random) {
    for (var replacement : replacements) {
      if (replacement.testChance(random) && replacement.canReplace(existing, posX, posY, posZ, originX, originY, originZ)) {
        return replacement.getReplacement(existing, random);
      }
    }
    
    return Pair.of(existing, false);
  }
}
