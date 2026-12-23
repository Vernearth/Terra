package com.dfsek.terra.api.postgen

import com.dfsek.terra.api.world.*
import com.dfsek.terra.api.world.chunk.*

/**
 * Callback interface for post-generation of a chunk.
 */
fun interface PostgenCallback {

  /**
   * Called after a chunk has been generated.
   *
   * @param world The world that has been generated.
   * @param chunk The chunk that has been generated.
   */
  fun postgen(world: WritableWorld, chunk: Chunk)
}
