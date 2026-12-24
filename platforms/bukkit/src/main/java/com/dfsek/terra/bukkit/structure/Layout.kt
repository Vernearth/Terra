package com.dfsek.terra.bukkit.structure

import com.dfsek.terra.bukkit.memory.Box
import it.unimi.dsi.fastutil.ints.IntArrayList
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import java.util.Random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Where a door looks. */
enum class Side(val dx: Int, val dy: Int, val dz: Int) {
  NORTH(0, 0, -1), EAST(1, 0, 0), SOUTH(0, 0, 1), WEST(-1, 0, 0), UP(0, 1, 0), DOWN(0, -1, 0);

  val opposite: Side get() = if (dy != 0) entries[9 - ordinal] else entries[(ordinal + 2) % 4]

  /** After some quarters of a turn to the right. */
  fun turn(quarters: Int): Side = if (dy != 0) this else entries[(ordinal + quarters) and 3]
}

/**
 * Where a piece goes on to another one.
 *
 * @property name what kind of door it is
 * @property target the kind of door it wants on the other side
 */
data class Door(val x: Int, val y: Int, val z: Int, val side: Side, val name: String, val target: String = name)

/** One file of a piece: how big it is, and its doors. */
class PieceFile(val width: Int, val height: Int, val length: Int, val doors: List<Door>)

/**
 * A piece of a village or dungeon.
 *
 * @property count how many times it can be there. It is not finished without the smallest number
 * @property depth how many doors there are between it and the start
 * @property end it only closes doors that lead nowhere
 * @property lay every column of it lies on the land, as a road does
 */
class PieceRule(val id: String, val files: List<PieceFile>, val weight: Int = 1, val count: IntRange = 0..Int.MAX_VALUE, val depth: IntRange = 0..Int.MAX_VALUE,
                val end: Boolean = false, val lay: Boolean = false)

/** A piece in its place: [x], [y], [z] is its lowest corner, after it was turned. */
class PlacedPiece(val rule: PieceRule, val file: Int, val turn: Int, val x: Int, val y: Int, val z: Int, val depth: Int, val box: Box) {
  /** Its doors that lead nowhere, in the world. */
  val open = ObjectArrayList<Door>()

  fun door(door: Door): Door {
    val shape = rule.files[file]
    val (dx, dz) = turned(door.x, door.z, shape.width, shape.length, turn)
    return Door(x + dx, y + door.y, z + dz, door.side.turn(turn), door.name, door.target)
  }

  companion object {
    /** The same as StructureModel.turned, with quarters to the right. */
    fun turned(x: Int, z: Int, width: Int, length: Int, turn: Int): Pair<Int, Int> = when (turn) {
      1 -> length - 1 - z to x
      2 -> width - 1 - x to length - 1 - z
      3 -> z to width - 1 - x
      else -> x to z
    }
  }
}

/** The land that a village stands on. */
interface Land {
  /** The highest block of the ground. */
  fun height(x: Int, z: Int): Int

  fun isWet(x: Int, z: Int): Boolean
}

/**
 * Joins pieces by their doors: the first one, then one behind each open door, until there are enough. What is chosen depends on the
 * seed and the place only.
 *
 * @property size how many pieces, without the ones that only close a door
 * @property reach how far a piece can go from the start, to each side
 * @property apart free blocks between two pieces that are not joined. The ones that lie on the land do not count
 * @property climb with a land, how much higher or lower the next piece can stand
 */
class Layout(private val start: List<PieceRule>, private val rules: List<PieceRule>, private val size: IntRange, private val reach: Int,
             private val apart: Int = 0, private val climb: Int = 3) {
  private val normal = rules.filter { !it.end }
  private val ends = rules.filter { it.end }

  /**
   * @param y the lowest height of the first piece. With a [land] it is the first height above the ground
   * @param land every piece stands on it
   * @param above every piece but the first is below it, with [cover] blocks over it
   */
  fun build(seed: Long, x: Int, y: Int, z: Int, land: Land? = null, above: Land? = null, cover: Int = 0): List<PlacedPiece> {
    var best: Attempt? = null
    for (attempt in 0 until ATTEMPTS) {
      val now = Attempt(Random(mix(seed + attempt * 0x5DEECE66DL)), x, y, z, land, above, cover)
      now.run()
      if (best == null || now.score > best.score) best = now
      if (now.isDone) break
    }
    return best!!.pieces
  }

  private inner class Attempt(private val random: Random, private val x: Int, private val y: Int, private val z: Int, private val land: Land?,
                              private val above: Land?, private val cover: Int) {
    val pieces = ObjectArrayList<PlacedPiece>()
    private val count = Object2IntOpenHashMap<PieceRule>()
    private val target = size.at(random.nextDouble())
    private var filled = 0

    private val missing get() = (rules + start).distinct().sumOf { max(0, needed(it) - (count[it] ?: 0)) }

    val isDone get() = missing == 0 && filled >= size.first
    val score get() = filled - missing * 1000

    private fun needed(rule: PieceRule) = if (rule in start && rule !in rules) 0 else rule.count.first

    fun run() {
      val first = pick(start) ?: return
      val file = random.nextInt(first.files.size)
      val shape = first.files[file]
      val turn = random.nextInt(4)
      val width = if (turn and 1 == 0) shape.width else shape.length
      val length = if (turn and 1 == 0) shape.length else shape.width
      val at = stand(first, file, turn, x - width / 2, y, z - length / 2, 0, null) ?: place(first, file, turn, x - width / 2, y - floor(shape), z - length / 2, 0)
      add(at)

      while (true) {
        val doors = open()
        if (doors.isEmpty() || filled >= target && missing == 0) break
        // Mostly on from the oldest door, so that it grows to all sides, now and then anywhere
        val next = if (random.nextInt(3) == 0) doors[random.nextInt(doors.size)] else doors[0]
        val must = normal.filter { needed(it) > (count[it] ?: 0) }
        val late = filled + missing >= target
        val added = (if (late) join(next.first, next.second, must) else null) ?: if (filled < target) join(next.first, next.second, normal) else null
        if (added == null) closed += next.second else add(added)
      }
      closed.clear()
      for ((piece, door) in open()) join(piece, door, ends)?.let(::add)
      for ((piece, door) in open()) piece.open += door
    }

    private val closed = ObjectOpenHashSet<Door>()

    /** The doors with nothing behind them, the oldest first. */
    private fun open(): List<Pair<PlacedPiece, Door>> {
      val all = pieces.flatMap { piece -> piece.rule.files[piece.file].doors.map { piece to piece.door(it) } }
      // Two doors that look at each other are one, however they came there
      val places = all.mapTo(ObjectOpenHashSet()) { (_, door) -> if (land == null) listOf(door.x, door.y, door.z, door.side.ordinal) else listOf(door.x, 0, door.z, door.side.ordinal) }
      return all.filter { (_, door) ->
        door !in closed && listOf(door.x + door.side.dx, if (land == null) door.y + door.side.dy else 0, door.z + door.side.dz, door.side.opposite.ordinal) !in places
      }
    }

    private fun add(piece: PlacedPiece) {
      pieces += piece
      count.merge(piece.rule, 1, Int::plus)
      if (!piece.rule.end) filled++
    }

    /** A piece behind a door, or null when none fits there. */
    private fun join(from: PlacedPiece, door: Door, choices: List<PieceRule>): PlacedPiece? {
      val depth = from.depth + 1
      val left = choices.filterTo(ObjectArrayList()) { rule ->
        (count[rule] ?: 0) < rule.count.last && depth in rule.depth && rule.files.any { file -> file.doors.any { it.name == door.target } }
      }
      while (left.isNotEmpty()) {
        val rule = pick(left) ?: return null
        left -= rule
        val ways = ObjectArrayList<Triple<Int, Door, Int>>()
        for ((index, file) in rule.files.withIndex()) for (own in file.doors) if (own.name == door.target) {
          for (turn in 0..3) if (own.side.turn(turn) == door.side.opposite) ways += Triple(index, own, turn)
        }
        ways.shuffle(random)
        for ((file, own, turn) in ways) {
          val shape = rule.files[file]
          val (dx, dz) = PlacedPiece.turned(own.x, own.z, shape.width, shape.length, turn)
          val px = door.x + door.side.dx - dx
          val pz = door.z + door.side.dz - dz
          val piece = if (land == null) place(rule, file, turn, px, door.y + door.side.dy - own.y, pz, depth)
          else stand(rule, file, turn, px, land.height(door.x + door.side.dx, door.z + door.side.dz) + 1, pz, depth, from) ?: continue
          if (fits(piece, from)) return piece
        }
      }
      return null
    }

    private fun fits(piece: PlacedPiece, from: PlacedPiece): Boolean {
      val box = piece.box
      if (box.minX < x - reach || box.maxX > x + reach || box.minZ < z - reach || box.maxZ > z + reach) return false
      if (above != null) for (px in (box.minX until box.maxX step 3) + box.maxX) for (pz in (box.minZ until box.maxZ step 3) + box.maxZ) {
        if (above.height(px, pz) < box.maxY + cover) return false
      }
      return pieces.none { other ->
        val space = if (other === from || other.rule.lay || piece.rule.lay) 0 else apart
        val there = other.box
        box.minX - space <= there.maxX && box.maxX + space >= there.minX && box.minZ - space <= there.maxZ && box.maxZ + space >= there.minZ &&
          (land != null || box.minY <= there.maxY && box.maxY >= there.minY)
      }
    }

    private fun place(rule: PieceRule, file: Int, turn: Int, x: Int, y: Int, z: Int, depth: Int, low: Int = y, high: Int = y): PlacedPiece {
      val shape = rule.files[file]
      val width = if (turn and 1 == 0) shape.width else shape.length
      val length = if (turn and 1 == 0) shape.length else shape.width
      return PlacedPiece(rule, file, turn, x, y, z, depth, Box(x, low, z, x + width - 1, high + shape.height - 1, z + length - 1))
    }

    /** On the land, or null where it is wet, too steep, or too far up or down from the piece before. */
    private fun stand(rule: PieceRule, file: Int, turn: Int, x: Int, near: Int, z: Int, depth: Int, from: PlacedPiece?): PlacedPiece? {
      val land = land ?: return null
      val shape = rule.files[file]
      val width = if (turn and 1 == 0) shape.width else shape.length
      val length = if (turn and 1 == 0) shape.length else shape.width
      val heights = IntArrayList()
      val step = if (rule.lay) 1 else 3
      var before = 0
      for (px in (0 until width step step) + (width - 1)) for ((i, pz) in ((0 until length step step) + (length - 1)).withIndex()) {
        if (land.isWet(x + px, z + pz)) return null
        val height = land.height(x + px, z + pz)
        // A road goes up a step at a time
        if (rule.lay && i > 0 && abs(height - before) > 1) return null
        before = height
        heights += height
      }
      heights.sort()
      val low = heights.first()
      val high = heights.last()
      val floor = floor(shape)
      if (rule.lay) {
        if (high - low > max(width, length)) return null
        return place(rule, file, turn, x, near - floor, z, depth, low + 1 - floor, high + 1 - floor)
      }
      if (high - low > climb + 2) return null
      val y = heights[heights.size / 2] + 1
      if (from != null && abs(y - near) > climb) return null
      return place(rule, file, turn, x, y - floor, z, depth)
    }

    private fun pick(rules: List<PieceRule>): PieceRule? {
      if (rules.isEmpty()) return null
      var roll = random.nextInt(max(1, rules.sumOf { it.weight }))
      for (rule in rules) {
        roll -= rule.weight
        if (roll < 0) return rule
      }
      return rules.last()
    }
  }

  companion object {
    private const val ATTEMPTS = 40

    /** Seeds that are next to each other would begin with almost the same numbers. */
    private fun mix(seed: Long): Long {
      val n = (seed xor (seed ushr 30)) * 0xBF58476D1CE4E5B9uL.toLong()
      return n xor (n ushr 27)
    }

    /** The layer of a file where one walks in: its lowest door. */
    fun floor(shape: PieceFile): Int = shape.doors.minOfOrNull { it.y } ?: 0
  }
}
