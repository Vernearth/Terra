package com.dfsek.terra.bukkit.structure.posprocessor

import com.dfsek.terra.api.util.vector.*
import com.dfsek.terra.api.world.*

/**
 * A position processor that applies gravity to positions, placing them on top of the highest solid block
 * below their current position, similar to Minecraft's GravityProcessor.
 *
 * @property heightMap The type of heightmap to use for determining the surface
 * @property offset Additional Y offset to apply to the final position
 */
class GravityPositionProcessor(val heightMap: HeightMap = HeightMap.WORLD_SURFACE, val offset: Int = -1) : PositionProcessor {

  /**
   * The heightmap to use for determining the surface.
   */
  val effectiveHeightMap = when (heightMap) {
    HeightMap.WORLD_SURFACE_WG -> HeightMap.WORLD_SURFACE
    HeightMap.OCEAN_FLOOR_WG -> HeightMap.OCEAN_FLOOR
    else -> heightMap
  }

  /**
   * Processes the position by finding the highest solid block below it based on the specified heightmap.
   *
   * @param world The world to process the position in
   * @param pos The input position (will be modified in-place)
   * @return The modified position with adjusted Y coordinate
   */
  override fun process(world: WritableWorld, pos: Vector3Int.Mutable): Vector3Int {
    // The ground of the column, not the ground plus the height the structure already had.
    pos.y = world.getHeightAt(pos.x, pos.z, effectiveHeightMap) + offset

    return pos
  }
}
