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

package com.dfsek.terra.bukkit.generator;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.bukkit.craftbukkit.block.data.CraftBlockData;
import org.bukkit.craftbukkit.generator.CraftChunkData;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.postgen.PostgenCallback;
import com.dfsek.terra.api.world.chunk.generation.ProtoChunk;
import com.dfsek.terra.bukkit.listeners.PostgenListener;
import com.dfsek.terra.bukkit.world.block.data.BukkitBlockState;
import org.bukkit.generator.ChunkGenerator;
import org.jetbrains.annotations.NotNull;


/**
 * A chunk while its terrain is made. Blocks go straight into the sections of the game: nobody else sees the chunk yet and it has no light,
 * so all that the game would do for each one is look at the height maps. {@link #finish} makes those once.
 */
public class BukkitProtoChunk implements ProtoChunk {
  private final ChunkGenerator.ChunkData delegate;
  private final ChunkAccess chunk;
  private final int minHeight, maxHeight;
  
  public BukkitProtoChunk(ChunkGenerator.ChunkData delegate) {
    this.delegate = delegate;
    this.minHeight = delegate.getMinHeight();
    this.maxHeight = delegate.getMaxHeight();
    ChunkAccess found = delegate instanceof CraftChunkData craft ? craft.getHandle() : null;
    this.chunk = found instanceof net.minecraft.world.level.chunk.ProtoChunk proto && !proto.getPersistedStatus().isOrAfter(ChunkStatus.INITIALIZE_LIGHT) ? found : null;
  }
  
  @Override
  public ChunkGenerator.ChunkData getHandle() {
    return delegate;
  }
  
  @Override
  public int getMaxHeight() {
    return maxHeight;
  }
  
  @Override
  public void addPostgenCallback(int globalX, int globalZ, PostgenCallback callback) {
    PostgenListener.INSTANCE.addCallback(globalX, globalZ, callback);
  }
  
  @Override
  public boolean isAccessible(int x, int y, int z) {
    return true;
  }
  
  @Override
  public void setBlock(int x, int y, int z, BlockState data, boolean physics) {
    setBlock(x, y, z, data);
  }
  
  @Override
  public void setBlock(int x, int y, int z, @NotNull BlockState blockState) {
    var data = ((BukkitBlockState) blockState).getHandle();
    var state = ((CraftBlockData) data).getState();
    if (chunk == null || state.hasBlockEntity() || (x | z) >>> 4 != 0 || y < minHeight || y >= maxHeight) {
      delegate.setBlock(x, y, z, data);
      return;
    }
    var section = chunk.getSection(chunk.getSectionIndex(y));
    if (state.is(Blocks.AIR) && section.hasOnlyAir()) return;
    if (section.setBlockState(x, y & 15, z, state, false).hasBlockEntity()) chunk.removeBlockEntity(new BlockPos(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z));
  }
  
  /** After the last block. */
  public void finish() {
    if (chunk != null) Heightmap.primeHeightmaps(chunk, chunk.getPersistedStatus().heightmapsAfter());
  }
  
  @Override
  public @NotNull BlockState getBlock(int x, int y, int z) {
    return BukkitBlockState.newInstance(delegate.getBlockData(x, y, z));
  }
  
  @Override
  public int getMinHeight() {
    return minHeight;
  }
}
