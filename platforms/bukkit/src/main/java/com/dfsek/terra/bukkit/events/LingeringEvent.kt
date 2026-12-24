package com.dfsek.terra.bukkit.events

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitTask
import java.util.UUID

/**
 * CONTINUOUS event: stays active while the player is in the biome (and the `conditions` pass).
 * The scheduler renews it on every run; if it stops renewing for `linger` seconds (+ `global-cooldown`), [onStop] is called.
 * Everything runs on the main thread.
 *
 * Starts right away on entering the biome and stops `linger` seconds after leaving (default 1, 0 = immediately).
 * Use `probability: 1` and a low `global-cooldown`, otherwise the effect flickers.
 */
abstract class LingeringEvent(id: String) : BaseBiomeEvent(id) {
  var linger = 2

  /** Reads `linger` and calls [configureLingering]. */
  final override fun configure(node: RawNode) {
    linger = node.int("linger", 1).coerceAtLeast(0)
    configureLingering(node)
  }

  open fun configureLingering(node: RawNode) {}

  /** Player entered the effect. */
  open fun onStart(player: Player) {}

  /** Called every tick while active; [ticks] = ticks since the start for this player. */
  open fun onTick(player: Player, ticks: Int) {}

  /** Player left the effect (left the biome, condition failed, reload). Not called if the player logged out. */
  open fun onStop(player: Player) {}

  /** Player logged out while active (clean up internal state by UUID). */
  open fun onQuit(uuid: UUID) {}

  override fun BiomeEventContext.run() {
    // fallback for when the `conditions` stop passing (leaving the biome is handled by BiomeTransitions)
    if (LingerTracker.refresh(player, this@LingeringEvent, deltaTime + linger.coerceAtLeast(1) + globalCooldown.coerceAtLeast(0))) {
      onStart(player)
      announce.show(player, 0, biomeId)
    }
  }
}

/** Keeps the [LingeringEvent]s active per player, runs the tick and ends the expired ones. */
@OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)
object LingerTracker {
  /** [leaving] = ticks until it stops after leaving the biome (-1 = still inside). */
  private class Entry(var expiresAt: Int, var ticks: Int = 0, var leaving: Int = -1)

  /** Player left the event's biome: stops in `linger` seconds (renewing before that cancels it). */
  fun leave(player: Player, event: LingeringEvent) {
    val entry = active[player.uniqueId]?.get(event) ?: return
    if (entry.leaving < 0) entry.leaving = event.linger * 20
  }

  private val active = Object2ObjectOpenHashMap<UUID, Object2ObjectLinkedOpenHashMap<LingeringEvent, Entry>>()
  private var task: BukkitTask? = null

  /** Renews; returns true if it just started. */
  fun refresh(player: Player, event: LingeringEvent, expiresAt: Int): Boolean {
    ensureTask()
    val map = active.getOrPut(player.uniqueId) { Object2ObjectLinkedOpenHashMap() }
    map[event]?.let { it.expiresAt = expiresAt; it.leaving = -1; return false }
    map[event] = Entry(expiresAt)
    return true
  }

  fun isActive(player: Player, event: LingeringEvent) = active[player.uniqueId]?.containsKey(event) == true

  private fun ensureTask() {
    if (task != null) return
    task = Bukkit.getScheduler().runTaskTimer(BiomeEventScheduler.plugin, Runnable { tick() }, 1L, 1L)
  }

  private fun tick() {
    if (active.isEmpty()) return
    val now = BiomeEventScheduler.deltaTime.load()
    val it = active.entries.iterator()
    while (it.hasNext()) {
      val (uuid, map) = it.next()
      val player = Bukkit.getPlayer(uuid)
      if (player == null || !player.isValid) {
        map.keys.forEach { e -> runCatching { e.onQuit(uuid) } }
        it.remove(); continue
      }
      val inner = map.entries.iterator()
      while (inner.hasNext()) {
        val (event, entry) = inner.next()
        if (entry.leaving > 0) entry.leaving--
        if (entry.leaving == 0 || now > entry.expiresAt) {
          inner.remove()
          runCatching { event.onStop(player) }.onFailure { warn(event, it) }
        } else {
          runCatching { event.onTick(player, entry.ticks++) }.onFailure { warn(event, it) }
        }
      }
      if (map.isEmpty()) it.remove()
    }
  }

  private fun warn(event: LingeringEvent, t: Throwable) =
    Bukkit.getLogger().warning("[BiomeEvents] error in event '${event.id}': ${t.message}")

  /** Ends everything (pack reload / disable). */
  @JvmStatic
  fun clear() {
    for ((uuid, map) in active) {
      val player = Bukkit.getPlayer(uuid)
      for (event in map.keys) runCatching { if (player != null) event.onStop(player) else event.onQuit(uuid) }
    }
    active.clear()
  }
}
