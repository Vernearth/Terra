// Crie o pacote: com/dfsek/terra/addons/sponge/better/replacement/
// E adicione estes arquivos:

// 1. Condition.java
package com.dfsek.terra.api.block;

import com.dfsek.terra.api.block.state.BlockState;

import java.util.function.Predicate;

public interface Condition extends Predicate<BlockState> {
  static Condition always() {
    return state -> true;
  }
  
  static Condition isAir() {
    return BlockState::isAir;
  }
  
  static Condition isSolid() {
    return BlockState::isSolid;
  }
  
  static Condition isLiquid() {
    return BlockState::isLiquid;
  }
  
  static Condition is(BlockType type) {
    return state -> state.is(type);
  }
  
  static Condition isTagged(Tag tag) {
    return tag::isTagged;
  }

  static Condition not(Condition condition) {
    return state -> !condition.test(state);
  }

  static Condition and(Condition... conditions) {
    return state -> {
      for (Condition condition : conditions) {
        if (!condition.test(state)) return false;
      }
      return true;
    };
  }
  
  static Condition or(Condition... conditions) {
    return state -> {
      for (Condition condition : conditions) {
        if (condition.test(state)) return true;
      }
      return false;
    };
  }
}
