package com.dfsek.terra.bukkit.structure

import com.dfsek.tectonic.api.loader.type.TypeLoader
import com.dfsek.terra.api.config.ConfigPack
import com.dfsek.terra.api.structure.Structure
import com.dfsek.terra.api.util.Rotation
import com.dfsek.terra.api.world.WritableWorld
import com.dfsek.terra.api.world.chunk.Chunk
import com.dfsek.terra.api.postgen.PostgenCallback
import com.dfsek.terra.api.world.landscape.Landscape
import com.dfsek.terra.api.world.landscape.Relief
import com.dfsek.terra.bukkit.memory.Box
import com.dfsek.terra.bukkit.memory.Memory
import com.dfsek.terra.bukkit.memory.StructureBook
import com.dfsek.terra.bukkit.memory.StructureMemory
import com.dfsek.terra.bukkit.memory.StructureRecord
import com.dfsek.terra.bukkit.structure.config.AssemblyTemplate
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import it.unimi.dsi.fastutil.longs.LongArrayList
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import java.util.Random
import java.util.concurrent.ConcurrentHashMap

/** `start: HALL`, `[HALL, GATE]` or `{HALL: 3, GATE: 1}`. */
class AssemblyStart(val weights: Map<String, Int>) {
  companion object {
    @JvmField
    val LOADER = TypeLoader<AssemblyStart> { _, value, _, _ ->
      AssemblyStart(when (value) {
        is Map<*, *> -> value.entries.associate { it.key.toString() to (it.value as? Number ?: 1).toInt() }
        is Collection<*> -> value.associate { it.toString() to 1 }
        else -> mapOf(value.toString() to 1)
      })
    }
  }
}

/** The pieces, by the id of their BETTER_STRUCTURE. */
class AssemblyPieces(val pieces: List<Piece>) {
  class Piece(val id: String, val weight: Int, val count: IntRange?, val depth: IntRange, val end: Boolean, val lay: Boolean, val boss: Boolean, val doors: List<Door>)

  companion object {
    private const val MANY = 100_000

    @JvmField
    val LOADER = TypeLoader<AssemblyPieces> { _, value, loader, depth ->
      val all = (value as? Map<*, *> ?: throw IllegalArgumentException("pieces: is a list of names, each one with its options: { HALL: { weight: 3 } }"))
      AssemblyPieces(all.map { (id, raw) ->
        val o = Options(raw as? Map<*, *> ?: mapOf("weight" to (raw ?: 1)), loader, depth, "piece $id")
        val doors = o.list("doors").map { door ->
          val at = (door.raw("at") as? List<*>)?.map { (it as? Number)?.toInt() }?.takeIf { it.size == 3 && null !in it }?.filterNotNull() ?: door.fail("\"at\" is [x, y, z] in the file")
          val kind = door.text("kind", "door")
          Door(at[0], at[1], at[2], door.choice("side", Side.NORTH), kind, door.text("to", kind)).also { door.done() }
        }
        Piece(id.toString(), o.int("weight", 1, 0, MANY), if (o.has("count")) o.range("count", 0..MANY, 0, MANY) else null, o.range("depth", 0..MANY, 0, MANY),
          o.flag("end", false), o.flag("lay", false), o.flag("boss", false), doors).also { o.done() }
      })
    }
  }
}

/**
 * A village or dungeon: pieces joined by their doors, another one each time. The pieces are BETTER_STRUCTUREs, with all that those can
 * do. The server knows where every piece goes before it is made, so each chunk makes its own part.
 */
class Assembly(private val options: AssemblyTemplate, private val pack: ConfigPack) : SiteStructure, Structure {
  private class Rules(val structures: Map<PieceRule, BetterStructure>, val layout: Layout, val boss: Set<PieceRule>, val reach: Int)

  private data class Place(val world: Long, val seed: Long, val x: Int, val y: Int, val z: Int)

  /** @property seals the blocks that close the doors that lead nowhere */
  private class Made(val pieces: List<PlacedPiece>, val seals: Set<Triple<Int, Int, Int>>)

  private val rules by lazy(::prepare)
  private val made = ConcurrentHashMap<Place, Made>()

  override val memory: Memory? get() = options.memory
  override val reach: Int get() = options.reach

  private fun fail(text: String): Nothing = throw IllegalArgumentException("${options.id}: $text")

  /** With all the structures of the pack there: finds the pieces and their doors, and tells what can never fit. */
  private fun prepare(): Rules {
    val registry = pack.getRegistry(Structure::class.java)
    val structures = Object2ObjectLinkedOpenHashMap<PieceRule, BetterStructure>()
    val boss = ObjectOpenHashSet<PieceRule>()
    val byName = Object2ObjectLinkedOpenHashMap<String, PieceRule>()
    for (piece in options.pieces.pieces) {
      val structure = registry.getByID(piece.id).orElse(null) ?: fail("there is no structure ${piece.id} in the pack")
      if (structure !is BetterStructure) fail("${piece.id} can't be a piece: only a BETTER_STRUCTURE can")
      val isStart = piece.id in options.start.weights
      val files = structure.models.mapIndexed { i, model ->
        val doors = piece.doors + structure.doors.getOrElse(i) { emptyList() }
        for (door in doors) if (door.x >= model.width || door.y >= model.height || door.z >= model.length || door.x < 0 || door.y < 0 || door.z < 0) {
          fail("${piece.id} has a door at ${door.x} ${door.y} ${door.z}, and its file is only ${model.width} x ${model.height} x ${model.length}")
        } else if (!onEdge(door, model)) fail("the door of ${piece.id} at ${door.x} ${door.y} ${door.z} looks ${door.side}, and there it is not at the edge of the file")
        PieceFile(model.width, model.height, model.length, doors)
      }
      if (files.any { it.doors.isEmpty() }) fail("${piece.id} has no doors: give it doors: [{ at: [x, y, z], side: NORTH }], or save it with jigsaw blocks")
      val weight = if (isStart) options.start.weights.getValue(piece.id) else piece.weight
      val rule = PieceRule(piece.id, files, weight, piece.count ?: if (isStart) 0..1 else 0..Int.MAX_VALUE, piece.depth, piece.end, piece.lay)
      if (piece.boss) boss += rule
      structures[rule] = structure
      byName[piece.id] = rule
    }
    val start = options.start.weights.keys.map { byName[it] ?: fail("it starts with $it, which is not one of its pieces:") }
    if ((options.follow >= 0 || options.cover >= 0) && !pack.context.has(Landscape::class.java)) fail("${if (options.follow >= 0) "follow" else "cover"}: needs a world file (world: in the pack.yml), which knows the land before it is there")
    if (options.follow >= 0 && options.cover >= 0) fail("follow: puts the pieces on the land and cover: below it, so only one of them can be there")
    if (options.follow < 0) structures.keys.firstOrNull { it.lay }?.let { fail("${it.id} has lay: true, which only does something with follow:") }
    val names = structures.keys.flatMap { rule -> rule.files.flatMap { file -> file.doors.map { it.name } } }.toSet()
    for (rule in structures.keys) for (door in rule.files.flatMap { it.doors }) if (door.target !in names) fail("${rule.id} has a door to \"${door.target}\", and no piece has a door of that kind")
    if (options.reach !in 8..StructureBook.MOST) fail("reach goes from 8 to ${StructureBook.MOST}")
    val size = options.size.range
    if (size.first < 1) fail("size has to be 1 or more")
    return Rules(structures, Layout(start, structures.keys.toList(), size, options.reach, options.apart, options.follow.coerceAtLeast(0)), boss, options.reach)
  }

  private fun onEdge(door: Door, model: StructureModel) = when (door.side) {
    Side.NORTH -> door.z == 0
    Side.SOUTH -> door.z == model.length - 1
    Side.WEST -> door.x == 0
    Side.EAST -> door.x == model.width - 1
    Side.UP -> door.y == model.height - 1
    Side.DOWN -> door.y == 0
  }

  private inner class Relieved(private val relief: Relief, private val seed: Long) : Land {
    private val heights = Long2ObjectOpenHashMap<IntArray>()
    private val waters = Long2ObjectOpenHashMap<IntArray>()

    private fun surfaces(x: Int, z: Int) = heights.getOrPut(StructureBook.chunk(x shr 4, z shr 4)) { relief.surfaces(seed, x shr 4, z shr 4) }

    override fun height(x: Int, z: Int): Int = surfaces(x, z)[(x and 15) shl 4 or (z and 15)]

    override fun isWet(x: Int, z: Int): Boolean =
      waters.getOrPut(StructureBook.chunk(x shr 4, z shr 4)) { relief.waters(seed, x shr 4, z shr 4, surfaces(x, z)) }[(x and 15) shl 4 or (z and 15)] != Relief.DRY
  }

  private fun made(world: WritableWorld, seed: Long, x: Int, y: Int, z: Int): Made {
    val place = Place(world.seed, seed, x, y, z)
    made[place]?.let { return it }
    if (made.size > 256) made.clear()
    val land = if (options.follow < 0 && options.cover < 0) null else Relieved(pack.context.get(Landscape::class.java).relief(), world.seed)
    val pieces = rules.layout.build(seed, x, y - options.sink, z, land.takeIf { options.follow >= 0 }, land.takeIf { options.cover >= 0 }, options.cover)
    val result = Made(pieces, if (options.seal == null) emptySet() else pieces.flatMapTo(ObjectOpenHashSet(), ::seals))
    return made.putIfAbsent(place, result) ?: result
  }

  /** The hole of each door that leads nowhere: the free blocks around it, in the wall it is in. */
  private fun seals(piece: PlacedPiece): List<Triple<Int, Int, Int>> {
    if (piece.open.isEmpty()) return emptyList()
    val model = rules.structures.getValue(piece.rule).models[piece.file].turn(QUARTERS[piece.turn], false)
    val full = ObjectOpenHashSet<Triple<Int, Int, Int>>()
    for (i in 0 until model.size) if (!model.state(i).isAir) full += Triple(piece.x + model.x(i), piece.y + model.y(i), piece.z + model.z(i))
    val holes = ObjectArrayList<Triple<Int, Int, Int>>()
    for (door in piece.open) {
      val seen = ObjectOpenHashSet<Triple<Int, Int, Int>>()
      val next = ArrayDeque(listOf(Triple(door.x, door.y, door.z)))
      while (next.isNotEmpty() && seen.size < 81) {
        val at = next.removeFirst()
        if (!piece.box.has(at.first, at.second, at.third) || at in full || !seen.add(at)) continue
        for (side in Side.entries) if (side != door.side && side != door.side.opposite) next += Triple(at.first + side.dx, at.second + side.dy, at.third + side.dz)
      }
      holes += seen
    }
    return holes
  }

  override fun plan(world: WritableWorld, x: Int, y: Int, z: Int, seed: Long) =
    StructureRecord(options.id, x, y, z, seed, made(world, seed, x, y, z).pieces.map { it.box })

  /** The pieces of one, for who wants to look at them. */
  fun pieces(world: WritableWorld, record: StructureRecord): List<PlacedPiece> = made(world, record.seed, record.x, record.y, record.z).pieces

  private fun placement(world: WritableWorld, record: StructureRecord, index: Int, piece: PlacedPiece, chunkX: Int?, chunkZ: Int) =
    rules.structures.getValue(piece.rule).piece(world, piece.file, piece.turn, piece.x, piece.y, piece.z, record.seed + index * 0x9E3779B97F4A7C15uL.toLong(),
      BetterStructure.Fit(piece.rule.lay, Layout.floor(piece.rule.files[piece.file]), options.history?.at(record.seed), options.style, record.x, record.z), chunkX, chunkZ)

  override fun complete(world: WritableWorld, record: StructureRecord, chunkX: Int, chunkZ: Int) {
    val made = made(world, record.seed, record.x, record.y, record.z)
    val minX = chunkX shl 4
    val minZ = chunkZ shl 4
    // The roads last: the foundation of a house can reach over them
    for (roads in listOf(false, true)) for ((index, piece) in made.pieces.withIndex()) {
      if (piece.rule.lay != roads) continue
      val box = piece.box
      val around = if (roads) 0 else FOUNDATION
      if (box.minX - around > minX + 15 || box.maxX + around < minX || box.minZ - around > minZ + 15 || box.maxZ + around < minZ) continue
      placement(world, record, index, piece, chunkX, chunkZ).place()
    }
    for ((x, y, z) in made.seals) if (x shr 4 == chunkX && z shr 4 == chunkZ && y >= world.minHeight && y < world.maxHeight) world.setBlockState(x, y, z, options.seal, false)
  }

  override fun started(world: WritableWorld, record: StructureRecord) = StructureStats.placed(options.id.uppercase())

  override fun containers(world: WritableWorld, record: StructureRecord): Map<Long, String> = Long2ObjectOpenHashMap<String>().also { all ->
    for ((index, piece) in pieces(world, record).withIndex()) all += rules.structures.getValue(piece.rule).extras.containers(placement(world, record, index, piece, null, 0))
  }

  /** In the piece with boss: true, or else in the one that is the furthest from the start. */
  override fun bossPlace(world: WritableWorld, record: StructureRecord): IntArray {
    val pieces = pieces(world, record)
    val room = pieces.firstOrNull { it.rule in rules.boss } ?: pieces.filter { !it.rule.end }.maxBy { it.depth }
    val shape = room.rule.files[room.file]
    val at = memory?.boss?.at ?: intArrayOf(shape.width / 2, Layout.floor(shape), shape.length / 2)
    val (dx, dz) = PlacedPiece.turned(at[0], at[2], shape.width, shape.length, room.turn)
    return intArrayOf(room.x + dx, room.y + at[1], room.z + dz)
  }

  override fun generate(x: Int, y: Int, z: Int, world: WritableWorld, random: Random, rotation: Rotation, chunkX: Int, chunkZ: Int): Boolean {
    val record = plan(world, x, y, z, random.nextLong() xor world.seed)
    val later = LongArrayList()
    val chunks = LongLinkedOpenHashSet()
    for (box in record.boxes) for (cx in (box.minX - FOUNDATION shr 4)..(box.maxX + FOUNDATION shr 4)) for (cz in (box.minZ - FOUNDATION shr 4)..(box.maxZ + FOUNDATION shr 4)) {
      chunks += StructureBook.chunk(cx, cz)
    }
    for (chunk in chunks) {
      val cx = chunk.toInt()
      val cz = (chunk shr 32).toInt()
      if (world.isAccessible(cx shl 4, y, cz shl 4) && world.isAccessible((cx shl 4) + 15, y, (cz shl 4) + 15)) complete(world, record, cx, cz) else later += chunk
    }
    started(world, record)
    record.missing += later
    if (memory != null && StructureMemory.remember(world, record)) return true
    for (chunk in later) world.addPostgenCallback(chunk.toInt() shl 4, (chunk shr 32).toInt() shl 4, Part(this, record, chunk, LaterPart.worldName(world)))
    return true
  }

  private class Part(private val assembly: Assembly, private val record: StructureRecord, private val chunk: Long, private val world: String?) : PostgenCallback {
    override fun postgen(world: WritableWorld, there: Chunk) {
      if (this.world != null && LaterPart.worldName(world) != this.world) world.addPostgenCallback(chunk.toInt() shl 4, (chunk shr 32).toInt() shl 4, this)
      else assembly.complete(world, record, chunk.toInt(), (chunk shr 32).toInt())
    }
  }

  companion object {
    private const val FOUNDATION = 16
    private val QUARTERS = arrayOf(Rotation.NONE, Rotation.CW_90, Rotation.CW_180, Rotation.CCW_90)

    /** So that what is wrong shows when the pack loads, and not when a player comes by. */
    @JvmStatic
    fun prepareAll(pack: ConfigPack) = pack.getRegistry(Structure::class.java).entries().filterIsInstance<Assembly>().forEach { it.rules }
  }
}
