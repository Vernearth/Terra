package com.dfsek.terra.bukkit.structure

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap
import net.minecraft.SharedConstants
import net.minecraft.core.BlockPos
import net.minecraft.nbt.*
import net.minecraft.world.level.block.Block
import org.bukkit.World
import org.bukkit.craftbukkit.CraftWorld
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.LongAdder

/** Changes to one placement, for /structures tune: the structure is placed again with them. */
class Tuning(val foundation: StructureFoundation? = null, val aging: Aging? = null, val sink: Int? = null, val ruin: Ruin? = null) {
  companion object {
    /** Set only around a placement made by a command. */
    @JvmField
    val NOW = ThreadLocal<Tuning?>()
  }
}

/** How often each structure is placed, to set rarities with numbers: /structures stats. */
object StructureStats {
  val chunks = LongAdder()
  val placed = ConcurrentHashMap<String, LongAdder>()
  val missed = ConcurrentHashMap<String, LongAdder>()
  val since = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis())

  fun placed(id: String) = placed.computeIfAbsent(id) { LongAdder() }.increment()
  fun missed(id: String) = missed.computeIfAbsent(id) { LongAdder() }.increment()

  fun reset() {
    chunks.reset()
    placed.clear()
    missed.clear()
    since.set(System.currentTimeMillis())
  }

  /** Lines for the chat, the most common first. */
  fun report(limit: Int): List<String> {
    val n = chunks.sum().coerceAtLeast(1)
    val minutes = (System.currentTimeMillis() - since.get()) / 60000
    val ids = (placed.keys + missed.keys).sortedByDescending { placed[it]?.sum() ?: 0 }
    val lines = mutableListOf("${chunks.sum()} new chunks in $minutes min, ${ids.size} structures")
    for (id in ids.take(limit)) {
      val p = placed[id]?.sum() ?: 0
      val m = missed[id]?.sum() ?: 0
      val per = p * 1000.0 / n
      lines += "%-32s %6d  %7.2f / 1000 chunks%s".format(id, p, per, if (m > 0) "  ($m did not fit)" else "")
    }
    return lines
  }
}

/** Saves a box of the world as a structure of a pack: a Sponge schematic (version 3) and its yml. */
object StructureSaver {
  /** Returns the files written. */
  fun save(world: World, a: BlockPos, b: BlockPos, packs: File, packId: String, folder: String, id: String, options: String): List<File> {
    val level = (world as CraftWorld).handle
    val x0 = minOf(a.x, b.x)
    val y0 = minOf(a.y, b.y)
    val z0 = minOf(a.z, b.z)
    val width = maxOf(a.x, b.x) - x0 + 1
    val height = maxOf(a.y, b.y) - y0 + 1
    val length = maxOf(a.z, b.z) - z0 + 1
    require(width <= 1023 && length <= 1023 && height <= 2047) { "the box is ${width}x${height}x$length: the most is 1023x2047x1023" }
    require(width.toLong() * height * length <= 8_000_000) { "the box has more than 8 million blocks" }

    val palette = Object2IntLinkedOpenHashMap<String>()
    val data = java.io.ByteArrayOutputStream()
    val entities = ListTag()
    for (y in 0 until height) for (z in 0 until length) for (x in 0 until width) {
      val pos = BlockPos(x0 + x, y0 + y, z0 + z)
      val state = level.getBlockState(pos)
      // structure_void is "nothing here" in the game's own structures: the place keeps what it has.
      val text = if (state.`is`(net.minecraft.world.level.block.Blocks.STRUCTURE_VOID)) "minecraft:air" else state.toString().let(::stateText)
      var n = palette.getOrPut(text) { palette.size }
      while (n and 0x7F.inv() != 0) {
        data.write(n and 0x7F or 0x80)
        n = n ushr 7
      }
      data.write(n)
      level.getBlockEntity(pos)?.let { entity ->
        val tag = entity.saveWithFullMetadata(level.registryAccess())
        val out = CompoundTag()
        out.putIntArray("Pos", intArrayOf(x, y, z))
        out.putString("Id", tag.getStringOr("id", ""))
        listOf("x", "y", "z", "id").forEach(tag::remove)
        out.put("Data", tag)
        entities.add(out)
      }
    }
    val blocks = CompoundTag()
    blocks.put("Palette", CompoundTag().apply { palette.forEach { (k, v) -> putInt(k, v) } })
    blocks.putByteArray("Data", data.toByteArray())
    blocks.put("BlockEntities", entities)
    val schematic = CompoundTag()
    schematic.putInt("Version", 3)
    schematic.putInt("DataVersion", SharedConstants.getCurrentVersion().dataVersion().version())
    schematic.putShort("Width", width.toShort())
    schematic.putShort("Height", height.toShort())
    schematic.putShort("Length", length.toShort())
    schematic.putIntArray("Offset", intArrayOf(0, 0, 0))
    schematic.put("Blocks", blocks)
    val root = CompoundTag()
    root.put("Schematic", schematic)

    val pack = findPack(packs, packId) ?: error("no folder in ${packs.name} has a pack.yml with id $packId")
    val dir = File(pack, folder).apply { mkdirs() }
    val name = id.lowercase()
    val file = File(dir, "$name.structure")
    NbtIo.writeCompressed(root, file.toPath())
    val yml = File(dir, "${name}_structure.yml")
    yml.writeText("id: ${id.uppercase()}\ntype: BETTER_STRUCTURE\nfolder: ${folder.replace('\\', '/')}\n$options\n")
    return listOf(file, yml)
  }

  /** "Block{minecraft:oak_stairs}[facing=north,...]" -> "minecraft:oak_stairs[facing=north,...]" */
  private fun stateText(text: String): String = text.removePrefix("Block{").replaceFirst("}", "")

  fun findPack(packs: File, id: String): File? = packs.listFiles()?.firstOrNull { folder ->
    val yml = File(folder, "pack.yml")
    yml.isFile && yml.readLines().any { it.trim().removePrefix("id:").trim().trim('"', '\'').equals(id, true) && it.trim().startsWith("id:") }
  }
}
