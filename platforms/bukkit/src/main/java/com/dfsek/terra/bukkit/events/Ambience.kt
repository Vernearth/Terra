package com.dfsek.terra.bukkit.events

import org.bukkit.*
import org.bukkit.entity.Player
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The thread of the events that only play sounds and show particles ([BiomeEvent.offMain]). They send packets to one
 * player and never change the world, so the main thread only says "a second passed" and the rest happens here.
 */
object Ambience {
  private val thread = Executors.newSingleThreadScheduledExecutor { task ->
    Thread(task, "Terra ambience").apply { isDaemon = true; priority = Thread.MIN_PRIORITY + 1 }
  }

  /** Average time of one round, in nanoseconds. A round is one second of the game, for all players. */
  @Volatile var cost = 0.0
    private set

  /** Runs now, or after some ticks. An error is written to the log and does not stop the next ones. */
  fun run(ticks: Long = 0, task: () -> Unit) {
    val guarded = Runnable {
      runCatching(task).onFailure { Bukkit.getLogger().warning("[BiomeEvents] ambience: $it") }
    }
    if (ticks <= 0) thread.execute(guarded) else thread.schedule(guarded, ticks * 50, TimeUnit.MILLISECONDS)
  }

  /** One second of the ambient events of every player. */
  fun tick(delta: Int) = run {
    val start = System.nanoTime()
    for (player in Bukkit.getOnlinePlayers()) tick(player, delta)
    cost = average(cost, System.nanoTime() - start)
  }

  private fun tick(player: Player, delta: Int) {
    if (player.gameMode == GameMode.SPECTATOR || player.world !in BiomeEventScheduler.acceptedWorlds) return
    val events = BiomeEventRegistry.getEvents(BiomeTransitions.biomeOf(player) ?: return)?.offMain ?: return
    for (event in events) event.attempt(player, delta)
  }

  fun average(old: Double, now: Long) = if (old == 0.0) now.toDouble() else old * 0.95 + now * 0.05
}
