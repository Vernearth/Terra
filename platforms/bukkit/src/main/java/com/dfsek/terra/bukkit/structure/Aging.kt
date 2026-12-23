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
 * Time on a structure: moss and cracks on stone, vines and webs where they would be, blocks that fell.
 *
 * ```yaml
 * age: 0.4
 * age: { amount: 0.5, moss: true, cracks: true, vines: true, webs: true, missing: 0.1 }
 * ```
 */
class Aging(private val amount: Double, private val moss: Boolean, private val cracks: Boolean, private val vines: Boolean, private val webs: Boolean, private val missing: Double) {
  /** The block as it is now, or null when it fell. */
  fun age(at: Placement, i: Int, state: BlockState): BlockState? {
    val model = at.model
    val x = at.worldX(i)
    val y = at.worldY(i)
    val z = at.worldZ(i)
    // In patches, not a block here and there.
    val patch = noise(at.seed, x shr 2, y shr 2, z shr 2, 91) * 0.65 + noise(at.seed, x, y, z, 92) * 0.35
    if (missing > 0 && model.y(i) > model.bottom + 1 && patch < missing * amount && !StructureModel.isLeaf(state)) return null
    if (patch > amount) return state
    val id = BuiltInRegistries.BLOCK.getKey(state.game().block).path
    val swap = (if (moss && patch < amount * 0.6) MOSSY[id] else null) ?: (if (cracks) CRACKED[id] else null) ?: return state
    return copy(state, swap)
  }

  fun grow(at: Placement) {
    if (!vines && !webs) return
    val model = at.model
    val step = max(1, model.size / 1500)
    for (i in 0 until model.size step step) {
      val state = at.get(at.worldX(i), at.worldY(i), at.worldZ(i))?.game() ?: continue
      if (!state.canOcclude()) continue
      val x = at.worldX(i)
      val y = at.worldY(i)
      val z = at.worldZ(i)
      val roll = noise(at.seed, x, y, z, 93)
      if (vines && roll < amount * 0.12) {
        // Down the side that faces out, a few blocks.
        for ((dx, dz, face) in faces) {
          if (!at.isSoft(x + dx, y, z + dz) || at.get(x + dx, y, z + dz)?.isLiquid == true) continue
          val hang = 1 + (noise(at.seed, x, y, z, 94) * 5 * amount).toInt()
          for (k in 0 until hang) {
            if (at.get(x + dx, y - k, z + dz)?.isAir != true) break
            at.set(x + dx, y - k, z + dz, Blocks.VINE.defaultBlockState().setValue(VineBlock.PROPERTY_BY_DIRECTION[face]!!, true).terra())
          }
          break
        }
      } else if (webs && roll > 1 - amount * 0.02 && at.get(x, y - 1, z)?.isAir == true && at.get(x, y - 2, z)?.isAir == true) {
        at.set(x, y - 1, z, Blocks.COBWEB.defaultBlockState().terra())
      }
    }
  }

  companion object {
    private val faces = listOf(Triple(0, -1, net.minecraft.core.Direction.SOUTH), Triple(0, 1, net.minecraft.core.Direction.NORTH), Triple(-1, 0, net.minecraft.core.Direction.EAST), Triple(1, 0, net.minecraft.core.Direction.WEST))
    private val MOSSY = mapOf("cobblestone" to "mossy_cobblestone", "stone_bricks" to "mossy_stone_bricks", "cobblestone_stairs" to "mossy_cobblestone_stairs",
      "cobblestone_slab" to "mossy_cobblestone_slab", "cobblestone_wall" to "mossy_cobblestone_wall", "stone_brick_stairs" to "mossy_stone_brick_stairs",
      "stone_brick_slab" to "mossy_stone_brick_slab", "stone_brick_wall" to "mossy_stone_brick_wall")
    private val CRACKED = mapOf("stone_bricks" to "cracked_stone_bricks", "deepslate_bricks" to "cracked_deepslate_bricks", "deepslate_tiles" to "cracked_deepslate_tiles",
      "polished_blackstone_bricks" to "cracked_polished_blackstone_bricks", "nether_bricks" to "cracked_nether_bricks", "infested_stone_bricks" to "infested_cracked_stone_bricks")

    @JvmField
    val LOADER = OptionsLoader("age", "amount") { o ->
      Aging(o.number("amount", 0.4, 0.0, 1.0), o.flag("moss", true), o.flag("cracks", true), o.flag("vines", true), o.flag("webs", false), o.number("missing", 0.0, 0.0, 1.0))
    }
  }
}
