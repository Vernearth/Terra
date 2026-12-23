package com.dfsek.terra.bukkit.events

import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID

// =====================================================================================================================
// Bukkit events for entering/leaving a biome (other plugins can listen)
// =====================================================================================================================

/** Player entered [biome] (id `namespace:path`). [previous] = previous biome, or null on login/world entry. */
class BiomeEnterEvent(player: Player, val biome: String, val previous: String?) : PlayerEvent(player) {
  override fun getHandlers() = HANDLERS
  companion object {
    private val HANDLERS = HandlerList()
    @JvmStatic fun getHandlerList() = HANDLERS
  }
}

/** Player left [biome] for [next] (null = logged out). Fired BEFORE the next biome's [BiomeEnterEvent]. */
class BiomeExitEvent(player: Player, val biome: String, val next: String?) : PlayerEvent(player) {
  override fun getHandlers() = HANDLERS
  companion object {
    private val HANDLERS = HandlerList()
    @JvmStatic fun getHandlerList() = HANDLERS
  }
}

/** When a biome event runs: `trigger: tick` (default, every second), `enter` or `exit`. */
enum class EventTrigger { TICK, ENTER, EXIT;
  companion object {
    fun parse(s: String?) = when (s?.lowercase()) { "enter" -> ENTER; "exit", "leave" -> EXIT; else -> TICK }
  }
}

/**
 * Detects biome changes every [PERIOD] ticks, in worlds with biome events, and fires
 * [BiomeExitEvent]/[BiomeEnterEvent]. It also runs the biome events with `trigger: enter|exit`
 * and starts/stops the continuous events ([LingeringEvent]) right away.
 */
@OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)
object BiomeTransitions : Listener {
  private const val PERIOD = 5L

  private val current = java.util.concurrent.ConcurrentHashMap<UUID, String>()

  fun start(plugin: JavaPlugin) {
    Bukkit.getPluginManager().registerEvents(this, plugin)
    Bukkit.getScheduler().runTaskTimer(plugin, Runnable { poll() }, 20L, PERIOD)
  }

  /** The player's current known biome (or null). */
  fun biomeOf(player: Player): String? = current[player.uniqueId]

  private fun poll() {
    for (world in BiomeEventScheduler.acceptedWorlds) {
      for (player in world.players) {
        val biome = runCatching { getBiomeId(player) }.getOrNull() ?: continue
        val prev = current.put(player.uniqueId, biome)
        if (prev != biome) transition(player, prev, biome)
      }
    }
  }

  private fun transition(player: Player, from: String?, to: String?) {
    val pm = Bukkit.getPluginManager()
    if (from != null) {
      pm.callEvent(BiomeExitEvent(player, from, to))
      onExit(player, from, to)
    }
    if (to != null) {
      pm.callEvent(BiomeEnterEvent(player, to, from))
      onEnter(player, to)
    }
  }

  private fun onExit(player: Player, from: String, to: String?) {
    val events = BiomeEventRegistry.getEvents(from)?.events ?: return
    val staying = to?.let { BiomeEventRegistry.getEvents(it)?.events }.orEmpty()
    // continuous events that do not exist in the new biome start their exit countdown (`linger`)
    for (e in events) if (e is LingeringEvent && e !in staying) LingerTracker.leave(player, e)
    if (player.isOnline) fire(player, events, EventTrigger.EXIT)
  }

  private fun onEnter(player: Player, to: String) {
    val events = BiomeEventRegistry.getEvents(to)?.events ?: return
    fire(player, events, EventTrigger.ENTER)
    // continuous events start right away, without waiting for the scheduler's next second
    val ctx = BiomeEventContext(player, player.world, BiomeEventScheduler.deltaTime.load())
    for (e in events) if (e is LingeringEvent && e.trigger == EventTrigger.TICK) with(e) {
      if (ctx.canTrigger() && checkProbability()) ctx.run()
    }
  }

  private fun fire(player: Player, events: List<BiomeEvent>, trigger: EventTrigger) {
    val ctx = BiomeEventContext(player, player.world, BiomeEventScheduler.deltaTime.load())
    for (e in events) {
      if (e.trigger != trigger) continue
      with(e) {
        if (!ctx.canTrigger() || !checkProbability()) return@with
        ctx.run()
        markTriggered(player.uniqueId, ctx.deltaTime)
      }
    }
  }

  @EventHandler
  fun onQuit(e: PlayerQuitEvent) {
    val prev = current.remove(e.player.uniqueId) ?: return
    Bukkit.getPluginManager().callEvent(BiomeExitEvent(e.player, prev, null))
    BiomeEventRegistry.getEvents(prev)?.events?.let { fire(e.player, it, EventTrigger.EXIT) }
  }
}
