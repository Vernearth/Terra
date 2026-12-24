package com.dfsek.terra.bukkit.structure

import com.dfsek.terra.api.block.state.BlockState
import com.dfsek.terra.bukkit.structure.Placement.Companion.column
import com.dfsek.terra.bukkit.structure.Placement.Companion.columnX
import com.dfsek.terra.bukkit.structure.Placement.Companion.columnZ
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap
import it.unimi.dsi.fastutil.longs.*
import net.minecraft.core.Direction
import net.minecraft.world.level.block.*
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import kotlin.math.*

/**
 * What joins a structure to the ground.
 *
 * ```yaml
 * foundation: TREE
 * foundation: { type: HOUSE, block: minecraft:cobblestone, depth: 12, width: 4 }
 * ```
 *
 * @property digs the structure takes the place of the ground that is in its way
 */
class StructureFoundation(
  val type: Type, private val blocks: List<BlockState>, private val depth: Int, private val width: Int,
  private val rough: Double, private val every: Int, private val count: IntRange, private val length: IntRange, private val water: Boolean
) {
  val digs get() = type in setOf(Type.HOUSE, Type.PLATFORM, Type.BLEND, Type.BURIED, Type.UNDERGROUND, Type.SUNKEN)

  /** The rooms of the structure fill with water instead of air. */
  val wet get() = type == Type.SUNKEN

  enum class Type(val depth: Int = 24, val width: Int = 3, val rough: Double = 0.3) {
    NONE,

    /** The lowest blocks go on down to the ground, when they are blocks that can hold something. */
    PILLAR(32),

    /** As PILLAR was before 26.3: any block, down to the bottom of the world. */
    PILLAR_OLD(4096),

    /** For trees: the trunk goes down, and roots open from it and follow the ground. */
    TREE(12),

    /** For trees in swamps and water: roots in arcs that the trunk stands on. */
    MANGROVE(16),

    /** For houses: a whole base, with the soil of the biome against it in steps. Digs the hill that is in the way. */
    HOUSE(20, 3),

    /** For houses over water or on a steep hill: posts on the corners and along the sides. */
    STILTS(40),

    /** For large ones: the land around goes up or down to it in a long slope, as if it had always been there. */
    BLEND(20, 9),

    /** A level piece of land, cut and filled, with an edge. */
    PLATFORM(24, 2),

    /** For ruins: a broken base, and what fell from it around. */
    RUINS(8, 4, 0.5),

    /** For rocks and wrecks: part of it is in the ground. [width] is how many blocks. */
    BURIED(8, 2),

    /** For bridges and towers: pillars with arches between them. */
    ARCHES(48),

    /** For bridges over rivers and valleys: pillars into the water, and the deck goes on until it meets land. */
    BRIDGE(48),

    /** For rooms in caves (use place: { cave: 40 }): rock below and around, so it looks carved into the cave. */
    UNDERGROUND(16, 2),

    /** For wrecks on the sea floor: in the sand, sand and gravel on top, seagrass and kelp around. Rooms fill with water. */
    SUNKEN(4, 2),

    /** For islands in the air: rock below that ends in a point. */
    FLOATING(14),

    // The ones from before, now the same for the same seed.
    SHAPE_CONTOUR(6, 1), RANDOMIZED_RUINS(5, 0, 0.5), MESH(24), TERRACE(12, 4), ROOTS(10), WEBBED(12), ARMS(6), FLOAT_CRYSTAL(8, 2), FAN_SPREAD(8), BEARD(20, 6)
  }

  /** How much of the structure the foundation puts below the ground. */
  fun buried(model: StructureModel): Int = if (type == Type.BURIED) min(width, model.height - 1) else 0

  /** Before the structure: the hill that is in the way. */
  fun clear(at: Placement) {
    val margin = when (type) {
      Type.HOUSE, Type.PLATFORM, Type.BLEND -> width
      else -> return
    }
    val around = around(at, margin)
    for (entry in around.long2DoubleEntrySet()) {
      val x = columnX(entry.longKey)
      val z = columnZ(entry.longKey)
      val far = entry.doubleValue
      val ground = at.ground(x, z, at.floor, up = at.model.height + 24) ?: continue
      // How high the land may be here: level below the structure, then a slope.
      val top = at.level + when {
        far == 0.0 -> 0
        type == Type.PLATFORM -> 0
        else -> slope(at, x, z, far)
      }
      if (ground <= top) continue
      for (y in ground + 2 downTo top + 1) {
        val state = at.get(x, y, z) ?: continue
        if (!state.isAir && !StructureModel.isWood(state) && !StructureModel.isLeaf(state)) at.set(x, y, z, Placement.air(at.world))
      }
      at.set(x, top, z, at.soil(x, top, z, 0))
    }
  }

  /** Up or down from the level of the structure, at a distance from it. */
  private fun slope(at: Placement, x: Int, z: Int, far: Double): Int {
    val uneven = (noise(at.seed, x shr 1, 0, z shr 1, 31) - 0.5) * rough * 2
    return if (type == Type.BLEND) (far * far / width * 0.9 + uneven).roundToInt() else (far * 1.0 + uneven).roundToInt()
  }

  /** The columns of the base (0) and the ones around it, with their distance. */
  private fun around(at: Placement, margin: Int): Long2DoubleLinkedOpenHashMap {
    val result = Long2DoubleLinkedOpenHashMap()
    result.defaultReturnValue(Double.MAX_VALUE)
    // The holes of the base (a yard, the space between walls) are part of it.
    for (column in filled(at).toLongArray()) result.put(column, 0.0)
    if (margin == 0) return result
    val edge = result.keys.toLongArray().filter { c -> sides.any { (dx, dz) -> !result.containsKey(column(columnX(c) + dx, columnZ(c) + dz)) } }
    for (c in edge) for (dx in -margin..margin) for (dz in -margin..margin) {
      val far = sqrt((dx * dx + dz * dz).toDouble())
      if (far > margin + 0.3) continue
      val column = column(columnX(c) + dx, columnZ(c) + dz)
      if (far < result.get(column)) result.put(column, far)
    }
    return result
  }

  /** The base with what it surrounds. */
  private fun filled(at: Placement): LongLinkedOpenHashSet {
    val result = LongLinkedOpenHashSet(at.base.keys)
    val xs = Int2ObjectOpenHashMap<IntArray>()
    val zs = Int2ObjectOpenHashMap<IntArray>()
    for (c in at.base.keys.toLongArray()) {
      val x = columnX(c)
      val z = columnZ(c)
      xs.getOrPut(z) { intArrayOf(x, x) }.let { it[0] = min(it[0], x); it[1] = max(it[1], x) }
      zs.getOrPut(x) { intArrayOf(z, z) }.let { it[0] = min(it[0], z); it[1] = max(it[1], z) }
    }
    for ((z, row) in xs) for (x in row[0]..row[1]) zs[x]?.let { if (z in it[0]..it[1]) result.add(column(x, z)) }
    return result
  }

  /** After the structure. */
  fun build(at: Placement) {
    when (type) {
      Type.NONE -> Unit
      Type.PILLAR -> {
        for ((c, state) in at.base) if (StructureModel.holds(state) || StructureModel.isWood(state)) down(at, c, at.floor - 1, depth) { block(at, it, c) ?: state }
        for (i in at.model.feet) {
          val c = column(at.worldX(i), at.worldZ(i))
          // Over a hole it stays as it is: only the ground under the trunk is looked for
          if (!at.base.containsKey(c)) down(at, c, at.worldY(i) - 1, depth, true) { block(at, it, c) ?: at.model.state(i) }
        }
      }
      Type.PILLAR_OLD -> for ((c, state) in at.base) for (y in at.floor - 1 downTo at.world.minHeight + 1) {
        if (at.get(columnX(c), y, columnZ(c))?.isSolid != false) break
        at.set(columnX(c), y, columnZ(c), state)
      }
      Type.TREE -> tree(at)
      Type.MANGROVE -> mangrove(at)
      Type.HOUSE, Type.PLATFORM, Type.BLEND -> land(at)
      Type.STILTS -> stilts(at)
      Type.RUINS, Type.RANDOMIZED_RUINS -> ruins(at)
      Type.BURIED -> for (c in at.base.keys.toLongArray()) down(at, c, at.floor - 1, depth) { at.soil(columnX(c), it, columnZ(c), at.y - 1 - it) }
      Type.ARCHES -> arches(at)
      Type.BRIDGE -> bridge(at)
      Type.UNDERGROUND -> underground(at)
      Type.SUNKEN -> sunken(at)
      Type.FLOATING -> floating(at)
      Type.SHAPE_CONTOUR -> for (entry in around(at, 1).long2DoubleEntrySet()) if (entry.doubleValue <= 1.0) down(at, entry.longKey, at.floor - 1, depth) { block(at, it, entry.longKey) ?: material(at) }
      Type.MESH -> for (c in at.base.keys.toLongArray()) if ((columnX(c) + columnZ(c)) and 1 == 0) down(at, c, at.floor - 1, depth) { block(at, it, c) ?: material(at) }
      Type.TERRACE -> for (entry in around(at, width).long2DoubleEntrySet()) down(at, entry.longKey, at.floor - 1 - (entry.doubleValue / 2).roundToInt() * 2, depth) { block(at, it, entry.longKey) ?: material(at) }
      Type.BEARD -> for (entry in around(at, width).long2DoubleEntrySet()) {
        val top = at.floor - 1 - (entry.doubleValue * 0.8 + noise(at.seed, columnX(entry.longKey), 0, columnZ(entry.longKey), 33) * rough * 2).roundToInt()
        down(at, entry.longKey, top, depth) { at.soil(columnX(entry.longKey), it, columnZ(entry.longKey), top - it) }
      }
      Type.ROOTS, Type.WEBBED, Type.ARMS, Type.FAN_SPREAD -> legs(at)
      Type.FLOAT_CRYSTAL -> for (c in at.base.keys.toLongArray()) if (noise(at.seed, columnX(c), 0, columnZ(c), 35) < 0.7) {
        for (k in 1..3) {
          val x = columnX(c) + ((noise(at.seed, columnX(c), k, columnZ(c), 36) - 0.5) * 2 * (width + 1)).toInt()
          val z = columnZ(c) + ((noise(at.seed, columnX(c), k, columnZ(c), 37) - 0.5) * 2 * (width + 1)).toInt()
          at.set(x, at.floor - 1 - (noise(at.seed, columnX(c), k, columnZ(c), 38) * depth).toInt(), z, block(at, k, c) ?: material(at))
        }
      }
    }
  }

  // ------------------------------------------------------------------ pieces of them

  private fun block(at: Placement, y: Int, column: Long): BlockState? = if (blocks.isEmpty()) null else blocks.at(noise(at.seed, columnX(column), y, columnZ(column), 41))

  private fun material(at: Placement): BlockState = at.model.material ?: at.model.trunk?.state ?: Blocks.COBBLESTONE.defaultBlockState().terra()

  /**
   * Fills a column down to the ground. Over a hole deeper than [depth] it only goes a few blocks, in a point, instead of
   * leaving a pole in the middle of a cave.
   */
  private inline fun down(at: Placement, column: Long, from: Int, depth: Int, whole: Boolean = false, block: (Int) -> BlockState) {
    val x = columnX(column)
    val z = columnZ(column)
    if (!at.reaches(x, z)) return
    var end = from
    while (end > from - depth && end > at.world.minHeight && open(at, x, end, z)) end--
    if (end == from - depth && whole) return
    if (end == from - depth) end = from - 2 - (noise(at.seed, x, 0, z, 42) * 3).toInt()
    for (y in from downTo end + 1) at.set(x, y, z, block(y))
  }

  private fun bridge(at: Placement) {
    arches(at)
    // The deck is the lowest layer; along the long side it goes on until there is land under it.
    val xs = at.base.keys.map { columnX(it) }
    val zs = at.base.keys.map { columnZ(it) }
    val alongX = xs.max() - xs.min() >= zs.max() - zs.min()
    for ((c, state) in at.base) {
      val x = columnX(c)
      val z = columnZ(c)
      val ends = if (alongX) listOf((x == xs.min()) to -1, (x == xs.max()) to 1) else listOf((z == zs.min()) to -1, (z == zs.max()) to 1)
      for ((end, way) in ends) {
        if (!end) continue
        for (k in 1..24) {
          val px = if (alongX) x + way * k else x
          val pz = if (alongX) z else z + way * k
          val ground = at.ground(px, pz, at.floor, 3, 24) ?: break
          if (ground >= at.floor - 1) break // it reached the bank
          if (!open(at, px, at.floor, pz)) break
          at.set(px, at.floor, pz, block(at, 0, c) ?: state)
          if (k % every == 0) down(at, column(px, pz), at.floor - 1, depth) { block(at, it, c) ?: material(at) }
        }
      }
    }
  }

  private fun underground(at: Placement) {
    // Rock under it, and a skin of rock on the outside of its walls where the cave is open: carved, not set down.
    for (c in at.base.keys.toLongArray()) down(at, c, at.floor - 1, depth) { at.soil(columnX(c), it, columnZ(c), 8) }
    for (entry in around(at, width).long2DoubleEntrySet()) {
      if (entry.doubleValue == 0.0) continue
      val x = columnX(entry.longKey)
      val z = columnZ(entry.longKey)
      // Up to half its height, in patches: enough to tie it to the cave, not to bury it.
      for (y in at.floor..at.floor + at.model.height / 2) {
        if (noise(at.seed, x shr 1, y shr 1, z shr 1, 151) > 0.4 - entry.doubleValue * 0.12) continue
        if (open(at, x, y, z)) at.set(x, y, z, block(at, y, entry.longKey) ?: at.soil(x, y, z, 8))
      }
    }
  }

  private fun sunken(at: Placement) {
    val sand = Blocks.SAND.defaultBlockState().terra()
    val gravel = Blocks.GRAVEL.defaultBlockState().terra()
    // Sand around and under, as if the sea floor came up over it.
    for (entry in around(at, width + 1).long2DoubleEntrySet()) {
      val x = columnX(entry.longKey)
      val z = columnZ(entry.longKey)
      if (entry.doubleValue == 0.0) {
        down(at, entry.longKey, at.floor - 1, depth) { sand }
        continue
      }
      val ground = at.ground(x, z, at.floor, 6, 8) ?: continue
      val pile = ((1 - entry.doubleValue / (width + 2)) * 3 * noise(at.seed, x shr 1, 0, z shr 1, 152)).toInt()
      for (k in 1..pile) if (at.get(x, ground + k, z)?.isLiquid == true) at.set(x, ground + k, z, if (k == pile && noise(at.seed, x, k, z, 153) < 0.3) gravel else sand)
      val top = ground + pile + 1
      if (at.get(x, top, z)?.isLiquid != true) continue
      val roll = noise(at.seed, x, 0, z, 154)
      if (roll < 0.12) at.set(x, top, z, Blocks.SEAGRASS.defaultBlockState().terra())
      else if (roll < 0.17) for (k in 0 until 2 + (roll * 40).toInt() % 5) {
        if (at.get(x, top + k, z)?.isLiquid != true) break
        at.set(x, top + k, z, Blocks.KELP_PLANT.defaultBlockState().terra())
      }
    }
    // Sand settled on what faces up.
    for (i in 0 until at.model.size) {
      val x = at.worldX(i)
      val y = at.worldY(i)
      val z = at.worldZ(i)
      if (noise(at.seed, x, y, z, 155) > 0.25) continue
      if (at.get(x, y + 1, z)?.isLiquid == true && at.get(x, y, z)?.let { StructureModel.holds(it) } == true) at.set(x, y + 1, z, sand)
    }
  }

  private fun open(at: Placement, x: Int, y: Int, z: Int): Boolean {
    val state = at.get(x, y, z) ?: return false
    return if (!water && state.isLiquid) false else Placement.soft(state) || StructureModel.isLeaf(state)
  }

  /** The base and, around it, the land in steps or in a slope down to what is there. */
  private fun land(at: Placement) {
    for (entry in around(at, width).long2DoubleEntrySet()) {
      val column = entry.longKey
      val x = columnX(column)
      val z = columnZ(column)
      val far = entry.doubleValue
      if (far == 0.0) {
        val state = at.base.get(column)
        val own = block(at, 0, column) ?: state?.takeIf { StructureModel.holds(it) } ?: material(at)
        // What nobody sees is soil: the wall of the base is only as thick as its edge.
        val edge = type == Type.HOUSE && sides.any { (dx, dz) -> !at.base.containsKey(column(x + dx, z + dz)) }
        // Where the file has something of its own below the floor, it goes on under that
        val from = at.deep[column] ?: at.floor
        down(at, column, from - 1, depth) { if (edge || type == Type.PLATFORM && it > at.floor - 3) own else at.soil(x, it, z, at.floor - 1 - it) }
        continue
      }
      val top = at.level - if (type == Type.PLATFORM) 0 else slope(at, x, z, far)
      if (type == Type.PLATFORM) {
        val rim = far > width - 0.8
        down(at, column, top, depth) { if (rim) block(at, it, column) ?: material(at) else at.soil(x, it, z, top - it) }
      } else if (at.ground(x, z, at.floor)?.let { it < top } == true) {
        down(at, column, top, depth) { at.soil(x, it, z, top - it) }
      }
    }
  }

  private fun stilts(at: Placement) {
    val post = blocks.firstOrNull() ?: at.model.trunk?.state ?: Blocks.SPRUCE_LOG.defaultBlockState().terra()
    val base = filled(at)
    val edge = base.filter { c -> sides.any { (dx, dz) -> !base.contains(column(columnX(c) + dx, columnZ(c) + dz)) } }
    val corners = edge.filter { c -> sides.count { (dx, dz) -> !base.contains(column(columnX(c) + dx, columnZ(c) + dz)) } >= 2 }.toMutableList()
    for (c in edge) if (corners.none { hypot((columnX(it) - columnX(c)).toDouble(), (columnZ(it) - columnZ(c)).toDouble()) < every }) corners += c
    for (c in corners) {
      down(at, c, at.floor - 1, depth) { post }
      // A short brace on the inside, below the floor.
      val dx = (at.middleX - columnX(c)).sign.toInt()
      val dz = (at.middleZ - columnZ(c)).sign.toInt()
      if (open(at, columnX(c) + dx, at.floor - 1, columnZ(c) + dz) && open(at, columnX(c), at.floor - 4, columnZ(c))) at.set(columnX(c) + dx, at.floor - 1, columnZ(c) + dz, post)
    }
  }

  private fun ruins(at: Placement) {
    for (c in at.base.keys.toLongArray()) {
      val x = columnX(c)
      val z = columnZ(c)
      // Holes in groups, and fewer of them the closer to the structure.
      down(at, c, at.floor - 1, depth) { y ->
        val broken = noise(at.seed, x shr 1, y shr 1, z shr 1, 51) * 0.7 + noise(at.seed, x, y, z, 52) * 0.3
        if (broken < rough * 0.8 && y < at.floor - 1) at.soil(x, y, z, 2) else block(at, y, c) ?: at.base.get(c).takeIf { StructureModel.holds(it) } ?: material(at)
      }
    }
    if (width == 0) return
    for (entry in around(at, width).long2DoubleEntrySet()) {
      val x = columnX(entry.longKey)
      val z = columnZ(entry.longKey)
      if (entry.doubleValue == 0.0 || noise(at.seed, x, 0, z, 53) > rough * 0.5 * (1 - entry.doubleValue / (width + 1))) continue
      val ground = at.ground(x, z, at.floor, 4, 12) ?: continue
      if (!Placement.natural(at.get(x, ground, z) ?: continue)) continue
      val rubble = block(at, 1, entry.longKey) ?: material(at)
      at.set(x, if (noise(at.seed, x, 1, z, 54) < 0.5) ground else ground + 1, z, rubble)
    }
  }

  /** Pillars at a distance from each other, and half a circle from one to the next. */
  private fun arches(at: Placement) {
    val base = filled(at)
    val minX = base.minOf { columnX(it) }
    val minZ = base.minOf { columnZ(it) }
    val maxX = base.maxOf { columnX(it) }
    val maxZ = base.maxOf { columnZ(it) }
    fun near(value: Int, min: Int, max: Int): Double {
      val spans = max(1, ((max - min) / every.toDouble()).roundToInt())
      val span = (max - min).toDouble() / spans
      if (span <= 2) return 0.0
      val rest = (value - min) % span
      return min(rest, span - rest)
    }
    for (c in base.toLongArray()) {
      val x = columnX(c)
      val z = columnZ(c)
      val dx = near(x, minX, maxX)
      val dz = near(z, minZ, maxZ)
      val own = { y: Int -> block(at, y, c) ?: at.base.get(c)?.takeIf { StructureModel.holds(it) } ?: material(at) }
      if (dx < 1.0 && dz < 1.0) {
        down(at, c, at.floor - 1, depth, block = own)
        continue
      }
      // Along the sides there is a wall that opens in an arch; in the middle, a vault.
      val radius = every / 2.0
      val d = if (dx < 1.0) dz else if (dz < 1.0) dx else min(dx, dz)
      val thick = 1 + (radius - sqrt(max(0.0, radius * radius - (radius - d).pow(2)))).roundToInt()
      for (y in at.floor - 1 downTo at.floor - thick) if (open(at, x, y, z)) at.set(x, y, z, own(y))
    }
  }

  private fun floating(at: Placement) {
    val around = around(at, 1)
    val radius = around.keys.maxOf { hypot(columnX(it) - at.middleX, columnZ(it) - at.middleZ) } + 0.5
    for (c in around.keys.toLongArray()) {
      val x = columnX(c)
      val z = columnZ(c)
      val far = hypot(x - at.middleX, z - at.middleZ) / radius
      val lumps = noise(at.seed, x shr 1, 0, z shr 1, 61) * 0.6 + noise(at.seed, x, 0, z, 62) * 0.4
      val thick = ((1 - far * far).coerceAtLeast(0.0).pow(0.8) * depth * (1 - rough + lumps * rough * 2)).roundToInt()
      for (k in 0 until thick) if (open(at, x, at.floor - 1 - k, z)) at.set(x, at.floor - 1 - k, z, block(at, k, c) ?: at.soil(x, at.floor - 1 - k, z, k))
      if (thick in 1..3 && noise(at.seed, x, 0, z, 63) < 0.16) at.set(x, at.floor - 1 - thick, z, Blocks.HANGING_ROOTS.defaultBlockState().terra())
    }
  }

  // ------------------------------------------------------------------ roots

  /** Wood with bark on every side looks right in any direction. */
  private fun bark(state: BlockState): BlockState {
    val id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.game().block)
    if (!id.path.endsWith("_log")) return state
    return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(id.withPath(id.path.removeSuffix("_log") + "_wood")).map { it.defaultBlockState().terra() }.orElse(state)
  }

  private fun along(state: BlockState, dx: Double, dz: Double): BlockState {
    val game = state.game()
    if (!game.hasProperty(BlockStateProperties.AXIS)) return state
    return game.setValue(BlockStateProperties.AXIS, if (abs(dx) > abs(dz)) Direction.Axis.X else Direction.Axis.Z).terra()
  }

  private fun tree(at: Placement) {
    val trunk = at.model.trunk
    for ((c, state) in at.base) if (StructureModel.isWood(state) || trunk == null && StructureModel.holds(state)) down(at, c, at.floor - 1, depth) { state }
    val wood = blocks.firstOrNull() ?: bark(trunk?.state ?: at.model.material ?: return)
    val middle = trunkMiddle(at)
    val radius = trunk?.radius ?: 1.0
    val roots = if (count.first > 0) count.at(noise(at.seed, 0, 0, 0, 71)) else (2.5 + radius * 1.6).roundToInt().coerceIn(3, 9)
    val turn = noise(at.seed, 0, 0, 0, 72) * PI * 2
    for (n in 0 until roots) {
      var angle = turn + n * PI * 2 / roots + (noise(at.seed, n, 0, 0, 73) - 0.5) * 0.7
      val long = if (length.first > 0) length.at(noise(at.seed, n, 0, 0, 74)) else (radius * 1.5 + 2 + noise(at.seed, n, 0, 0, 74) * (radius + 2)).roundToInt()
      var px = middle.first + cos(angle) * radius
      var pz = middle.second + sin(angle) * radius
      var last = at.floor
      for (step in 1..long) {
        px += cos(angle)
        pz += sin(angle)
        angle += (noise(at.seed, n, step, 0, 75) - 0.5) * 0.8
        val x = px.roundToInt()
        val z = pz.roundToInt()
        if (at.base.containsKey(column(x, z))) continue
        // A root that crosses into a chunk that is not there yet goes on: that chunk places its part later.
        val ground = at.ground(x, z, last, 2, 6) ?: break
        if (abs(ground - last) > 3 || !Placement.natural(at.get(x, ground, z) ?: break)) break
        // Over the ground by the trunk, then half in it, and gone.
        val part = step / long.toDouble()
        val state = if (blocks.isEmpty()) along(wood, cos(angle), sin(angle)) else wood
        if (part < 0.5) for (y in max(ground + 1, last - 1) downTo ground + 1) at.set(x, y, z, state)
        if (part < 0.85) at.set(x, ground, z, state) else at.set(x, ground, z, Blocks.ROOTED_DIRT.defaultBlockState().terra())
        last = ground + if (part < 0.5) 1 else 0
      }
    }
  }

  private fun trunkMiddle(at: Placement): Pair<Double, Double> {
    val wood = at.base.filter { StructureModel.isWood(it.value) }.keys.ifEmpty { at.base.keys }
    return wood.map { columnX(it) }.average() to wood.map { columnZ(it) }.average()
  }

  private fun mangrove(at: Placement) {
    val wood = blocks.firstOrNull() ?: Blocks.MANGROVE_ROOTS.defaultBlockState().terra()
    val core = bark(at.model.trunk?.state ?: at.model.material ?: wood)
    val middle = trunkMiddle(at)
    val radius = at.model.trunk?.radius ?: 1.0
    for ((c, state) in at.base) if (StructureModel.isWood(state)) down(at, c, at.floor - 1, depth) { core }
    val roots = if (count.first > 0) count.at(noise(at.seed, 0, 0, 0, 71)) else (4 + radius * 2).roundToInt().coerceAtMost(12)
    for (n in 0 until roots) {
      val angle = n * PI * 2 / roots + noise(at.seed, n, 0, 0, 73) * 0.8
      val reach = radius + if (length.first > 0) length.at(noise(at.seed, n, 0, 0, 74)).toDouble() else 2.5 + noise(at.seed, n, 0, 0, 74) * 3
      val lift = 2 + noise(at.seed, n, 0, 0, 76) * 2.5
      var previous = at.floor + lift.roundToInt()
      val steps = (reach * 2).roundToInt()
      for (step in 0..steps) {
        val t = step / steps.toDouble()
        val x = (middle.first + cos(angle) * (radius + (reach - radius) * sqrt(t))).roundToInt()
        val z = (middle.second + sin(angle) * (radius + (reach - radius) * sqrt(t))).roundToInt()
        val y = (at.floor + lift * (1 - t * t * 2)).roundToInt()
        for (py in max(previous - 1, y) downTo y) if (open(at, x, py, z)) at.set(x, py, z, wood)
        previous = y
        if (step == steps) down(at, column(x, z), y - 1, depth) { wood }
      }
    }
  }

  /** ROOTS, WEBBED, ARMS and FAN_SPREAD: lines that go down and out from each block of the base. */
  private fun legs(at: Placement) {
    val state = blocks.firstOrNull() ?: at.model.trunk?.state?.let(::bark) ?: material(at)
    val edge = at.base.keys.filter { c -> sides.any { (dx, dz) -> !at.base.containsKey(column(columnX(c) + dx, columnZ(c) + dz)) } }
    for (c in edge) {
      val ways = when (type) {
        Type.ARMS -> sides8.filter { it.first != 0 && it.second != 0 }
        Type.FAN_SPREAD -> sides8
        else -> List(if (type == Type.WEBBED) 3 else 2) { sides8.at(noise(at.seed, columnX(c), it, columnZ(c), 81)) }
      }
      for ((n, way) in ways.withIndex()) {
        // Outwards only: the ones that go below the structure are never seen.
        if (way.first * (columnX(c) - at.middleX) + way.second * (columnZ(c) - at.middleZ) < 0) continue
        var x = columnX(c)
        var z = columnZ(c)
        for (step in 1..depth) {
          val turn = type == Type.ROOTS || type == Type.WEBBED
          if (!turn || noise(at.seed, x, step + n * 100, z, 82) < 0.6) {
            x += way.first
            z += way.second
          }
          val y = at.floor - if (type == Type.WEBBED) step / 2 else step
          if (!open(at, x, y, z)) break
          at.set(x, y, z, state)
        }
      }
    }
    for ((c, own) in at.base) if (StructureModel.isWood(own) || StructureModel.holds(own)) down(at, c, at.floor - 1, depth) { own }
  }

  companion object {
    private val sides = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    private val sides8 = sides + listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)

    /** For structures that came as ruins. */
    @JvmField
    val RUINED = StructureFoundation(Type.RUINS, emptyList(), Type.RUINS.depth, Type.RUINS.width, Type.RUINS.rough, 6, 0..0, 0..0, true)

    @JvmField
    val NONE = StructureFoundation(Type.NONE, emptyList(), 0, 0, 0.0, 6, 0..0, 0..0, true)

    @JvmField
    val LOADER = OptionsLoader("The foundation", "type") { options ->
      val type = options.choice("type", Type.NONE)
      StructureFoundation(
        type, options.blocks("block"), options.int("depth", type.depth, 1, 4096), options.int("width", type.width, 0, 24), options.number("rough", type.rough, 0.0, 1.0),
        options.int("every", if (type == Type.STILTS) 5 else 7, 2, 32), options.range("roots", 0..0, 0, 24), options.range("length", 0..0, 0, 32), options.flag("water", true)
      )
    }
  }
}
