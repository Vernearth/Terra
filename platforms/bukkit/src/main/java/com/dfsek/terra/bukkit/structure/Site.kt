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
 * Where a structure can go. Without it the feature alone decides.
 *
 * ```yaml
 * place: { slope: 3, space: 0.9, water: AVOID, on: [ minecraft:grass_block ], away: 8, search: 6 }
 * ```
 */
class Site(
  private val slope: Int, private val space: Double, private val water: Water, private val on: Set<String>, private val away: Int,
  private val search: Int, private val heights: IntRange, private val cave: Int = 0
) {
  enum class Water { ANY, AVOID, ONLY }

  /** The place to use, near the one given, or null when there is none. */
  fun find(structure: BetterStructure, world: com.dfsek.terra.api.world.WritableWorld, model: StructureModel, x: Int, y: Int, z: Int, seed: Long, chunkX: Int, chunkZ: Int): IntArray? {
    var tries = 0
    // The tries look at the same columns again and again: they share what they read of the ground.
    val grounds = java.util.concurrent.ConcurrentHashMap<Long, Int>()
    for (r in 0..search step 2) for (dx in -r..r step max(1, r)) for (dz in -r..r step max(1, r)) {
      if (r > 0 && abs(dx) != r && abs(dz) != r) continue
      if (++tries > 40) return null
      val at = Placement(structure, world, model, x + dx, y, z + dz, seed, null, 0, grounds)
      val ground = if (cave > 0) caveFloor(at, x + dx, z + dz, y, model) ?: continue
        else if (r == 0) y - 1 else at.ground(x + dx, z + dz, y, 6, 8) ?: continue
      val place = if (r == 0 && cave == 0) at else Placement(structure, world, model, x + dx, ground + 1, z + dz, seed, null, 0, grounds)
      if (fits(place)) return intArrayOf(x + dx, ground + 1, z + dz)
    }
    return null
  }

  /** The floor of a cave below a place: rock with room above it for most of the structure. */
  private fun caveFloor(at: Placement, x: Int, z: Int, from: Int, model: StructureModel): Int? {
    val room = maxOf(3, model.height * 2 / 3)
    var open = 0
    for (y in from - 4 downTo maxOf(from - cave, at.world.minHeight + 1)) {
      val state = at.get(x, y, z) ?: return null
      if (state.isAir) {
        open++
        continue
      }
      if (open >= room && !state.isLiquid && Placement.natural(state)) return y
      open = 0
    }
    return null
  }

  private fun fits(at: Placement): Boolean {
    if (at.y !in heights) return false
    val columns = at.base.keys.toLongArray()
    if (columns.isEmpty()) return true
    // Enough points to see the shape of the ground, not all of them.
    val step = max(1, columns.size / 48)
    var low = Int.MAX_VALUE
    var high = Int.MIN_VALUE
    var wet = 0
    var seen = 0
    for (k in columns.indices step step) {
      val x = columnX(columns[k])
      val z = columnZ(columns[k])
      val ground = at.ground(x, z, at.floor, 8, 16) ?: continue
      seen++
      low = min(low, ground)
      high = max(high, ground)
      val above = at.get(x, ground + 1, z)
      if (above?.isLiquid == true) wet++
      if (on.isNotEmpty() && at.get(x, ground, z)?.let { BuiltInRegistries.BLOCK.getKey(it.game().block).toString() in on } == false) return false
    }
    if (seen == 0) return false
    if (slope >= 0 && high - low > slope) return false
    if (water == Water.AVOID && wet > 0 || water == Water.ONLY && wet < seen / 2) return false
    if (space < 1.0 && !roomy(at)) return false
    if (away > 0 && crowded(at)) return false
    return true
  }

  /** Most of the blocks of the structure would be in air or plants. */
  private fun roomy(at: Placement): Boolean {
    val model = at.model
    val step = max(1, model.size / 96)
    var tried = 0
    var free = 0
    for (i in 0 until model.size step step) {
      if (model.y(i) < 2) continue
      val there = at.get(at.worldX(i), at.worldY(i), at.worldZ(i)) ?: continue
      tried++
      if (Placement.soft(there) || StructureModel.isLeaf(there)) free++
    }
    return tried == 0 || free >= tried * space
  }

  /** Something that people or other structures made is near: a block that is neither ground nor plant. */
  private fun crowded(at: Placement): Boolean {
    val reach = max(at.model.width, at.model.length) / 2 + away
    for (dx in -reach..reach step 3) for (dz in -reach..reach step 3) {
      val x = at.x + dx
      val z = at.z + dz
      val ground = at.ground(x, z, at.y, 6, 6) ?: continue
      for (y in ground..ground + 4) {
        val state = at.get(x, y, z) ?: continue
        if (!state.isAir && !Placement.soft(state) && !Placement.natural(state) && !StructureModel.isLeaf(state)) return true
      }
    }
    return false
  }

  companion object {
    @JvmField
    val LOADER = OptionsLoader("place", "slope") { o ->
      Site(o.int("slope", -1, -1, 64), o.number("space", 1.0, 0.0, 1.0), o.choice("water", Water.ANY), o.texts("on").map { if (':' in it) it else "minecraft:$it" }.toSet(),
        o.int("away", 0, 0, 64), o.int("search", 0, 0, 16), o.range("y", -2048..4096, -2048, 4096),
        // cave: 40 looks that far down for a cave to put it in, for structures of the underground.
        o.int("cave", 0, 0, 512))
    }
  }
}
