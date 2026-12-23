package com.dfsek.terra.api.postgen

import com.dfsek.terra.api.block.state.*
import com.dfsek.terra.api.world.*
import com.dfsek.terra.api.world.chunk.*

data class ScheduledBlockPostgenCallback(val x: Int, val y: Int, val z: Int, val state: BlockState, val physics: Boolean) : PostgenCallback {
  override fun postgen(world: WritableWorld, chunk: Chunk) {
    chunk.setBlock(x and 15, y, z and 15, state, physics)
  }
}
