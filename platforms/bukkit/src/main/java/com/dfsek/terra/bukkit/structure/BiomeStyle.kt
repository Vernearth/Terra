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

/** What a biome is like, for the structures in it. */
class Traits(val snows: Boolean, val wood: String?) {
  companion object {
    private val known = ConcurrentHashMap<Biome, Traits>()

    fun of(biome: Biome): Traits = known.getOrPut(biome) {
      val vanilla = (biome.platformBiome as BukkitPlatformBiome).handle.key.toString()
      val game = MinecraftServer.getServer()?.registryAccess()?.lookup(Registries.BIOME)?.flatMap { it.get(ResourceKey.create(Registries.BIOME, Identifier.parse(vanilla))) }?.orElse(null)?.value()
      val properties = biome.context.get(VanillaBiomeProperties::class.java)
      val temperature = properties?.temperature ?: game?.baseTemperature ?: 0.8f
      val wet = properties?.precipitation ?: game?.hasPrecipitation() ?: true
      Traits(wet && temperature < 0.15f, WOODS.entries.firstOrNull { (key, _) -> key in vanilla }?.value)
    }

    private val WOODS = linkedMapOf("pale_garden" to "pale_oak", "dark_forest" to "dark_oak", "cherry" to "cherry", "mangrove" to "mangrove", "jungle" to "jungle",
      "bamboo" to "jungle", "savanna" to "acacia", "birch" to "birch", "taiga" to "spruce", "snowy" to "spruce", "grove" to "spruce", "windswept" to "spruce", "crimson" to "crimson", "warped" to "warped")
  }
}

/**
 * The structure takes something from the biome where it is.
 *
 * ```yaml
 * biome: { wood: true, snow: true }
 * biome:
 *   regions:                                     # the first one that has the biome
 *     - in: [ BANDED_WALLS, RED_COUNTRY ]        # ids or tags
 *       wood: acacia
 *       swap: { stone_bricks: mud_bricks, cobblestone: red_sandstone }     # also their stairs, slabs and walls
 * ```
 */
class Style(private val wood: Boolean, val snow: Boolean, private val from: String, private val regions: List<Region> = emptyList()) {
  /** Blocks that take the place of others in some biomes. */
  class Region(private val places: Set<String>, val wood: String?, swap: Map<String, String>) {
    val changed = ConcurrentHashMap<BlockState, BlockState>()
    // The longest name first: polished_andesite is not andesite
    private val swaps = swap.entries.sortedByDescending { it.key.length }.map { Triple(it.key, stem(it.key), it.value) }

    fun has(biome: Biome) = biome.id in places || biome.tags.any { it in places }

    fun other(id: String): String? {
      for ((name, stem, to) in swaps) {
        if (id == name) return to
        val shape = SHAPES.firstOrNull { id == stem + it } ?: continue
        val made = stem(to) + shape
        return made.takeIf(::exists)
      }
      return null
    }
  }

  private val changed = ConcurrentHashMap<String, ConcurrentHashMap<BlockState, BlockState>>()

  /** Turns the blocks of one wood into the wood of the biome, or null when nothing changes. */
  fun dresser(at: Placement): ((BlockState) -> BlockState)? {
    if (!wood && regions.isEmpty()) return null
    val biome = at.styled()
    val region = regions.firstOrNull { it.has(biome) }
    val target = region?.wood ?: if (wood) Traits.of(biome).wood else null
    if (region == null && (target == null || target == from)) return null
    val cache = region?.changed ?: changed.getOrPut(target!!) { ConcurrentHashMap() }
    return { state ->
      cache.getOrPut(state) {
        val id = BuiltInRegistries.BLOCK.getKey(state.game().block).path
        val swapped = region?.other(id) ?: if (target != null && target != from && (id.startsWith(from + "_") || id.startsWith("stripped_${from}_"))) id.replaceFirst(from, target).let { if (target in NETHER) it.replace("_log", "_stem").replace("_wood", "_hyphae").replace("_leaves", "_wart_block") else it } else null
        if (swapped == null) state else copy(state, swapped)
      }
    }
  }

  companion object {
    private val SHAPES = listOf("_stairs", "_slab", "_wall", "_fence", "_fence_gate", "_door", "_trapdoor", "_button", "_pressure_plate")

    /** What the stairs of a block are called after: stone_bricks has stone_brick_stairs. */
    private fun stem(name: String) = when {
      name.endsWith("bricks") || name.endsWith("tiles") -> name.dropLast(1)
      else -> name.removeSuffix("_planks").removeSuffix("_block")
    }

    private fun exists(id: String) = BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(id)).isPresent

    private val NETHER = setOf("crimson", "warped")

    @JvmField
    val NONE = Style(false, false, "oak")

    @JvmField
    val LOADER = OptionsLoader("biome", "wood") { o ->
      Style(o.flag("wood", false), o.flag("snow", false), o.text("from", "oak"), o.list("regions").map { r ->
        val swap = (r.raw("swap") ?: emptyMap<Any, Any>()) as? Map<*, *> ?: r.fail("\"swap\" is a list of blocks, each with the one that takes its place: { stone_bricks: mud_bricks }")
        val names = swap.entries.associate { it.key.toString().removePrefix("minecraft:") to it.value.toString().removePrefix("minecraft:") }
        (names.keys + names.values).firstOrNull { !exists(it) }?.let { r.fail("there is no block \"$it\" in the game") }
        val places = r.texts("in").toSet()
        if (places.isEmpty()) r.fail("a region needs \"in\": the biomes or tags where it counts")
        Region(places, r.raw("wood")?.toString(), names).also { r.done() }
      })
    }
  }
}
