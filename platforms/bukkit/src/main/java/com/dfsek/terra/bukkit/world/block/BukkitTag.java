package com.dfsek.terra.bukkit.world.block;

import com.dfsek.terra.api.block.*;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.bukkit.world.block.data.BukkitBlockState;
import org.bukkit.Material;

import java.util.Set;
import java.util.stream.Collectors;

public record BukkitTag(org.bukkit.Tag<Material> tag) implements Tag {
  
  @Override
  public Set<BlockType> values() {
    return tag.getValues().stream().map(BukkitBlockTypeAndItem::new).collect(Collectors.toSet());
  }
  
  @Override
  public boolean isTagged(BlockType type) {
    return tag.isTagged(((BukkitBlockTypeAndItem) type).getHandle());
  }
  
  @Override
  public boolean isTagged(BlockState state) {
    return tag.isTagged(((BukkitBlockState) state).getHandle().getMaterial());
  }
  
  @Override
  public org.bukkit.Tag<Material> getHandle() {
    return tag;
  }
}
