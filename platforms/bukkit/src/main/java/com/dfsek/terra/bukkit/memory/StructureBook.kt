package com.dfsek.terra.bukkit.memory

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import it.unimi.dsi.fastutil.longs.LongOpenHashSet
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** The blocks from the first to the last corner, both included. */
data class Box(val minX: Int, val minY: Int, val minZ: Int, val maxX: Int, val maxY: Int, val maxZ: Int) {
  fun has(x: Int, y: Int, z: Int, margin: Int = 0) =
    x >= minX - margin && x <= maxX + margin && y >= minY - margin && y <= maxY + margin && z >= minZ - margin && z <= maxZ + margin

  fun and(other: Box) = Box(minOf(minX, other.minX), minOf(minY, other.minY), minOf(minZ, other.minZ), maxOf(maxX, other.maxX), maxOf(maxY, other.maxY), maxOf(maxZ, other.maxZ))

  /** Whether it has a column in a chunk. */
  fun touches(chunk: Long): Boolean {
    val x = chunk.toInt() shl 4
    val z = (chunk shr 32).toInt() shl 4
    return minX <= x + 15 && maxX >= x && minZ <= z + 15 && maxZ >= z
  }
}

/**
 * A structure that stands in a world, and what happened to it.
 *
 * @property seed with it and the place, the structure can tell again where each of its blocks is
 * @property boxes one for the whole, or one for each of its pieces
 * @property since when it was made
 */
class StructureRecord(val id: String, val x: Int, val y: Int, val z: Int, val seed: Long, val boxes: List<Box>, val since: Long = System.currentTimeMillis()) {
  val box = boxes.reduce(Box::and)

  /** Two structures with the same id never stand in the same block. */
  val key = "$id,$x,$y,$z"

  /** The players who already found it. */
  val found: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

  /** When each container got its loot for the last time, by its place. */
  val filled = ConcurrentHashMap<Long, Long>()

  /** When its boss died, 0 when it never did. */
  @Volatile
  var bossDied = 0L

  /** The chunks that still have to get their part of it. */
  val missing: MutableSet<Long> = ConcurrentHashMap.newKeySet()

  /** The parts that were placed, in chunks that the server did not save yet. After a crash they are placed again. */
  internal val unsaved: MutableSet<Long> = ConcurrentHashMap.newKeySet()

  /** The same structure, when the world made it again. */
  @Volatile
  internal var again: StructureRecord? = null

  /** What was worked out from the options once: where the containers are, and the boss. */
  @Volatile
  internal var known: Any? = null

  /** What the first placement read of the ground, for the parts that come later. Only until the server stops. */
  @Volatile
  var ground: MutableMap<Long, Int>? = null

  fun has(x: Int, y: Int, z: Int, margin: Int = 0) = box.has(x, y, z, margin) && boxes.any { it.has(x, y, z, margin) }
}

/**
 * The structures of one world, in a folder of small text files, one for each square of 512 blocks. Whatever happens is added to
 * the end of a file at once, so a server that stops all of a sudden loses at most the line it was writing. When a file is read
 * and most of its lines are old news, it is written again with only what counts.
 */
class StructureBook(private val folder: Path, private val problem: (String, Throwable?) -> Unit = { _, _ -> }) {
  private class Page(val file: Path) {
    val records = Object2ObjectLinkedOpenHashMap<String, StructureRecord>()
  }

  private val pages = Long2ObjectOpenHashMap<Page>()
  private val byChunk = Long2ObjectOpenHashMap<ObjectArrayList<StructureRecord>>()
  private val unsaved = ObjectLinkedOpenHashSet<StructureRecord>()

  /** How many structures are known in the pages that were read. */
  val size: Int @Synchronized get() = pages.values.sumOf { it.records.size }

  /** @return false when the same structure was already there: nothing changes */
  @Synchronized
  fun add(record: StructureRecord): Boolean {
    val page = page(record.x shr REGION, record.z shr REGION)
    page.records[record.key]?.let {
      it.again = record
      return false
    }
    write(page, if (record.missing.isEmpty()) start(record) else start(record) + "\n" + missing(record))
    page.records[record.key] = record
    index(record)
    return true
  }

  @Synchronized
  fun remove(record: StructureRecord) {
    val page = page(record.x shr REGION, record.z shr REGION)
    if (page.records.remove(record.key) == null) return
    chunks(record) { byChunk[it]?.remove(record) }
    write(page, "X\t${record.key}")
  }

  /**
   * Its chunk was made again: it is gone, unless the world made the same one there. That one is new, with full chests and a boss,
   * and only who found it stays.
   */
  @Synchronized
  fun renew(record: StructureRecord, since: Long) {
    val again = record.again?.takeIf { it.since >= since }
    if (again == null && record.since >= since) return
    remove(record)
    if (again == null) return
    again.found += record.found
    add(again)
    if (again.found.isNotEmpty()) note(again, "F\t${again.key}\t${again.found.joinToString(",")}")
  }

  /** The structures with a block at a place, or no further than a margin from it. */
  @Synchronized
  fun at(x: Int, y: Int, z: Int, margin: Int = 0): List<StructureRecord> {
    if (margin > 0) return around(x, z, margin).filter { it.has(x, y, z, margin) }
    read(x, z)
    return byChunk[chunk(x shr 4, z shr 4)]?.filter { it.has(x, y, z) } ?: emptyList()
  }

  /** The structures that have a box in a chunk, or still have to put something there. */
  @Synchronized
  fun inChunk(chunkX: Int, chunkZ: Int): List<StructureRecord> {
    read(chunkX shl 4, chunkZ shl 4)
    return byChunk[chunk(chunkX, chunkZ)]?.toList() ?: emptyList()
  }

  /** The structures no further than some blocks to the sides, the nearest one first. */
  @Synchronized
  fun around(x: Int, z: Int, distance: Int): List<StructureRecord> {
    for (px in (x - distance - MOST shr REGION)..(x + distance + MOST shr REGION)) for (pz in (z - distance - MOST shr REGION)..(z + distance + MOST shr REGION)) page(px, pz)
    val found = ObjectLinkedOpenHashSet<StructureRecord>()
    if (distance > 512) pages.values.forEach { page -> found += page.records.values }
    else for (cx in (x - distance shr 4)..(x + distance shr 4)) for (cz in (z - distance shr 4)..(z + distance shr 4)) byChunk[chunk(cx, cz)]?.let { found += it }
    return found.filter { it.box.has(x, it.box.minY, z, distance) }.sortedBy { (it.x - x).toDouble() * (it.x - x) + (it.z - z).toDouble() * (it.z - z) }
  }

  /** @return true the first time */
  fun found(record: StructureRecord, player: UUID): Boolean = record.found.add(player).also { if (it) note(record, "F\t${record.key}\t$player") }

  fun filled(record: StructureRecord, place: Long, time: Long) {
    record.filled[place] = time
    note(record, "C\t${record.key}\t$place\t$time")
  }

  fun bossDied(record: StructureRecord, time: Long) {
    record.bossDied = time
    note(record, "B\t${record.key}\t$time")
  }

  fun placed(record: StructureRecord, chunk: Long) {
    if (record.missing.remove(chunk)) record.unsaved += chunk
    // Only its foundation was there
    synchronized(this) {
      unsaved += record
      if (record.boxes.none { it.touches(chunk) }) byChunk[chunk]?.remove(record)
    }
    if (record.missing.isEmpty()) record.ground = null
  }

  /** The server saves a chunk, or all of them: from now on the parts that were placed there are really there. */
  @Synchronized
  fun saved(chunk: Long? = null) {
    if (unsaved.isEmpty()) return
    for (record in unsaved.toList()) {
      for (part in record.unsaved.toList()) if (chunk == null || part == chunk) {
        record.unsaved -= part
        note(record, "P\t${record.key}\t$part")
      }
      if (record.unsaved.isEmpty()) unsaved -= record
    }
  }

  @Synchronized
  private fun note(record: StructureRecord, line: String) {
    val page = page(record.x shr REGION, record.z shr REGION)
    if (page.records[record.key] === record) write(page, line)
  }

  private fun read(x: Int, z: Int) {
    for (px in (x - MOST shr REGION)..(x + MOST shr REGION)) for (pz in (z - MOST shr REGION)..(z + MOST shr REGION)) page(px, pz)
  }

  private fun page(x: Int, z: Int): Page = pages.getOrPut(chunk(x, z)) { Page(folder.resolve("s.$x.$z.txt")).also(::load) }

  private fun load(page: Page) {
    if (!Files.exists(page.file)) return
    val lines = try {
      Files.readString(page.file, StandardCharsets.UTF_8).split('\n').filter { it.isNotBlank() }
    } catch (e: IOException) {
      problem("Could not read ${page.file}", e)
      return
    }
    var bad = 0
    for (line in lines) try {
      understand(page, line.trimEnd('\r').split('\t'))
    } catch (_: RuntimeException) {
      bad++
    }
    if (bad > 0) problem("$bad lines of ${page.file} make no sense and were left out", null)
    page.records.values.forEach(::index)
    if (lines.size > page.records.values.sumOf { news(it).size } * 2 + 16) rewrite(page)
  }

  private fun understand(page: Page, parts: List<String>) {
    if (parts[0] == "S") {
      val boxes = parts[7].split(';').map { box -> box.split(',').map(String::toInt).let { Box(it[0], it[1], it[2], it[3], it[4], it[5]) } }
      val record = StructureRecord(parts[1], parts[2].toInt(), parts[3].toInt(), parts[4].toInt(), parts[5].toLong(), boxes, parts[6].toLong())
      page.records[record.key] = record
      return
    }
    val record = page.records[parts[1]] ?: return
    when (parts[0]) {
      "F" -> parts[2].split(',').forEach { record.found += UUID.fromString(it) }
      "C" -> record.filled[parts[2].toLong()] = parts[3].toLong()
      "B" -> record.bossDied = parts[2].toLong()
      "M" -> parts[2].split(',').forEach { record.missing += it.toLong() }
      "P" -> record.missing -= parts[2].toLong()
      "X" -> page.records -= parts[1]
      else -> error("unknown line")
    }
  }

  private fun start(record: StructureRecord) = "S\t${record.id}\t${record.x}\t${record.y}\t${record.z}\t${record.seed}\t${record.since}\t" +
    record.boxes.joinToString(";") { "${it.minX},${it.minY},${it.minZ},${it.maxX},${it.maxY},${it.maxZ}" }

  private fun missing(record: StructureRecord) = "M\t${record.key}\t${record.missing.joinToString(",")}"

  /** All the lines a record needs. */
  private fun news(record: StructureRecord): List<String> = buildList {
    add(start(record))
    if (record.found.isNotEmpty()) add("F\t${record.key}\t${record.found.joinToString(",")}")
    for ((place, time) in record.filled) add("C\t${record.key}\t$place\t$time")
    if (record.bossDied != 0L) add("B\t${record.key}\t${record.bossDied}")
    if (record.missing.isNotEmpty()) add(missing(record))
  }

  private fun rewrite(page: Page) = try {
    val fresh = page.file.resolveSibling(page.file.fileName.toString() + ".new")
    Files.write(fresh, page.records.values.flatMap(::news), StandardCharsets.UTF_8)
    java.nio.channels.FileChannel.open(fresh, StandardOpenOption.WRITE).use { it.force(true) }
    try {
      Files.move(fresh, page.file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
      Files.move(fresh, page.file, StandardCopyOption.REPLACE_EXISTING)
    }
    Unit
  } catch (e: IOException) {
    problem("Could not tidy up ${page.file}", e)
  }

  /** The line starts on a line of its own, also after one that was cut in the middle. */
  private fun write(page: Page, line: String) {
    try {
      Files.createDirectories(folder)
      Files.writeString(page.file, "\n$line\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)
    } catch (e: IOException) {
      problem("Could not write to ${page.file}", e)
    }
  }

  private fun index(record: StructureRecord) = chunks(record) { byChunk.getOrPut(it) { ObjectArrayList(1) } += record }

  private fun chunks(record: StructureRecord, each: (Long) -> Unit) {
    val seen = LongOpenHashSet()
    for (box in record.boxes) for (cx in (box.minX shr 4)..(box.maxX shr 4)) for (cz in (box.minZ shr 4)..(box.maxZ shr 4)) {
      if (seen.add(chunk(cx, cz))) each(chunk(cx, cz))
    }
    for (chunk in record.missing) if (seen.add(chunk)) each(chunk)
  }

  companion object {
    private const val REGION = 9

    /** A structure never reaches further than this from its place. */
    const val MOST = 256

    fun chunk(x: Int, z: Int): Long = x.toLong() and 0xFFFFFFFFL or (z.toLong() shl 32)
  }
}
