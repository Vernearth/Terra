package com.dfsek.terra.bukkit.postgen

import com.dfsek.terra.api.postgen.*
import com.dfsek.terra.api.world.*
import com.dfsek.terra.api.world.chunk.*
import com.dfsek.terra.bukkit.util.NaturalSpawnUtils.registerNaturalSpawns
import com.dfsek.terra.bukkit.world.*
import net.minecraft.resources.*
import net.minecraft.server.level.*
import net.minecraft.world.level.levelgen.structure.*

/**
 * Adds a natural spawn to the world.
 */
class AddNaturalSpawnPostgenCallback(
  val key: ResourceKey<Structure>,
  val minX: Int,
  val minY: Int,
  val minZ: Int,
  val maxX: Int,
  val maxY: Int,
  val maxZ: Int
) : PostgenCallback {

  /**
   * Adds a natural spawn to the world.
   */
  override fun postgen(world: WritableWorld, chunk: Chunk) {
    val chunkAccess = ((world as BukkitServerWorld).handle as ServerLevel).getChunk(chunk.x, chunk.z)
    registerNaturalSpawns(chunkAccess, key, minX, minY, minZ, maxX, maxY, maxZ, chunkAccess.pos)
  }
}
