package com.dfsek.terra.bukkit.structure

import com.dfsek.terra.api.block.state.BlockState
import com.dfsek.terra.api.world.biome.Biome
import com.dfsek.terra.bukkit.nms.config.VanillaBiomeProperties
import com.dfsek.terra.bukkit.world.BukkitPlatformBiome
import com.dfsek.terra.bukkit.structure.Placement.Companion.column
import com.dfsek.terra.bukkit.structure.Placement.Companion.columnX
import com.dfsek.terra.bukkit.structure.Placement.Companion.columnZ
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.server.MinecraftServer
import net.minecraft.tags.BlockTags
import net.minecraft.world.level.block.*
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import java.util.concurrent.ConcurrentHashMap
import com.dfsek.tectonic.api.loader.type.TypeLoader
import kotlin.math.*

/**
 * The ground around the structure, worn by whoever lives there.
 *
 * ```yaml
 * ground: { radius: 5, blocks: [ minecraft:coarse_dirt, minecraft:dirt_path ], density: 0.6, litter: [ minecraft:leaf_litter ] }
 * ```
 */
class Ground(private val radius: Int, private val blocks: List<BlockState>, private val density: Double, private val litter: List<BlockState>) {
  fun lay(at: Placement) {
    val reach = max(at.model.width, at.model.length) / 2 + radius
    // Distance to the base is distance to its edge: far fewer columns to compare.
    val edge = at.base.keys.filter { c -> sides.any { (dx, dz) -> !at.base.containsKey(column(columnX(c) + dx, columnZ(c) + dz)) } }
    for (dx in -reach..reach) for (dz in -reach..reach) {
      val x = at.x + dx
      val z = at.z + dz
      if (at.base.containsKey(column(x, z))) continue
      val far = edgeDistance(edge, x, z)
      if (far > radius) continue
      val chance = density * (1 - far / (radius + 1.0)).pow(1.3)
      val roll = noise(at.seed, x shr 1, 0, z shr 1, 101) * 0.5 + noise(at.seed, x, 0, z, 102) * 0.5
      if (roll > chance) continue
      val ground = at.ground(x, z, at.floor, 4, 6) ?: continue
      val there = at.get(x, ground, z) ?: continue
      if (!Placement.natural(there) || !at.isSoft(x, ground + 1, z) || at.get(x, ground + 1, z)?.isLiquid == true) continue
      if (blocks.isNotEmpty()) at.set(x, ground, z, blocks.at(noise(at.seed, x, 1, z, 103)))
      if (litter.isNotEmpty() && noise(at.seed, x, 2, z, 104) < 0.35) at.set(x, ground + 1, z, litter.at(noise(at.seed, x, 3, z, 105)))
    }
  }

  private fun edgeDistance(edge: List<Long>, x: Int, z: Int): Double {
    var best = Double.MAX_VALUE
    for (c in edge) {
      val dx = (columnX(c) - x).toDouble()
      val dz = (columnZ(c) - z).toDouble()
      best = min(best, dx * dx + dz * dz)
    }
    return sqrt(best)
  }

  private val sides = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

  companion object {
    @JvmField
    val LOADER = OptionsLoader("ground", "radius") { o -> Ground(o.int("radius", 4, 1, 24), o.blocks("blocks"), o.number("density", 0.6, 0.0, 1.0), o.blocks("litter")) }
  }
}
