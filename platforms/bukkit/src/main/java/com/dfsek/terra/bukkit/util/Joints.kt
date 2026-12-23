package com.dfsek.terra.bukkit.util

import it.unimi.dsi.fastutil.longs.LongOpenHashSet
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.ScheduledTickAccess
import net.minecraft.world.level.block.*
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.util.RandomSource

/**
 * Blocks that join the ones beside them: fences, gates, walls, panes and bars. Files and scripts often have them alone, and a block
 * that is written without physics stays as it was written.
 *
 * In a chunk that is being made they are only marked, and the game gives them their shape once, when the chunks around are ready:
 * what it does with its own structures. In a world that is already there, [settle] does the same. No other block is told anything.
 */
object Joints {
  /** For each state of the game, by its number. Asked for every block placed. */
  private val joining = BooleanArray(Block.BLOCK_STATE_REGISTRY.size()) { id ->
    when (Block.BLOCK_STATE_REGISTRY.byId(id)?.block) {
      is CrossCollisionBlock, is WallBlock, is FenceGateBlock -> true
      else -> false
    }
  }

  @JvmStatic
  fun joins(state: BlockState): Boolean = joining.getOrElse(Block.BLOCK_STATE_REGISTRY.getId(state)) { false }

  /** The shape a block has among the ones beside it. [there] is null where the world can't be read, and that side stays as it is. */
  @JvmStatic
  fun shape(state: BlockState, pos: BlockPos, level: LevelReader, ticks: ScheduledTickAccess, random: RandomSource, there: (BlockPos) -> BlockState?): BlockState {
    var shaped = state
    for (side in Direction.entries) {
      val beside = pos.relative(side)
      shaped = shaped.updateShape(level, ticks, pos, side, beside, there(beside) ?: continue, random)
    }
    return shaped
  }

  /** Joins what was just written in a world that players may be in, also with what already stood beside it. Loads no chunk. */
  fun settle(level: ServerLevel, written: LongOpenHashSet) {
    val places = LongOpenHashSet()
    for (place in written) {
      places.add(place)
      for (side in Direction.entries) places.add(BlockPos.offset(place, side))
    }
    for (place in places) {
      val pos = BlockPos.of(place)
      val state = level.getBlockStateIfLoaded(pos) ?: continue
      if (!joins(state)) continue
      val shaped = shape(state, pos, level, level, level.random, level::getBlockStateIfLoaded)
      if (shaped !== state) level.setBlock(pos, shaped, Block.UPDATE_CLIENTS or Block.UPDATE_KNOWN_SHAPE)
    }
  }
}
