package com.dfsek.terra.bukkit.structure

import com.dfsek.terra.api.config.ConfigPack
import com.dfsek.terra.api.util.cache.Once
import com.dfsek.terra.api.world.WritableWorld
import com.dfsek.terra.api.world.landscape.Landscape
import java.util.concurrent.ConcurrentHashMap

/** The land around a place as the pack makes it, before anything stood on it: the same whatever part of the world is there already. */
object NearLand {
  private data class Part(val pack: ConfigPack, val seed: Long, val chunk: Long)

  /** The trees of a wood ask for the same chunks again and again. */
  private val known = ConcurrentHashMap<Part, Once<IntArray>>()

  /** Flat when the pack has no world file: then nothing knows the land before it is there. */
  fun around(world: WritableWorld, x: Int, z: Int): Slope {
    val relief = world.pack.context.let { if (it.has(Landscape::class.java)) it.get(Landscape::class.java).relief() else null } ?: return Slope { _, _ -> 0 }
    fun height(px: Int, pz: Int): Int {
      if (known.size > 2048) known.clear()
      return known.computeIfAbsent(Part(world.pack, world.seed, Placement.column(px shr 4, pz shr 4))) { Once() }.get { relief.surfaces(world.seed, px shr 4, pz shr 4) }[(px and 15) shl 4 or (pz and 15)]
    }
    val here = height(x, z)
    return Slope { dx, dz -> height(x + dx, z + dz) - here }
  }
}
