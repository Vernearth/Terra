package com.dfsek.terra.bukkit.structure.posprocessor

import com.dfsek.terra.api.util.vector.*
import com.dfsek.terra.api.world.*

/**
 * A position processor that applies a fixed offset to input positions.
 *
 * @property offsetX The x-coordinate offset to apply
 * @property offsetY The y-coordinate offset to apply
 * @property offsetZ The z-coordinate offset to apply
 */
class OffsetPositionProcessor(val offsetX: Int, val offsetY: Int, val offsetZ: Int) : PositionProcessor {

  /**
   * Processes the position by applying the configured offsets.
   *
   * @param pos The input position
   * @return A new position with the offsets applied
   */
  override fun process(world: WritableWorld, pos: Vector3Int.Mutable): Vector3Int {
    return pos.add(offsetX, offsetY, offsetZ)
  }
}
