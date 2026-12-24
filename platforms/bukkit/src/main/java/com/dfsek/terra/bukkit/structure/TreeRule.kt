package com.dfsek.terra.bukkit.structure

import com.dfsek.terra.api.block.state.BlockState
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import net.minecraft.core.Direction
import net.minecraft.world.level.block.LeavesBlock
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import java.util.Random
import kotlin.math.*

/** The height of the ground at some blocks from the trunk, against the one at the trunk. */
fun interface Slope {
  fun at(dx: Int, dz: Int): Int
}

/**
 * A tree that grows by rule in place of a file: another one at every place, and the same one again for the same place.
 *
 * On a slope it leans to the open side, where the light comes from, its branches are longer there, and its roots go down the bank.
 *
 * ```yaml
 * type: BETTER_STRUCTURE
 * tree:
 *   wood: minecraft:spruce_log
 *   leaves: [ minecraft:oak_leaves, minecraft:oak_leaves, minecraft:azalea_leaves ]
 *   height: 14..22
 *   crown: ROUND            # CONE, WIDE, UMBRELLA, COLUMN
 *   crown-from: 0.4         # where the lowest branches are
 *   width: 5..8             # blocks from the trunk to the end of the longest branches
 *   branches: 9..13
 *   trunk: 1.2              # radius at the foot
 * ```
 */
class TreeRule(
  private val wood: BlockState, private val leaves: List<BlockState>, private val height: IntRange, private val crown: Crown, private val from: Double,
  private val width: IntRange, private val branches: IntRange, private val trunk: Double, private val bend: Double, private val light: Double,
  private val roots: IntRange, private val dense: Double, private val hang: Double, private val stems: IntRange
) {
  enum class Crown {
    ROUND, CONE, WIDE, UMBRELLA, COLUMN;

    /** How long the branches are, from the lowest ones (0) to the top (1). */
    fun at(u: Double) = when (this) {
      ROUND -> sin(PI * (0.2 + 0.72 * u)).pow(0.7)
      CONE -> 1 - u * 0.88
      WIDE -> if (u < 0.35) 0.75 + u * 0.7 else 1 - (u - 0.35) * 0.95
      UMBRELLA -> if (u < 0.55) 0.3 + u * 0.4 else 1 - (u - 0.55) * 0.5
      COLUMN -> 0.55 + 0.45 * sin(PI * (0.1 + 0.8 * u))
    }
  }

  /** The furthest a block can be from the trunk. */
  private val reach = min(width.last * 2 + 8, 60)

  fun grow(seed: Long, land: Slope): StructureModel {
    val random = Random(seed)
    val blocks = Long2ObjectOpenHashMap<BlockState>()
    fun put(x: Int, y: Int, z: Int, state: BlockState, over: Boolean) {
      if (abs(x) > reach || abs(z) > reach) return
      val key = key(x, y, z)
      if (over) blocks[key] = state else blocks.putIfAbsent(key, state)
    }

    val gx = (land.at(4, 0) - land.at(-4, 0)) / 8.0
    val gz = (land.at(0, 4) - land.at(0, -4)) / 8.0
    val steep = hypot(gx, gz)
    val pull = min(steep, 1.0) * light                          // how much one side has more light than the other
    val openX = if (steep > 0.05) -gx / steep else 0.0
    val openZ = if (steep > 0.05) -gz / steep else 0.0

    val count = stems.at(random.nextDouble())
    val turn = random.nextDouble() * PI * 2
    for (stem in 0 until count) {
      // More stems from one foot: they part, and the later ones are smaller
      val share = 1 - stem * 0.17
      val tall = height.at(random.nextDouble()) * share
      val spread = width.at(random.nextDouble()) * if (count > 1) 0.75 else 1.0
      val foot = trunk * (0.8 + random.nextDouble() * 0.4) * share
      val apart = if (count > 1) 0.16 + random.nextDouble() * 0.1 else 0.0
      val side = turn + stem * PI * 2 / count
      val leanX = cos(side) * apart + (random.nextDouble() - 0.5) * bend * 0.5
      val leanZ = sin(side) * apart + (random.nextDouble() - 0.5) * bend * 0.5
      val phase = random.nextDouble() * 6
      fun trunkX(h: Double) = leanX * h + openX * pull * 0.3 * tall * sqrt(h / tall) * (h / tall) + sin(h / tall * 4 + phase) * bend * tall * 0.09 - sin(phase) * bend * tall * 0.09
      fun trunkZ(h: Double) = leanZ * h + openZ * pull * 0.3 * tall * sqrt(h / tall) * (h / tall) + cos(h / tall * 3.4 + phase) * bend * tall * 0.09 - cos(phase) * bend * tall * 0.09

      val upright = axis(Direction.Axis.Y)
      var lastX = 0
      var lastZ = 0
      for (h in 0..tall.roundToInt() - (if (crown == Crown.CONE) 2 else 0)) {
        val t = h / tall
        val cx = trunkX(h.toDouble())
        val cz = trunkZ(h.toDouble())
        val radius = foot * (1 - 0.72 * t) * if (h < 2) 1.25 else 1.0
        val r = ceil(radius).toInt()
        val mx = cx.roundToInt()
        val mz = cz.roundToInt()
        for (dx in -r..r) for (dz in -r..r) if (hypot(mx + dx - cx, mz + dz - cz) < radius) put(mx + dx, h, mz + dz, upright, true)
        put(mx, h, mz, upright, true)
        // It never stands on an edge only
        if (mx != lastX || mz != lastZ) put(lastX, h, lastZ, upright, true)
        lastX = mx
        lastZ = mz
        // Down to the ground on the low side of a slope
        if (h == 0) for (dx in -r..r) for (dz in -r..r) if (hypot(dx - cx, dz - cz) < radius || dx == 0 && dz == 0) for (y in max(land.at(dx, dz), -DEEP) + 1..<0) put(dx, y, dz, upright, true)
      }

      val many = branches.at(random.nextDouble()).let { if (count > 1) (it * 0.7).roundToInt().coerceAtLeast(3) else it }
      var angle = random.nextDouble() * PI * 2
      for (i in 0 until many) {
        val u = ((i + random.nextDouble() * 0.9) / many).coerceIn(0.0, 1.0)
        val h = tall * (from + (0.96 - from) * u)
        angle += 2.4 + (random.nextDouble() - 0.5) * 0.7
        val lit = 1 + pull * 0.8 * (cos(angle) * openX + sin(angle) * openZ)
        val length = spread * crown.at(u) * (0.72 + random.nextDouble() * 0.45) * lit
        if (length < 1.2) continue
        val climb = when (crown) {
          Crown.CONE -> -0.05 + u * 0.25
          Crown.COLUMN -> 1.1
          Crown.UMBRELLA -> 0.45
          else -> 0.22 + u * 0.55
        }
        branch(::put, random, land, trunkX(h), h, trunkZ(h), angle, length, climb, true)
      }
      if (crown == Crown.CONE) {
        // The tip is all needles: no bare pole stands out of it
        var h = tall * 0.78
        while (h < tall) {
          blob(::put, random, land, trunkX(h), h, trunkZ(h), 1.3 + (tall - h) * 0.14)
          h += 1.5
        }
        blob(::put, random, land, trunkX(tall), tall, trunkZ(tall), 1.1)
      } else blob(::put, random, land, trunkX(tall), tall + 0.4, trunkZ(tall), 1.7 + spread * 0.12)
    }

    // Roots over the ground, down the bank more than up
    val rooted = roots.at(random.nextDouble())
    var angle = random.nextDouble() * PI * 2
    for (i in 0 until rooted) {
      angle += PI * 2 / rooted + (random.nextDouble() - 0.5) * 0.6
      val down = cos(angle) * openX + sin(angle) * openZ
      val length = trunk + 1 + random.nextDouble() * (1.5 + trunk) + max(down, 0.0) * min(steep, 1.5) * 4
      var last = 0
      var step = 0.6
      var turned = angle
      var px = 0.0
      var pz = 0.0
      while (step < length) {
        turned += (random.nextDouble() - 0.5) * 0.4
        px += cos(turned) * 0.6
        pz += sin(turned) * 0.6
        step += 0.6
        val x = px.roundToInt()
        val z = pz.roundToInt()
        val ground = land.at(x, z) + 1
        if (ground > 1 || ground < last - 3 || ground < -DEEP) break
        val lying = axis(if (abs(cos(turned)) > abs(sin(turned))) Direction.Axis.X else Direction.Axis.Z)
        for (y in ground..max(ground, last - 1)) put(x, y, z, if (y == ground) lying else axis(Direction.Axis.Y), false)
        if (step < length * 0.35 && trunk > 1) put(x, ground + 1, z, axis(Direction.Axis.Y), false)
        last = ground
      }
    }
    return model(blocks)
  }

  private fun branch(put: (Int, Int, Int, BlockState, Boolean) -> Unit, random: Random, land: Slope, x: Double, y: Double, z: Double, angle: Double, length: Double, climb: Double, forks: Boolean) {
    var turned = angle
    var px = x
    var py = y
    var pz = z
    var lx = x.roundToInt()
    var ly = y.roundToInt()
    var lz = z.roundToInt()
    var gone = 0.0
    val fork = length * (0.4 + random.nextDouble() * 0.2)
    var forked = !forks || length < 3.5
    while (gone < length) {
      turned += (random.nextDouble() - 0.5) * 0.35
      gone += 0.5
      px += cos(turned) * 0.5
      pz += sin(turned) * 0.5
      py += climb * 0.5 * (0.6 + 0.8 * gone / length)
      val nx = px.roundToInt()
      val ny = py.roundToInt()
      val nz = pz.roundToInt()
      // Side to side, so that no part of it hangs on a corner
      val lying = axis(if (abs(cos(turned)) > abs(sin(turned))) Direction.Axis.X else Direction.Axis.Z)
      if (ny != ly) put(lx, ny, lz, axis(Direction.Axis.Y), true)
      if (nx != lx && nz != lz) put(nx, ny, lz, lying, true)
      if (nx != lx || nz != lz) put(nx, ny, nz, lying, true)
      lx = nx
      ly = ny
      lz = nz
      if (!forked && gone >= fork) {
        forked = true
        val way = if (random.nextBoolean()) 1 else -1
        branch(put, random, land, px, py, pz, turned + way * (0.6 + random.nextDouble() * 0.4), (length - gone) * 0.9, climb * 1.2, false)
        if (length > 7) branch(put, random, land, px, py, pz, turned - way * (0.7 + random.nextDouble() * 0.4), (length - gone) * 0.7, climb, false)
      }
    }
    if (length > 4) blob(put, random, land, x + (px - x) * 0.62, y + (py - y) * 0.62 + 0.6, z + (pz - z) * 0.62, 1.3 + length * 0.1)
    blob(put, random, land, px, py + 0.4, pz, 1.5 + min(length * 0.14, 1.6) + random.nextDouble() * 0.5)
  }

  /** A cloud of leaves around the end of a branch, with a loose edge. */
  private fun blob(put: (Int, Int, Int, BlockState, Boolean) -> Unit, random: Random, land: Slope, x: Double, y: Double, z: Double, size: Double) {
    val r = size * dense
    val up = r * if (crown == Crown.UMBRELLA) 0.5 else 0.72
    val state = leaves[random.nextInt(leaves.size)]
    for (bx in floor(x - r).toInt()..ceil(x + r).toInt()) for (bz in floor(z - r).toInt()..ceil(z + r).toInt()) {
      var lowest = Int.MAX_VALUE
      for (by in floor(y - up).toInt()..ceil(y + up).toInt()) {
        val far = sqrt(((bx - x) / r).pow(2) + ((by - y) / up).pow(2) + ((bz - z) / r).pow(2))
        if (far > 1 || far > 0.72 && random.nextDouble() < 0.4 || by < 2) continue
        put(bx, by, bz, if (random.nextDouble() < 0.12) leaves[random.nextInt(leaves.size)] else state, false)
        if (lowest == Int.MAX_VALUE) lowest = by
      }
      if (hang > 0 && lowest != Int.MAX_VALUE && random.nextDouble() < hang) for (k in 1..1 + random.nextInt(3)) if (lowest - k > max(land.at(0, 0), 0) + 2) put(bx, lowest - k, bz, state, false)
    }
  }

  private val logs = Direction.Axis.entries.associateWith { side ->
    wood.game().let { if (it.hasProperty(BlockStateProperties.AXIS)) it.setValue(BlockStateProperties.AXIS, side).terra() else wood }
  }

  private fun axis(side: Direction.Axis) = logs.getValue(side)

  private fun model(blocks: Map<Long, BlockState>): StructureModel {
    val low = blocks.keys.minOf(::y)
    val high = blocks.keys.maxOf(::y)
    val far = blocks.keys.maxOf { max(abs(x(it)), abs(z(it))) }
    // The trunk is in the middle of the box, which is where a structure is held
    val sorted = blocks.entries.sortedWith(compareBy({ y(it.key) }, { z(it.key) }, { x(it.key) }))
    return StructureModel.of(far * 2 + 1, high - low + 1, far * 2 + 1, -low,
      IntArray(sorted.size) { sorted[it].key.let { key -> StructureModel.pack(x(key) + far, y(key) - low, z(key) + far) } }, Array(sorted.size) { sorted[it].value })
  }

  companion object {
    private const val DEEP = 12
    private const val HALF = 512

    private fun key(x: Int, y: Int, z: Int) = (y + HALF).toLong() shl 40 or ((z + HALF).toLong() shl 20) or (x + HALF).toLong()
    private fun x(key: Long) = (key and 0xFFFFF).toInt() - HALF
    private fun z(key: Long) = (key shr 20 and 0xFFFFF).toInt() - HALF
    private fun y(key: Long) = (key shr 40).toInt() - HALF

    @JvmField
    val LOADER = OptionsLoader("tree", "wood") { o ->
      val wood = o.blocks("wood").firstOrNull() ?: o.fail("a tree needs \"wood\": the log of its trunk")
      // They stay whatever is far from the trunk
      val leaves = o.blocks("leaves").map { it.game().let { game -> if (game.hasProperty(LeavesBlock.PERSISTENT)) game.setValue(LeavesBlock.PERSISTENT, true).terra() else it } }
      if (leaves.isEmpty()) o.fail("a tree needs \"leaves\": one block or a list")
      TreeRule(wood, leaves, o.range("height", 10..15, 3, 90), o.choice("crown", Crown.ROUND), o.number("crown-from", 0.4, 0.0, 0.9), o.range("width", 4..6, 1, 26),
        o.range("branches", 8..11, 0, 60), o.number("trunk", 0.9, 0.3, 6.0), o.number("bend", 0.25, 0.0, 1.0), o.number("light", 0.8, 0.0, 1.0),
        o.range("roots", 3..5, 0, 12), o.number("dense", 1.0, 0.4, 2.0), o.number("hang", 0.0, 0.0, 1.0), o.range("stems", 1..1, 1, 5))
    }
  }
}
