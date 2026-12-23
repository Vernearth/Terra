package com.dfsek.terra.bukkit.world;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.world.WritableWorld;
import com.dfsek.terra.api.world.chunk.generation.util.Column;
import com.dfsek.terra.bukkit.world.block.data.BukkitBlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;


/**
 * A column of the world while plants look for a place. They read all of it, many times: here a read goes straight to the section, and the
 * same block as the last one is the same object. Only for looking: what a column gives must not be changed.
 */
public final class RegionColumn extends Column<WritableWorld> {
  private final LevelChunkSection[] sections;
  private final int low, high, x, z;
  private net.minecraft.world.level.block.state.BlockState last;
  private BlockState lastBlock;
  
  public RegionColumn(WritableWorld world, ChunkAccess chunk, int x, int z) {
    this(world, chunk.getSections(), x, z, chunk.getMinY(), chunk.getMaxY() + 1, chunk.getMinY(), chunk.getMaxY() + 1);
  }
  
  private RegionColumn(WritableWorld world, LevelChunkSection[] sections, int x, int z, int low, int high, int min, int max) {
    super(x, z, world, min, max);
    this.sections = sections;
    this.x = x & 15;
    this.z = z & 15;
    this.low = low;
    this.high = high;
  }
  
  @Override
  public BlockState getBlock(int y) {
    if (y < low || y >= high) return super.getBlock(y);
    LevelChunkSection section = sections[y - low >> 4];
    var state = section.hasOnlyAir() ? Blocks.AIR.defaultBlockState() : section.getBlockState(x, y & 15, z);
    if (state != last) {
      last = state;
      lastBlock = BukkitBlockState.of(state);
    }
    return lastBlock;
  }
  
  @Override
  public int getTop() {
    int i = sections.length;
    while (i > 0 && sections[i - 1].hasOnlyAir()) i--;
    return low + i * 16;
  }
  
  @Override
  public Column<WritableWorld> clamp(int min, int max) {
    if (min >= max) throw new IllegalArgumentException("Min greater than or equal to max: " + min + ", " + max);
    return new RegionColumn(getWorld(), sections, getX(), getZ(), low, high, min, max);
  }
}
