package com.dfsek.terra.bukkit.memory

import com.dfsek.terra.bukkit.world.BukkitAdapter
import com.dfsek.terra.api.structure.Structure
import com.dfsek.terra.api.world.WritableWorld
import com.dfsek.terra.bukkit.regen.ChunkRegen
import com.dfsek.terra.bukkit.util.getPack
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.craftbukkit.generator.CraftLimitedRegion
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.HandlerList
import org.bukkit.event.player.PlayerEvent
import org.slf4j.LoggerFactory
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Which structures stand where, in every world of Terra. Other plugins can ask it: [at] a place, or the [nearest] ones.
 * What a structure does with it is in its own options ([Memory]).
 */
object StructureMemory {
  private val logger = LoggerFactory.getLogger("Terra structures")
  private val books = ConcurrentHashMap<UUID, StructureBook>()

  fun book(world: World): StructureBook = books.computeIfAbsent(world.uid) {
    StructureBook(world.worldFolder.toPath().resolve("terra-structures")) { text, error -> logger.warn(text, error) }
  }

  fun forget(world: World) {
    books.remove(world.uid)?.saved()
  }

  /** The server saves a chunk of a world, or all of it. */
  internal fun saved(world: World, chunk: Long? = null) {
    books[world.uid]?.saved(chunk)
  }

  private class Known(structure: Remembered) {
    val structure = java.lang.ref.WeakReference(structure)

    @Volatile
    var containers: Map<Long, String>? = null

    @Volatile
    var boss: IntArray? = null
  }

  /** What is asked again and again is worked out once, until the pack is loaded again. */
  private fun known(structure: Remembered, record: StructureRecord): Known =
    (record.known as? Known)?.takeIf { it.structure.get() === structure } ?: Known(structure).also { record.known = it }

  internal fun containers(structure: Remembered, world: World, record: StructureRecord): Map<Long, String> = known(structure, record).let { known ->
    known.containers ?: structure.containers(BukkitAdapter.adapt(world), record).also { known.containers = it }
  }

  internal fun bossPlace(structure: Remembered, world: World, record: StructureRecord): IntArray = known(structure, record).let { known ->
    known.boss ?: structure.bossPlace(BukkitAdapter.adapt(world), record).also { known.boss = it }
  }

  /** The structures at a block, or no further than a margin from it. */
  fun at(at: Location, margin: Int = 0): List<StructureRecord> = book(at.world).at(at.blockX, at.blockY, at.blockZ, margin)

  /** The structures no further than some blocks to the sides, the nearest one first. */
  fun nearest(at: Location, distance: Int): List<StructureRecord> = book(at.world).around(at.blockX, at.blockZ, distance)

  /** The structure of a record, or null when the pack does not have it any more. */
  fun structure(world: World, record: StructureRecord): Remembered? =
    world.getPack()?.getRegistry(Structure::class.java)?.getByID(record.id)?.orElse(null) as? Remembered

  /** The real world behind what a structure is written to: also while it is generated, or generated again. */
  fun world(world: WritableWorld): World? {
    val bukkit = when (val handle = world.handle) {
      is World -> handle
      is CraftLimitedRegion -> handle.handle.level.world
      else -> return null
    }
    return if (ChunkRegen.isHidden(bukkit)) ChunkRegen.real(bukkit) else bukkit
  }

  /**
   * Writes a structure down. The threads that generate call it, once or many times for the same one.
   *
   * @return false when the world is not one of the server, so nobody will remember
   */
  fun remember(world: WritableWorld, record: StructureRecord): Boolean {
    val real = world(world) ?: return false
    // A chunk that is already there does not load again to ask for its part.
    if (book(real).add(record) && record.missing.isNotEmpty()) StructureKeeper.check(real, record)
    return true
  }
}

/** A player comes into a structure for the first time. When it is cancelled, the next time is the first one again. */
class StructureFoundEvent(player: Player, val record: StructureRecord, val memory: Memory) : PlayerEvent(player), Cancellable {
  /** Whether the title and the sound of Terra are shown. */
  var showsTitle = true
  private var stopped = false

  override fun isCancelled() = stopped

  override fun setCancelled(cancel: Boolean) {
    stopped = cancel
  }

  override fun getHandlers(): HandlerList = LIST

  companion object {
    private val LIST = HandlerList()

    @JvmStatic
    fun getHandlerList(): HandlerList = LIST
  }
}
