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
 * The structure follows the time of the year on the server: snow in winter, fallen leaves in autumn (fewer leaves on
 * the trees), flowers in spring.
 *
 * ```yaml
 * season: true
 * season: { south: true }          # the seasons of the southern half of the world
 * season: { always: AUTUMN }       # one season always
 * ```
 */
class Seasons(private val on: Boolean, private val south: Boolean, private val always: Season?) {
  fun now(): Season? {
    if (!on) return null
    always?.let { return it }
    val month = java.time.LocalDate.now().monthValue
    val north = when (month) {
      12, 1, 2 -> Season.WINTER
      3, 4, 5 -> Season.SPRING
      6, 7, 8 -> Season.SUMMER
      else -> Season.AUTUMN
    }
    return if (!south) north else Season.entries[(north.ordinal + 2) % 4]
  }

  companion object {
    @JvmField
    val LOADER = TypeLoader { _: java.lang.reflect.AnnotatedType, value: Any, loader: com.dfsek.tectonic.api.loader.ConfigLoader, depth: com.dfsek.tectonic.api.depth.DepthTracker ->
      when (value) {
        true, "true" -> Seasons(true, false, null)
        false, "false" -> Seasons(false, false, null)
        else -> {
          val o = Options(value as? Map<*, *> ?: throw com.dfsek.tectonic.api.exception.LoadException("season is true, or { south: true }, or { always: WINTER }", depth), loader, depth, "season")
          Seasons(true, o.flag("south", false), o.raw("always")?.let { o.choice("always", Season.SUMMER) }).also { o.done() }
        }
      }
    }
  }
}
