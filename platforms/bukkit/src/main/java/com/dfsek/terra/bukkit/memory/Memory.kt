package com.dfsek.terra.bukkit.memory

import com.dfsek.terra.api.world.WritableWorld
import com.dfsek.terra.bukkit.structure.Options
import com.dfsek.terra.bukkit.structure.OptionsLoader

/**
 * What the server remembers of a structure after it was made: `memory: The Old Tower`, or
 *
 * ```yaml
 * memory:
 *   name: The Old Tower       # what the player who finds it reads
 *   discover: true            # a title the first time a player comes in
 *   protect: [BREAK, PLACE, EXPLODE]   # or true, or false
 *   refill: 3h                # an empty container has its loot again after this time
 *   boss:
 *     mob: mythic:TowerKing   # or a mob of the game: minecraft:evoker
 *     at: [5, 1, 5]           # x, y, z in the file; without it, the middle
 *     level: 3                # only for MythicMobs
 *     respawn: 30m
 *     range: 24               # it comes when a player is this near, and does not go further away
 * ```
 */
class Memory(val name: String, val discover: Boolean, val protect: Set<Guard>, val refill: Long?, val boss: Boss?) {
  enum class Guard { BREAK, PLACE, EXPLODE }

  class Boss(val mob: String, val at: IntArray?, val level: Int, val respawn: Long, val range: Int)

  companion object {
    @JvmField
    val LOADER = OptionsLoader("memory", "name") { o ->
      val name = o.text("name", "")
      if (name.isBlank()) o.fail("it needs a \"name\": what the player who finds the structure reads")
      val protect = when (val value = o.raw("protect")) {
        null, false -> emptySet()
        true -> Guard.entries.toSet()
        else -> (value as? Collection<*> ?: listOf(value)).map { text ->
          Guard.entries.firstOrNull { it.name.equals(text.toString(), true) } ?: o.fail("\"protect\" can't have \"$text\". Use true, or some of: ${Guard.entries.joinToString()}")
        }.toSet()
      }
      val boss = o.list("boss").firstOrNull()?.let { b ->
        val mob = b.text("mob", "")
        if (mob.isBlank()) b.fail("it needs a \"mob\", such as mythic:TowerKing or minecraft:evoker")
        val at = b.raw("at")?.let { value ->
          (value as? List<*>)?.map { (it as? Number)?.toInt() }?.takeIf { it.size == 3 && null !in it }?.filterNotNull()?.toIntArray() ?: b.fail("\"at\" is [x, y, z] in the file")
        }
        Boss(if (':' in mob) mob else "minecraft:$mob", at, b.int("level", 1, 0, 100000), time(b, "respawn") ?: 1_800_000L, b.int("range", 24, 4, 96)).also { b.done() }
      }
      Memory(name, o.flag("discover", true), protect, time(o, "refill"), boss)
    }

    private fun time(o: Options, name: String): Long? = o.raw(name)?.toString()?.let { text ->
      millis(text) ?: o.fail("\"$name\" is a time such as 90s, 30m, 3h or 1d12h, not \"$text\"")
    }

    private val PART = Regex("(\\d{1,9})([smhd])")

    /** 1d12h, 3h, 30m or 90s in milliseconds. Null when it is not a time, or no time at all. */
    fun millis(text: String): Long? {
      val clean = text.lowercase().replace(" ", "")
      val parts = PART.findAll(clean).toList()
      if (parts.isEmpty() || parts.sumOf { it.value.length } != clean.length) return null
      return parts.sumOf { part ->
        part.groupValues[1].toLong() * when (part.groupValues[2]) {
          "s" -> 1000L
          "m" -> 60_000L
          "h" -> 3_600_000L
          else -> 86_400_000L
        }
      }.takeIf { it > 0 }
    }
  }
}

/** A structure the server can remember: it can say again where everything of it is, from its record. */
interface Remembered {
  val memory: Memory?

  /** The containers with loot, and their loot tables. */
  fun containers(world: WritableWorld, record: StructureRecord): Map<Long, String>

  /** Where its boss stands: x, y, z of a block. */
  fun bossPlace(world: WritableWorld, record: StructureRecord): IntArray

  /** Makes the part of a chunk that did not exist, or was not there, when the rest was made. */
  fun complete(world: WritableWorld, record: StructureRecord, chunkX: Int, chunkZ: Int)
}

/** What to do with a container that is opened. */
enum class Refill {
  NOTHING, START, FILL;

  companion object {
    /** @param last when it was filled, or opened for the first time; null when it never was */
    fun of(last: Long?, now: Long, wait: Long, empty: Boolean): Refill = when {
      last == null -> START
      empty && now - last >= wait -> FILL
      else -> NOTHING
    }
  }
}
