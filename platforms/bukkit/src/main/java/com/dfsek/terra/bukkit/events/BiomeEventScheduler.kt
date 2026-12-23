package com.dfsek.terra.bukkit.events

import org.bukkit.*
import org.bukkit.plugin.java.*
import kotlin.concurrent.atomics.*

/**
 * Represents a scheduler for world events.
 */
@OptIn(ExperimentalAtomicApi::class)
object BiomeEventScheduler : Runnable {

  /**
   * The plugin instance.
   */
  lateinit var plugin: JavaPlugin

  /**
   * The set of worlds that have events registered.
   */
  @JvmStatic
  val acceptedWorlds: MutableSet<World> = java.util.concurrent.ConcurrentHashMap.newKeySet()

  /**
   * The delta time for the scheduler.
   */
  var deltaTime = AtomicInt(0)

  /**
   * Runs the scheduler.
   */
  override fun run() {
    if (acceptedWorlds.isEmpty()) {
      return
    }

    dispatch(deltaTime.fetchAndAdd(1))
  }

  /**
   * Starts the scheduler.
   */
  @JvmStatic
  fun start(plugin: JavaPlugin) {
    this.plugin = plugin
    // only what touches the world or the player stays on the main thread; sounds and particles go to Ambience
    Bukkit.getScheduler().runTaskTimer(plugin, this, 20L, 20L)
    BiomeTransitions.start(plugin)
  }

  /** Average time of one round on the main thread, in nanoseconds. */
  var cost = 0.0
    private set

  /**
   * One second of the events. The ambient ones go to the thread of [Ambience].
   */
  private fun dispatch(delta: Int) {
    Ambience.tick(delta)
    val start = System.nanoTime()
    for (player in Bukkit.getOnlinePlayers()) {
      if (player.gameMode == GameMode.SPECTATOR || player.world !in acceptedWorlds) continue
      val events = BiomeEventRegistry.getEvents(BiomeTransitions.biomeOf(player) ?: continue)?.onMain ?: continue
      for (event in events) event.attempt(player, delta)
    }
    cost = Ambience.average(cost, System.nanoTime() - start)
  }

  /**
   * Runs a task synchronously on the main thread.
   */
  fun runSync(runnable: Runnable) {
    Bukkit.getScheduler().runTask(plugin, runnable)
  }

  /**
   * Runs a task after a delay synchronously on the main thread.
   */
  fun runAfterSync(delay: Long, runnable: Runnable) {
    Bukkit.getScheduler().runTaskLater(plugin, runnable, delay)
  }

  /**
   * Runs a task repeatedly synchronously on the main thread.
   */
  fun runRepeatedSync(delay: Long, period: Long, runnable: Runnable) {
    Bukkit.getScheduler().runTaskTimer(plugin, runnable, delay, period)
  }
}
