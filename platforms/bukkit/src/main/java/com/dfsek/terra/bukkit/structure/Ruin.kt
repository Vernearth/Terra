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
 * Some of these structures come as ruins: the top goes first, walls stay in pieces, moss, webs and rubble.
 *
 * ```yaml
 * ruin: 0.25                       # one in four
 * ruin: { chance: 0.25, amount: 0.6 }
 * ```
 */
class Ruin(val chance: Double, private val amount: Double) {
  val aging = Aging(0.4 + amount * 0.5, moss = true, cracks = true, vines = true, webs = true, missing = 0.0)

  /** Whether a block of the structure is gone. */
  fun drops(at: Placement, i: Int): Boolean {
    val model = at.model
    val y = model.y(i) - model.bottom
    if (y <= 1) return false
    val x = model.x(i)
    val z = model.z(i)
    // How high the walls still stand changes slowly along them.
    val stand = model.height * (1 - amount * 0.85) + (noise(at.seed, x shr 2, 0, z shr 2, 131) - 0.5) * model.height * 0.6
    return y > stand || noise(at.seed, x, y, z, 132) < amount * 0.1
  }

  companion object {
    @JvmField
    val LOADER = OptionsLoader("ruin", "chance") { o -> Ruin(o.number("chance", 0.25, 0.0, 1.0), o.number("amount", 0.55, 0.0, 1.0)) }
  }
}

enum class Season { SPRING, SUMMER, AUTUMN, WINTER;

  /** What the season leaves around the structure: flowers in spring, fallen leaves in autumn. */
  fun decorate(at: Placement) {
    val block = when (this) {
      SPRING -> listOf("pink_petals", "wildflowers", "dandelion", "poppy", "cornflower")
      AUTUMN -> listOf("leaf_litter", "leaf_litter", "leaf_litter", "brown_mushroom")
      WINTER -> listOf("snow")  // roofs of stairs hold no snow in the game: the ground around shows the season
      else -> return
    }.mapNotNull { net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.Identifier.withDefaultNamespace(it)).orElse(null)?.defaultBlockState()?.terra() }
    if (block.isEmpty()) return
    val reach = maxOf(at.model.width, at.model.length) / 2 + 3
    for (dx in -reach..reach) for (dz in -reach..reach) {
      val x = at.x + dx
      val z = at.z + dz
      val far = kotlin.math.hypot(dx.toDouble(), dz.toDouble()) / reach
      if (noise(at.seed, x, 3, z, 141) > (when (this) { AUTUMN -> 0.45; WINTER -> 0.9; else -> 0.3 }) * (1.1 - far)) continue
      val ground = at.ground(x, z, at.floor, 4, 6) ?: continue
      val there = at.get(x, ground, z) ?: continue
      if (!Placement.natural(there) || at.get(x, ground + 1, z)?.isAir != true) continue
      at.set(x, ground + 1, z, block.at(noise(at.seed, x, 4, z, 142)))
    }
  }
}
