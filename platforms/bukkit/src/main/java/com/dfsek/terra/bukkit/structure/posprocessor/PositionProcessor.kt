package com.dfsek.terra.bukkit.structure.posprocessor

import com.dfsek.terra.api.util.vector.*
import com.dfsek.terra.api.world.*

/**
 * Position processor.
 */
interface PositionProcessor {

  /**
   * Processes the position.
   */
  fun process(world: WritableWorld, pos: Vector3Int.Mutable): Vector3Int
}
