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

/** Not the same structure every time. */
class Variation(val mirror: Boolean, val grow: IntRange?, val growFrom: Int, val tilt: Double, val sizes: List<Double> = emptyList()) {
  companion object {
    @JvmField
    val NONE = Variation(false, null, Int.MAX_VALUE, 0.0)

    @JvmField
    val LOADER = OptionsLoader("vary", "mirror") { o ->
      val grow = o.raw("grow")?.let { o.range(it, "grow", 0, 64) }
      // sizes: [0.7, 1, 1.3]: the same tree at other ages. Neighbours tend to share one, as trees of a forest do.
      val sizes = (o.raw("sizes") as? Collection<*>)?.map { (it as? Number)?.toDouble()?.takeIf { s -> s in 0.25..4.0 } ?: o.fail("sizes are numbers from 0.25 to 4: [0.8, 1, 1.25]") } ?: emptyList()
      Variation(o.flag("mirror", false), grow, o.int("from", 2, 0, 2047), tan(Math.toRadians(o.number("tilt", 0.0, 0.0, 30.0))), sizes)
    }
  }
}
