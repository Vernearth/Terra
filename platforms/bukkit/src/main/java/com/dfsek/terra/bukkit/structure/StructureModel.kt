package com.dfsek.terra.bukkit.structure

import com.dfsek.terra.api.block.state.BlockState
import com.dfsek.terra.api.handle.WorldHandle
import com.dfsek.terra.api.util.Rotation
import com.dfsek.terra.bukkit.world.block.data.BukkitBlockState
import com.mojang.serialization.Dynamic
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap
import it.unimi.dsi.fastutil.ints.*
import net.minecraft.SharedConstants
import net.minecraft.nbt.*
import net.minecraft.util.datafix.DataFixers
import net.minecraft.util.datafix.fixes.References
import org.bukkit.craftbukkit.block.data.CraftBlockData
import java.io.*
import java.util.concurrent.atomic.AtomicReferenceArray
import java.util.zip.GZIPInputStream

fun BlockState.game(): net.minecraft.world.level.block.state.BlockState = (this as BukkitBlockState).asNms()

fun net.minecraft.world.level.block.state.BlockState.terra(): BlockState = BukkitBlockState.newInstance(CraftBlockData.createData(this))

/**
 * The blocks of a structure, only the ones that exist: most of a schematic is air. They go from the bottom up.
 *
 * @property inside air between a floor, a roof and walls: it has to be dug when the structure is in a hill
 */
class StructureModel private constructor(
  val width: Int, val height: Int, val length: Int,
  private val places: IntArray, private val states: Array<BlockState>, private val sources: IntArray,
  val inside: IntArray, val data: Int2ObjectMap<CompoundTag>,
  /** Layers that are below the place where it stands: the roots of a tree on a slope. */
  val below: Int = 0
) {
  /** The blocks with data of their own (signs, heads, spawners): their indexes. Only these are looked at again. */
  val tagged: IntArray by lazy { (0 until size).filter { data.containsKey(pack(x(it), y(it), z(it))) }.toIntArray() }

  /** The blocks that can have loot. */
  val containers: IntArray by lazy { (0 until size).filter { state(it).game().block is net.minecraft.world.level.block.BaseEntityBlock }.toIntArray() }

  val size get() = places.size

  fun x(i: Int) = places[i] and 1023
  fun z(i: Int) = places[i] shr 10 and 1023
  fun y(i: Int) = places[i] shr 20
  fun state(i: Int) = states[i]

  /** Where the block is in the file, whatever the rotation. */
  fun source(i: Int) = sources[i]

  /** The lowest layer with blocks: a file can have empty ones below. */
  val bottom: Int get() = if (size == 0) 0 else y(0)

  /** The blocks of the lowest layer, which touch the ground: x | z << 10 to its index. */
  val base: Int2IntMap by lazy {
    val base = Int2IntLinkedOpenHashMap()
    for (i in places.indices) if (y(i) == bottom) base.put(places[i] and 0xFFFFF, i)
    base
  }

  /** The places of [inside] that are under the floor and not in a room: nothing is below them, a side of
   * them is open, or water gets to them from one like that. */
  private val under: it.unimi.dsi.fastutil.ints.IntSet by lazy {
    val lowest = Int2IntOpenHashMap()
    val within = IntOpenHashSet(inside)
    val filled = IntOpenHashSet()
    for (i in places.indices) {
      // A file can have air of its own, to keep a place open
      if (state(i).isAir) {
        within.add(places[i])
        continue
      }
      filled.add(places[i])
      val column = places[i] and 0xFFFFF
      if (!lowest.containsKey(column) || lowest.get(column) > y(i)) lowest.put(column, y(i))
    }
    val under = IntOpenHashSet()
    val next = IntArrayList()
    for (place in within.toIntArray()) {
      val open = lowest.getOrDefault(place and 0xFFFFF, Int.MAX_VALUE) > (place shr 20) ||
        OPENINGS.any { !within.contains(place + it) && !filled.contains(place + it) }
      if (open && under.add(place)) next.add(place)
    }
    // Sideways and down, never up: that would be through a hatch into the house
    while (!next.isEmpty) {
      val place = next.removeInt(next.size - 1)
      for (step in SIDES_AND_DOWN) if (within.contains(place + step) && under.add(place + step)) next.add(place + step)
    }
    under
  }

  fun isUnder(place: Int): Boolean = under.contains(place)

  /** Whether a block of it is air that is under the floor. */
  fun isOpenBelow(i: Int): Boolean = state(i).isAir && under.contains(places[i])

  /** Whether it stands on wood: a tree, a dead trunk. */
  val wooden: Boolean by lazy { base.isNotEmpty() && base.values.count { isWood(states[it]) } * 2 > base.size }

  /**
   * The wood of the first layers over the lowest one that has nothing of the file under it: the roots that lie higher, and the sides of a
   * trunk that begin above them. A branch does not count, only a root right over the ground or a trunk that goes on up.
   */
  val feet: IntList by lazy {
    val feet = IntArrayList()
    if (!wooden) return@lazy feet
    val lowest = Int2IntLinkedOpenHashMap()
    for (i in places.indices) if (!states[i].isAir && !isLeaf(states[i])) lowest.merge(places[i] and 0xFFFFF, i) { a, b -> if (y(a) <= y(b)) a else b }
    val wood = IntOpenHashSet()
    for (i in places.indices) if (isWood(states[i])) wood.add(places[i])
    for (i in lowest.values) {
      val over = y(i) - bottom
      if (over !in 1..5 || !isWood(states[i])) continue
      if (over <= 2 || (1..3).all { wood.contains(places[i] + (it shl 20)) }) feet.add(i)
    }
    feet
  }

  /** The block that is most of the base, among the ones that can hold something. */
  val material: BlockState? by lazy {
    val count = Object2IntLinkedOpenHashMap<BlockState>()
    for (i in base.values) if (holds(states[i])) count.merge(states[i], 1, Int::plus)
    if (count.isEmpty()) for (i in places.indices) if (y(i) <= height / 3 && holds(states[i])) count.merge(states[i], 1, Int::plus)
    count.maxByOrNull { it.value }?.key
  }

  /** The trunk: logs and wood of the first layers, with the middle and the radius of them. */
  val trunk: Trunk? by lazy {
    val found = places.indices.filter { y(it) <= bottom + 1 && isWood(states[it]) }
    if (found.isEmpty()) return@lazy null
    val cx = found.sumOf { x(it) } / found.size.toDouble()
    val cz = found.sumOf { z(it) } / found.size.toDouble()
    Trunk(cx, cz, Math.sqrt(found.size / 2.0 / Math.PI).coerceAtLeast(0.6), states[found.first()])
  }

  class Trunk(val x: Double, val z: Double, val radius: Double, val state: BlockState)

  private val turned = AtomicReferenceArray<StructureModel>(8)
  private val resized = java.util.concurrent.ConcurrentHashMap<Int, StructureModel>()

  /** Bigger or smaller, block by block: the same tree at another age. Made once for each size. Block data is left out. */
  fun scaled(scale: Double): StructureModel {
    val key = Math.round(scale * 100).toInt()
    if (key == 100 || size == 0) return this
    return resized.computeIfAbsent(key) {
      val f = key / 100.0
      val grid = Int2ObjectOpenHashMap<BlockState>(size)
      for (i in 0 until size) grid.put(places[i], states[i])
      val w = Math.round(width * f).toInt().coerceIn(1, 1023)
      val h = Math.round(height * f).toInt().coerceIn(1, 2047)
      val l = Math.round(length * f).toInt().coerceIn(1, 1023)
      // First to first and last to last on each side: a roof or cap one block thick is never skipped.
      fun from(to: Int, new: Int, old: Int) = if (new <= 1) 0 else Math.round(to * (old - 1).toDouble() / (new - 1)).toInt()
      // What was not indoors before is not indoors now
      val indoors = IntOpenHashSet(places).apply { for (place in inside) add(place) }
      val left = { x: Int, y: Int, z: Int -> pack(from(x, w, width), from(y, h, height), from(z, l, length)) !in indoors }
      if (f >= 1) {
        // Bigger: each new place looks back at the block it comes from, so there are no holes.
        build(w, h, l, Int2ObjectOpenHashMap(), left) { x, y, z -> grid.get(pack(from(x, w, width), from(y, h, height), from(z, l, length))) }
      } else {
        // Smaller: each block goes to its new place, so thin parts (a stem, a fence) are never lost between two samples.
        val target = Int2ObjectOpenHashMap<BlockState>(size)
        for (i in 0 until size) {
          val key = pack(from(x(i), width, w), from(y(i), height, h), from(z(i), length, l))
          val there = target.get(key)
          if (there == null || !holds(there) && holds(states[i])) target.put(key, states[i])
        }
        build(w, h, l, Int2ObjectOpenHashMap(), left) { x, y, z -> target.get(pack(x, y, z)) }
      }
    }
  }

  /** Made once for each side, and shared by all the threads: a model never changes. */
  fun turn(rotation: Rotation, mirror: Boolean): StructureModel {
    if (rotation == Rotation.NONE && !mirror) return this
    val slot = rotation.ordinal * 2 + if (mirror) 1 else 0
    turned[slot]?.let { return it }
    val made = make(rotation, mirror)
    return if (turned.compareAndSet(slot, null, made)) made else turned[slot]
  }

  /** The same without its jigsaw blocks: each one is a door, and what the block says becomes of it is there instead. */
  fun withoutJigsaws(handle: WorldHandle): Pair<StructureModel, List<Door>> {
    val jigsaws = tagged.filter { state(it).game().block is net.minecraft.world.level.block.JigsawBlock }
    if (jigsaws.isEmpty()) return this to emptyList()
    val changed = states.copyOf()
    val left = Int2ObjectOpenHashMap(data)
    val doors = ObjectArrayList<Door>()
    for (i in jigsaws) {
      val tag = left.remove(pack(x(i), y(i), z(i)))
      val front = net.minecraft.world.level.block.JigsawBlock.getFrontFacing(state(i).game())
      val name = tag.getStringOr("name", "minecraft:empty")
      val target = tag.getStringOr("target", "minecraft:empty")
      if (name != "minecraft:empty" || target != "minecraft:empty") {
        doors += Door(x(i), y(i), z(i), Side.valueOf(front.name), name.substringAfter(':'), target.substringAfter(':'))
      }
      changed[i] = handle.createBlockState(tag.getStringOr("final_state", "minecraft:air"))
    }
    return StructureModel(width, height, length, places, changed, sources, inside, left) to doors
  }

  /** Where a column of this model is after a [turn]. */
  fun turned(x: Int, z: Int, rotation: Rotation, mirror: Boolean) = turned(x, z, width, length, rotation, mirror)

  private fun make(rotation: Rotation, mirror: Boolean): StructureModel {
    val swap = rotation == Rotation.CW_90 || rotation == Rotation.CCW_90
    fun move(place: Int): Int = turned(place and 1023, place shr 10 and 1023, width, length, rotation, mirror).let { (x, z) -> pack(x, place shr 20, z) }

    val changed = Reference2ObjectOpenHashMap<BlockState, BlockState>()
    val turned = Array(size) { i ->
      changed.getOrPut(states[i]) {
        // Some blocks of Paper read its config to mirror (not there outside a server): those stay as they are.
        val state = if (mirror) runCatching { states[i].game().mirror(net.minecraft.world.level.block.Mirror.FRONT_BACK).terra() }.getOrDefault(states[i]) else states[i]
        runCatching { state.rotateCopy(rotation) }.getOrDefault(state)
      }
    }
    val moved = Int2ObjectOpenHashMap<CompoundTag>(data.size)
    for (entry in data.int2ObjectEntrySet()) moved.put(move(entry.intKey), entry.value)
    return StructureModel(if (swap) length else width, height, if (swap) width else length,
      IntArray(size) { move(places[it]) }, turned, sources, IntArray(inside.size) { move(inside[it]) }, moved)
  }

  companion object {
    private val SIDES_AND_DOWN = intArrayOf(1, -1, 1 shl 10, -(1 shl 10), -(1 shl 20))
    /** Where water comes in from: the sides and above. */
    private val OPENINGS = intArrayOf(1, -1, 1 shl 10, -(1 shl 10), 1 shl 20)

    /** Where a column of something this wide and long is after it is mirrored and then turned. */
    fun turned(x: Int, z: Int, width: Int, length: Int, rotation: Rotation, mirror: Boolean): Pair<Int, Int> {
      val side = if (mirror) width - 1 - x else x
      return when (rotation) {
        Rotation.CW_90 -> length - 1 - z to side
        Rotation.CCW_90 -> z to width - 1 - side
        Rotation.CW_180 -> width - 1 - side to length - 1 - z
        else -> side to z
      }
    }

    /** Made by a rule and not read from a file. The blocks go from the bottom up. */
    fun of(width: Int, height: Int, length: Int, below: Int, places: IntArray, states: Array<BlockState>) =
      StructureModel(width, height, length, places, states, places, IntArray(0), Int2ObjectOpenHashMap(), below)

    fun pack(x: Int, y: Int, z: Int) = x or (z shl 10) or (y shl 20)

    fun isWood(state: BlockState) = state.game().`is`(net.minecraft.tags.BlockTags.LOGS)

    fun isLeaf(state: BlockState) = state.game().`is`(net.minecraft.tags.BlockTags.LEAVES)

    /** A whole block that can be under a wall. Not leaves, fences, lanterns or carpets. */
    fun holds(state: BlockState): Boolean = state.game().let { it.canOcclude() && it.isSolidRender && !it.`is`(net.minecraft.tags.BlockTags.LEAVES) }

    /** Reads Sponge schematics (versions 1 to 3, of WorldEdit) and structures of the game (.nbt). */
    fun read(stream: InputStream, handle: WorldHandle, ignored: (BlockState) -> Boolean): StructureModel {
      val input = BufferedInputStream(stream)
      input.mark(2)
      val zipped = input.read() == 0x1F && input.read() == 0x8B
      input.reset()
      val root = NbtIo.read(DataInputStream(BufferedInputStream(if (zipped) GZIPInputStream(input) else input)), NbtAccounter.unlimitedHeap())
      val tag = root.getCompound("Schematic").orElse(root)
      return if (tag.contains("size") && tag.contains("blocks")) vanilla(tag, handle, ignored) else sponge(tag, handle, ignored)
    }

    private fun sponge(tag: CompoundTag, handle: WorldHandle, ignored: (BlockState) -> Boolean): StructureModel {
      val width = tag.getShortOr("Width", 0).toInt() and 0xFFFF
      val height = tag.getShortOr("Height", 0).toInt() and 0xFFFF
      val length = tag.getShortOr("Length", 0).toInt() and 0xFFFF
      check(width, height, length)
      val blocks = tag.getCompound("Blocks").orElse(tag) // version 3 has them apart
      val names = blocks.getCompound("Palette").orElseThrow { IOException("the schematic has no Palette: save it again with WorldEdit, as a Sponge schematic") }
      val bytes = blocks.getByteArray("Data").or { blocks.getByteArray("BlockData") }.orElseThrow { IOException("the schematic has no blocks") }
      val version = tag.getIntOr("DataVersion", 0)

      val palette = arrayOfNulls<BlockState>(names.keySet().maxOf { names.getIntOr(it, 0) } + 1)
      for (name in names.keySet()) palette[names.getIntOr(name, 0)] = state(name, version, handle)?.takeUnless(ignored)

      val void = names.keySet().filter { it.endsWith("structure_void") }.mapTo(ObjectOpenHashSet()) { names.getIntOr(it, 0) }
      val left = java.util.BitSet()
      val grid = arrayOfNulls<BlockState>(width * height * length)
      var at = 0
      for (i in grid.indices) {
        var value = 0
        var shift = 0
        do {
          val byte = bytes[at++].toInt()
          value = value or (byte and 127 shl shift)
          shift += 7
        } while (byte and 128 != 0)
        grid[i] = palette[value]
        if (value in void) left.set(i)
      }

      val data = Int2ObjectOpenHashMap<CompoundTag>()
      for (key in listOf("BlockEntities", "TileEntities")) for (entry in blocks.getList(key).orElse(ListTag())) {
        val entity = (entry as? CompoundTag) ?: continue
        val pos = entity.getIntArray("Pos").orElse(null) ?: continue
        val id = entity.getStringOr("Id", entity.getStringOr("id", ""))
        val own = entity.getCompound("Data").orElseGet { entity.copy().apply { remove("Pos"); remove("Id") } }.copy()
        // Beds and the like have a block entity with nothing in it: the game makes it alone.
        if (own.keySet().none { it != "id" && it != "Id" }) continue
        if (id.isNotEmpty() && pos.size == 3) data.put(pack(pos[0], pos[1], pos[2]), upgrade(own.apply { putString("id", id) }, version))
      }
      return build(width, height, length, data, { x, y, z -> left[(y * length + z) * width + x] }) { x, y, z -> grid[(y * length + z) * width + x] }
    }

    private fun vanilla(tag: CompoundTag, handle: WorldHandle, ignored: (BlockState) -> Boolean): StructureModel {
      val size = tag.getList("size").orElseThrow()
      val (width, height, length) = List(3) { size.getIntOr(it, 0) }
      check(width, height, length)
      val version = tag.getIntOr("DataVersion", 0)
      val names = tag.getList("palette").or { tag.getList("palettes").flatMap { it.getList(0) } }.orElseThrow { IOException("the structure has no palette") }
      val palette = names.map { state(text(it as CompoundTag), version, handle)?.takeUnless(ignored) }
      val grid = arrayOfNulls<BlockState>(width * height * length)
      val left = java.util.BitSet().apply { set(0, grid.size) } // the game does not write the structure voids
      val data = Int2ObjectOpenHashMap<CompoundTag>()
      for (entry in tag.getList("blocks").orElseThrow()) {
        val block = entry as CompoundTag
        val pos = block.getList("pos").orElseThrow()
        val (x, y, z) = List(3) { pos.getIntOr(it, 0) }
        grid[(y * length + z) * width + x] = palette[block.getIntOr("state", 0)]
        left.clear((y * length + z) * width + x)
        block.getCompound("nbt").filter { nbt -> nbt.keySet().any { it != "id" } }.ifPresent { data.put(pack(x, y, z), upgrade(it.copy(), version)) }
      }
      return build(width, height, length, data, { x, y, z -> left[(y * length + z) * width + x] }) { x, y, z -> grid[(y * length + z) * width + x] }
    }

    private fun check(width: Int, height: Int, length: Int) {
      if (width !in 1..1023 || length !in 1..1023 || height !in 1..2047) throw IOException("the structure is ${width}x${height}x$length blocks: the limit is 1023x2047x1023")
    }

    /** Names change between versions of the game (chain is iron_chain now): the game knows how. */
    private fun state(name: String, version: Int, handle: WorldHandle): BlockState? {
      val current = SharedConstants.getCurrentVersion().dataVersion().version()
      // Most names stay the same: the game is only asked about the ones it does not know anymore.
      val direct = runCatching { handle.createBlockState(name) }.getOrNull()
      if (direct != null || version !in 1..<current) return direct ?: handle.createBlockState(name)
      val tag = CompoundTag()
      tag.putString("Name", name.substringBefore('['))
      if ('[' in name) tag.put("Properties", CompoundTag().apply {
        for (pair in name.substringAfter('[').substringBefore(']').split(',')) putString(pair.substringBefore('=').trim(), pair.substringAfter('=').trim())
      })
      val fixed = runCatching { DataFixers.getDataFixer().update(References.BLOCK_STATE, Dynamic(NbtOps.INSTANCE, tag as Tag), version, current).value as CompoundTag }.getOrNull()
        ?.takeIf { it.contains("Name") } ?: tag
      return handle.createBlockState(text(fixed))
    }

    private fun text(tag: CompoundTag): String {
      val properties = tag.getCompound("Properties").orElse(null)
      val name = tag.getStringOr("Name", "minecraft:air")
      return if (properties == null || properties.isEmpty) name else name + properties.keySet().joinToString(",", "[", "]") { "$it=${properties.getStringOr(it, "")}" }
    }

    private fun upgrade(tag: CompoundTag, version: Int): CompoundTag {
      val current = SharedConstants.getCurrentVersion().dataVersion().version()
      if (version !in 1..<current) return tag
      return runCatching { DataFixers.getDataFixer().update(References.BLOCK_ENTITY, Dynamic(NbtOps.INSTANCE, tag as Tag), version, current).value as CompoundTag }.getOrDefault(tag)
    }

    /** @param left the structure voids: what is there in the world stays, also indoors */
    private fun build(width: Int, height: Int, length: Int, data: Int2ObjectMap<CompoundTag>, left: (Int, Int, Int) -> Boolean, block: (Int, Int, Int) -> BlockState?): StructureModel {
      val places = IntArrayList()
      val states = ObjectArrayList<BlockState>()
      for (y in 0 until height) for (z in 0 until length) for (x in 0 until width) {
        val state = block(x, y, z) ?: continue
        places.add(pack(x, y, z))
        states.add(state)
      }

      val filled = IntOpenHashSet(places)
      val inside = IntArrayList()
      // A roof above, a floor or ground below, and walls on three sides or more: that is indoors.
      val highest = IntArray(width * length) { -1 }
      for (i in 0 until places.size) places.getInt(i).let { highest[(it shr 10 and 1023) * width + (it and 1023)] = it shr 20 }
      for (y in 0 until height) for (z in 0 until length) for (x in 0 until width) {
        if (highest[z * width + x] <= y || filled.contains(pack(x, y, z)) || left(x, y, z)) continue
        var walls = 0
        if ((x - 1 downTo 0).any { filled.contains(pack(it, y, z)) }) walls++
        if ((x + 1 until width).any { filled.contains(pack(it, y, z)) }) walls++
        if ((z - 1 downTo 0).any { filled.contains(pack(x, y, it)) }) walls++
        if ((z + 1 until length).any { filled.contains(pack(x, y, it)) }) walls++
        if (walls >= 3) inside.add(pack(x, y, z))
      }
      return StructureModel(width, height, length, places.toIntArray(), states.toTypedArray(), places.toIntArray(), inside.toIntArray(), data)
    }
  }
}
