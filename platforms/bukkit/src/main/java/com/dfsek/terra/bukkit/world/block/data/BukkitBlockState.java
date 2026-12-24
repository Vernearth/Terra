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

package com.dfsek.terra.bukkit.world.block.data;

import com.dfsek.terra.api.block.BlockType;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.block.state.properties.Property;
import com.dfsek.terra.api.util.Rotation;
import com.dfsek.terra.bukkit.util.BukkitUtils;
import com.dfsek.terra.bukkit.world.BukkitAdapter;
import com.dfsek.terra.bukkit.world.block.BukkitBlockTypeAndItem;
import org.bukkit.*;
import org.bukkit.craftbukkit.block.data.CraftBlockData;


public class BukkitBlockState implements BlockState {
  private CraftBlockData delegate;
  /** The delegate comes from {@link #of} and other states hold it too: copied before anything changes it. */
  private boolean shared;
  
  /** Turning it never makes it air, and this is asked for every block of a column. */
  private final boolean air;

  protected BukkitBlockState(org.bukkit.block.data.BlockData delegate) {
    this.delegate = (CraftBlockData) delegate;
    this.air = delegate.getMaterial().isAir();
  }

  private BukkitBlockState(Known known) {
    this.delegate = known.data;
    this.air = known.air;
    this.shared = true;
  }
  
  public static BlockState newInstance(org.bukkit.block.data.BlockData bukkitData) {
    return new BukkitBlockState(bukkitData);
  }
  
  /** The last states that were read and their block data, made once and shared. A state that takes the place of another only costs a new look. */
  private static final Known[] KNOWN = new Known[4096];
  
  private record Known(net.minecraft.world.level.block.state.BlockState state, CraftBlockData data, boolean air) {
  }
  
  /**
   * A state of the game as a Terra block state, for the hot read paths: no lookup of the block data class and no copy
   * per read. The state is a wrapper of its own over shared data, which is copied the first time it is changed.
   */
  public static BlockState of(net.minecraft.world.level.block.state.BlockState state) {
    int at = System.identityHashCode(state) & KNOWN.length - 1;
    Known found = KNOWN[at];
    if(found == null || found.state != state) KNOWN[at] = found = known(state);
    return new BukkitBlockState(found);
  }

  private static Known known(net.minecraft.world.level.block.state.BlockState state) {
    CraftBlockData data = CraftBlockData.createData(state);
    return new Known(state, data, data.getMaterial().isAir());
  }
  
  
  @Override
  public CraftBlockData getHandle() {
    return delegate;
  }
  
  @Override
  public boolean matches(BlockState data) {
    return delegate.getMaterial() == ((BukkitBlockState) data).delegate.getMaterial();
  }
  
  @Override
  public <T extends Comparable<T>> boolean has(Property<T> property) {
    return false;
  }
  
  @Override
  public <T extends Comparable<T>> T get(Property<T> property) {
    return null;
  }
  
  @Override
  public <T extends Comparable<T>> BlockState set(Property<T> property, T value) {
    return null;
  }
  
  @Override
  public void rotate(Rotation rotation) {
    if (BukkitUtils.shouldIgnoreRotation(delegate)) {
      return;
    }
    
    if(shared) {
      delegate = (CraftBlockData) delegate.clone();
      shared = false;
    }
    delegate.rotate(BukkitAdapter.adapt(rotation));
  }
  
  @Override
  public BlockState rotateCopy(Rotation rotation) {
    if (BukkitUtils.shouldIgnoreRotation(delegate)) {
      return this;
    }
    
    var copy = delegate.clone();
    copy.rotate(BukkitAdapter.adapt(rotation));
    return newInstance(copy);
  }
  
  @Override
  public BlockType getBlockType() {
    return BukkitAdapter.adapt(delegate.getMaterial());
  }
  
  @Override
  public String getAsString(boolean properties) {
    return delegate.getAsString(!properties);
  }
  
  @Override
  public boolean is(BlockType type) {
    return delegate.getMaterial() == ((BukkitBlockTypeAndItem) type).getHandle();
  }
  
  @Override
  public boolean is(String tag) {
    var namespace = NamespacedKey.fromString(tag);
    if (namespace == null) return false;
    var tagImpl = Bukkit.getTag(Tag.REGISTRY_BLOCKS, namespace, Material.class);
    if (tagImpl == null) return false;
    return tagImpl.isTagged(delegate.getMaterial());
  }
  
  @Override
  public boolean isAir() {
    return air;
  }
  
  @Override
  public boolean isSolid() {
    return delegate.getMaterial().isSolid();
  }
  
  @Override
  public boolean isOccluding() {
    return delegate.getMaterial().isOccluding();
  }
  
  @Override
  public boolean isBlock() {
    return delegate.getMaterial().isBlock();
  }
  
  @Override
  public boolean isLiquid() {
    var material = delegate.getMaterial();
    return material == Material.WATER || material == Material.LAVA;
  }
  
  @Override
  public boolean isWater() {
    return delegate.getMaterial() == Material.WATER;
  }
  
  @Override
  public boolean isLava() {
    return delegate.getMaterial() == Material.LAVA;
  }
  
  @Override
  public boolean isChest() {
    var material = delegate.getMaterial();
    return material == Material.CHEST || material == Material.TRAPPED_CHEST || material == Material.SHULKER_BOX;
  }
  
  public net.minecraft.world.level.block.state.BlockState asNms() {
    return delegate.getState();
  }
}
