package com.dfsek.terra.bukkit.command

import com.dfsek.terra.api.*
import com.dfsek.terra.api.structure.*
import com.dfsek.terra.api.util.*
import com.dfsek.terra.bukkit.world.*
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap
import java.util.*
import kotlin.jvm.optionals.*

/**
 * Command to list all installed structures.
 */
fun structureCommand(platform: Platform) {
  ComplexCommand("structures", permission = "terra.structures") {
    sub("view") {
      val adapted = BukkitAdapter.adapt(player)
      val pack = adapted.world().pack
      val registry = pack.getRegistry(Structure::class.java)
      for (key in registry.keys()) {
        msg("<#F1194E>- ${key.id}")
      }
    }

    complex("place") {
      registerArgument("structure", StructureCompleter, true)
      registerArgument("seed", required = false)
      performs {
        val adapted = BukkitAdapter.adapt(player)
        val structure = adapted.world().pack.getRegistry(Structure::class.java).getByID(string("structure")).getOrNull()
          ?: fail("<#F1194E>No structure with that id in the pack of this world. /structures view lists them.")
        val seed = optionalLong("seed") ?: randomLong()
        val pos = adapted.position().toInt()
        val snapshot = Snapshot.take(player.world, pos.x, pos.y, pos.z, structure)
        val placed = structure.generate(pos.x, pos.y, pos.z, adapted.world(), Random(seed), Rotation.NONE, pos.x shr 4, pos.z shr 4)
        if (!placed) {
          fail("<#F1194E>The structure did not fit here (its place: options). Try another spot.")
        }
        Snapshot.keep(player.uniqueId, snapshot)
        Tuner.last[player.uniqueId] = Tuner.Last(string("structure"), pos.x, pos.y, pos.z, seed, null)
        msg("<#F1194E>Placed ${string("structure")} with seed $seed. <gray>/structures undo puts the area back.")
        Tuner.buttons(this)
      }
    }

    // Place the last structure again, with another foundation, age, sink or as a ruin: the buttons after place.
    complex("tune") {
      registerArgument("foundation", com.dfsek.terra.bukkit.structure.StructureFoundation.Type::class, false)
      registerArgument("width", required = false)
      registerArgument("depth", required = false)
      registerArgument("age", required = false)
      registerArgument("sink", required = false)
      registerArgument("ruin", required = false)
      registerArgument("reset", required = false)
      performs {
        val last = Tuner.last[player.uniqueId] ?: fail("<#F1194E>Place a structure first: /structures place -structure <id>")
        val before = if (optionalString("reset") != null) null else last.tuning
        val type = optionalEnum<com.dfsek.terra.bukkit.structure.StructureFoundation.Type>("foundation")
        val width = optionalString("width")?.toIntOrNull()
        val depth = optionalString("depth")?.toIntOrNull()
        val foundation = if (type != null || width != null || depth != null) {
          val t = type ?: before?.foundation?.type ?: com.dfsek.terra.bukkit.structure.StructureFoundation.Type.PILLAR
          com.dfsek.terra.bukkit.structure.StructureFoundation(t, emptyList(), depth ?: t.depth, width ?: t.width, t.rough, 6, 0..0, 0..0, true)
        } else before?.foundation
        val age = optionalString("age")?.toDoubleOrNull()?.coerceIn(0.0, 1.0)
        val aging = if (age != null) (if (age > 0) com.dfsek.terra.bukkit.structure.Aging(age, true, true, true, age > 0.5, age * 0.15) else null) else before?.aging
        val sink = optionalString("sink")?.toIntOrNull() ?: before?.sink
        val ruinAmount = optionalString("ruin")?.toDoubleOrNull()
        val ruin = if (ruinAmount != null) (if (ruinAmount > 0) com.dfsek.terra.bukkit.structure.Ruin(1.0, ruinAmount.coerceIn(0.0, 1.0)) else null) else before?.ruin
        val tuning = com.dfsek.terra.bukkit.structure.Tuning(foundation, aging, sink, ruin)

        Snapshot.last(player.uniqueId)?.restore()
        val adapted = BukkitAdapter.adapt(player)
        val structure = adapted.world().pack.getRegistry(Structure::class.java).getByID(last.id).getOrNull() ?: fail("<#F1194E>${last.id} is gone from the pack")
        val snapshot = Snapshot.take(player.world, last.x, last.y, last.z, structure)
        com.dfsek.terra.bukkit.structure.Tuning.NOW.set(tuning)
        try {
          structure.generate(last.x, last.y, last.z, adapted.world(), Random(last.seed), Rotation.NONE, last.x shr 4, last.z shr 4)
        } finally {
          com.dfsek.terra.bukkit.structure.Tuning.NOW.remove()
        }
        Snapshot.keep(player.uniqueId, snapshot)
        Tuner.last[player.uniqueId] = last.copy(tuning = tuning)
        msg("<#F1194E>${last.id}: " + Tuner.describe(tuning) + " <gray>(to keep it, write this in its yml)")
        Tuner.buttons(this)
      }
    }

    sub("pos1") {
      val block = player.getTargetBlockExact(10) ?: player.location.block
      Tuner.corners.getOrPut(player.uniqueId) { arrayOfNulls(2) }[0] = net.minecraft.core.BlockPos(block.x, block.y, block.z)
      msg("<#F1194E>First corner: ${block.x} ${block.y} ${block.z}")
    }

    sub("pos2") {
      val block = player.getTargetBlockExact(10) ?: player.location.block
      Tuner.corners.getOrPut(player.uniqueId) { arrayOfNulls(2) }[1] = net.minecraft.core.BlockPos(block.x, block.y, block.z)
      msg("<#F1194E>Second corner: ${block.x} ${block.y} ${block.z}")
    }

    // Save the box between pos1 and pos2 into the pack of this world, as a BETTER_STRUCTURE ready to use.
    complex("save") {
      registerArgument("id", required = true)
      registerArgument("folder", required = false)
      registerArgument("foundation", com.dfsek.terra.bukkit.structure.StructureFoundation.Type::class, false)
      performs {
        val box = Tuner.corners[player.uniqueId]
        val a = box?.get(0) ?: fail("<#F1194E>Mark the corners first: /structures pos1 and /structures pos2 (looking at a block)")
        val b = box[1] ?: fail("<#F1194E>Mark the second corner: /structures pos2")
        val adapted = BukkitAdapter.adapt(player)
        val pack = adapted.world().pack
        val id = string("id").uppercase().replace(Regex("[^A-Z0-9_]"), "_")
        val folder = optionalString("folder") ?: "better-structures/saved"
        val foundation = optionalEnum<com.dfsek.terra.bukkit.structure.StructureFoundation.Type>("foundation") ?: com.dfsek.terra.bukkit.structure.StructureFoundation.Type.PILLAR
        val files = try {
          com.dfsek.terra.bukkit.structure.StructureSaver.save(player.world, a, b, java.io.File(platform.dataFolder, "packs"), pack.getID(), folder, id,
            "foundation: $foundation\nrotation: true\nvary: { mirror: true }")
        } catch (e: Exception) {
          fail("<#F1194E>Could not save: ${e.message}")
        }
        msg("<#F1194E>Saved $id: ${files.joinToString { it.name }} in $folder. <gray>/packs reload, then /structures place -structure $id")
      }
    }

    // The structures the server remembers around the player: what they are, and what happened to them.
    complex("near") {
      registerArgument("distance", required = false)
      performs {
        val distance = (optionalString("distance")?.toIntOrNull() ?: 200).coerceIn(1, 2000)
        val near = com.dfsek.terra.bukkit.memory.StructureMemory.nearest(player.location, distance)
        if (near.isEmpty()) fail("<#F1194E>No structure that is remembered in $distance blocks. <gray>Only the ones with memory: are.")
        for (record in near.take(12)) {
          val name = com.dfsek.terra.bukkit.memory.StructureMemory.structure(player.world, record)?.memory?.name ?: "gone from the pack"
          val away = kotlin.math.hypot(record.x - player.x, record.z - player.z).toInt()
          val waiting = if (record.missing.isEmpty()) "" else "<br><#FF3B5C>${record.missing.size} chunks still wait for their part"
          msg("<click:suggest_command:'/tp ${record.x} ${record.y} ${record.z}'><hover:show_text:'<#F1194E>${record.id}<br><gray>Found by ${record.found.size}<br>Containers opened: ${record.filled.size}$waiting'>" +
            "<#F1194E>$name <gray>${record.x} ${record.y} ${record.z} <dark_gray>($away blocks)</hover></click>")
        }
        if (near.size > 12) msg("<gray>and ${near.size - 12} more")
      }
    }

    sub("stats") {
      for (line in com.dfsek.terra.bukkit.structure.StructureStats.report(30)) msg("<gray>$line")
      msg("<gray>/structures statsreset starts counting again")
    }

    sub("statsreset") {
      com.dfsek.terra.bukkit.structure.StructureStats.reset()
      msg("<#F1194E>Counting again from now. Explore or pregenerate, then /structures stats.")
    }

    sub("undo") {
      val snapshot = Snapshot.last(player.uniqueId) ?: fail("<#F1194E>Nothing to undo: only what /structures place did can be undone.")
      msg("<#F1194E>Put back ${snapshot.restore()} blocks.")
    }

    complex("generate") {
      registerArgument("structure", StructureCompleter, true)
      registerArgument("seed", required = false)
      registerArgument("rotation", Rotation::class, false)
      performs {
        val structureId = string("structure")
        val adapted = BukkitAdapter.adapt(player)
        val pack = adapted.world().pack
        val registry = pack.getRegistry(Structure::class.java)
        val structure = registry.getByID(structureId).getOrNull() ?: fail("<#F1194E>Structure not found")
        val seed = optionalLong("seed") ?: randomLong()
        val rotation = optionalEnum<Rotation>("rotation") ?: Rotation.NONE
        val pos = adapted.position().toInt()
        val chunkX = pos.x shr 4
        val chunkZ = pos.z shr 4
        structure.generate(pos.x, pos.y, pos.z, adapted.world(), Random(seed), rotation, chunkX, chunkZ)
        msg("<#F1194E>Structure generated successfully")
      }
    }
  }
}

/**
 * Completer for structure names.
 */
object StructureCompleter : Completer {
  override fun suggest(context: Context, lastWord: String): List<String> {
    val adapted = BukkitAdapter.adapt(context.player)
    val pack = adapted.world().pack
    val registry = pack.getRegistry(Structure::class.java)
    return registry.keys().map { it.id }
  }
}

/**
 * The blocks of an area before a structure was placed in it, to put them back. Taken whole, then [settle] keeps only the
 * blocks the structure changed: a large area costs memory only for a moment. Chests, signs and other block entities
 * keep what they had.
 */
class Snapshot(private val world: org.bukkit.World, private val x: Int, private val y: Int, private val z: Int,
               private val width: Int, private var blocks: Array<org.bukkit.block.data.BlockData>?,
               private val entities: Int2ObjectOpenHashMap<org.bukkit.block.BlockState>) {
  private val taken = System.currentTimeMillis()
  private var changed: IntArray = IntArray(0)
  private var before: Array<org.bukkit.block.data.BlockData> = emptyArray()

  private fun at(i: Int) = world.getBlockAt(x + i % width, y + i / (width * width), z + i / width % width)

  /** After the placement: keeps the blocks that changed and lets the rest go. */
  fun settle() {
    val all = blocks ?: return
    val kept = it.unimi.dsi.fastutil.ints.IntArrayList()
    for (i in all.indices) if (at(i).blockData != all[i] || i in entities) kept.add(i)
    changed = kept.toIntArray()
    before = Array(changed.size) { all[changed[it]] }
    entities.keys.retainAll(changed.toSet())
    blocks = null
  }

  fun restore(): Int {
    settle()
    // What was placed is not there any more: nobody has to remember it
    val book = com.dfsek.terra.bukkit.memory.StructureMemory.book(world)
    val middle = width / 2
    for (record in book.around(x + middle, z + middle, middle)) if (record.since >= taken) book.remove(record)
    var n = 0
    for ((k, i) in changed.withIndex()) {
      val block = at(i)
      if (block.blockData != before[k]) {
        block.setBlockData(before[k], false)
        n++
      }
      entities[i]?.update(true, false)
    }
    return n
  }

  companion object {
    private val kept = Object2ObjectOpenHashMap<UUID, kotlin.collections.ArrayDeque<Snapshot>>()

    fun take(world: org.bukkit.World, x: Int, y: Int, z: Int, structure: Structure): Snapshot {
      val model = (structure as? com.dfsek.terra.bukkit.structure.BetterStructure)?.model
      // The structure, its foundation and what is around it: the size of the largest foundation.
      val reach = (((structure as? com.dfsek.terra.bukkit.structure.Assembly)?.let { it.reach * 2 } ?: model?.let { maxOf(it.width, it.length) } ?: 32) / 2 + 24).coerceAtMost(96)
      val bottom = maxOf(world.minHeight, y - 48)
      val top = minOf(world.maxHeight, y + (model?.height ?: 32) + 24)
      val width = reach * 2 + 1
      val height = top - bottom
      val entities = Int2ObjectOpenHashMap<org.bukkit.block.BlockState>()
      val level = (world as org.bukkit.craftbukkit.CraftWorld).handle
      val pos = net.minecraft.core.BlockPos.MutableBlockPos()
      val blocks = Array(width * width * height) { i ->
        val bx = x - reach + i % width
        val by = bottom + i / (width * width)
        val bz = z - reach + i / width % width
        val block = world.getBlockAt(bx, by, bz)
        // Only blocks with a block entity (chests, signs) need their state copied: asked to the game, which is cheap.
        if (level.getBlockEntity(pos.set(bx, by, bz)) != null) entities[i] = block.state
        block.blockData
      }
      return Snapshot(world, x - reach, bottom, z - reach, width, blocks, entities)
    }

    fun keep(player: UUID, snapshot: Snapshot) {
      snapshot.settle()
      val list = kept.getOrPut(player) { kotlin.collections.ArrayDeque() }
      list.addLast(snapshot)
      while (list.size > 5) list.removeFirst()
    }

    fun last(player: UUID): Snapshot? = kept[player]?.removeLastOrNull()
  }
}

/** What /structures tune needs to place the last structure again. */
object Tuner {
  data class Last(val id: String, val x: Int, val y: Int, val z: Int, val seed: Long, val tuning: com.dfsek.terra.bukkit.structure.Tuning?)

  val last = Object2ObjectOpenHashMap<UUID, Last>()
  val corners = Object2ObjectOpenHashMap<UUID, Array<net.minecraft.core.BlockPos?>>()

  fun describe(t: com.dfsek.terra.bukkit.structure.Tuning): String = listOfNotNull(
    t.foundation?.let { "foundation: ${it.type}" }, t.aging?.let { "age: on" }, t.sink?.let { "sink: $it" }, t.ruin?.let { "ruin: on" }
  ).joinToString(", ").ifEmpty { "as in its yml" }

  /** Buttons in the chat: each places it again with one change. */
  fun buttons(context: Context) {
    fun b(label: String, args: String) = "<click:run_command:'/structures tune $args'><hover:show_text:'$args'><#F1194E>[$label]</#F1194E></hover></click>"
    context.msg("<gray>Foundation " + listOf("NONE", "PILLAR", "TREE", "HOUSE", "STILTS", "BLEND", "PLATFORM", "RUINS", "BURIED", "FLOATING").joinToString(" ") { b(it.lowercase(), "-foundation $it") })
    context.msg("<gray>Width " + b("1", "-width 1") + b("3", "-width 3") + b("6", "-width 6") + "  Sink " + b("-2", "-sink -2") + b("0", "-sink 0") + b("+2", "-sink 2"))
    context.msg("<gray>Age " + b("none", "-age 0") + b("some", "-age 0.4") + b("a lot", "-age 0.8") + "  Ruin " + b("off", "-ruin 0") + b("half", "-ruin 0.5") + b("all", "-ruin 0.9") + "  " + b("as in yml", "-reset yes"))
  }
}
