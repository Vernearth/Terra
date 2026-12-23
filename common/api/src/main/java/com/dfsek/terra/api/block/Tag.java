package com.dfsek.terra.api.block;

import com.dfsek.terra.api.Handle;
import com.dfsek.terra.api.block.state.BlockState;

import java.util.Set;

public interface Tag extends Handle {
  public Set<BlockType> values();
  
  public boolean isTagged(BlockType type);
  
  public default boolean isTagged(BlockState state) {
    return isTagged(state.getBlockType());
  }
}
