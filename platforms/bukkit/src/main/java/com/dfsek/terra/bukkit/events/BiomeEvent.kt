package com.dfsek.terra.bukkit.events

import com.dfsek.tectonic.api.config.template.*
import kotlinx.coroutines.*
import org.bukkit.entity.Player

/**
 * Represents an event that occurs in a world.
 */
interface BiomeEvent : ConfigTemplate {

  /**
   * The id of this event.
   */
  val id: String

  /**
   * The global cooldown for this event.
   */
  var globalCooldown: Int

  /**
   * The player-specific cooldown for this event.
   */
  var playerCooldown: Int

  /**
   * The probability of this event triggering.
   */
  var probability: Float

  /**
   * Common conditions (`conditions:`): time of day, weather, Y, open sky, light, game mode, permission, worlds.
   */
  var conditions: EventConditions

  /**
   * Announcement on start (`announce:`): title, action bar, chat, sound, boss bar.
   */
  var announce: EventAnnounce

  /**
   * When it runs (`trigger:`): tick (default, every second), biome enter or exit.
   */
  var trigger: EventTrigger

  /**
   * Reads the event-specific configuration from the raw YAML node (called by the loader after the default load).
   */
  fun configure(node: RawNode) {}

  /**
   * PER-PLAYER cooldown: `player-cooldown` seconds since the last time this event ran for them.
   * (It used to be `deltaTime % playerCooldown`, which is just another global interval.)
   */
  fun playerReady(player: java.util.UUID, now: Int): Boolean = true

  /** Marks that the event ran for the player now (the scheduler calls this after [run]). */
  fun markTriggered(player: java.util.UUID, now: Int) {}

  /**
   * Checks if this event can trigger.
   */
  fun BiomeEventContext.canTrigger(): Boolean {
    return playerReady(player.uniqueId, deltaTime) && conditions.test(player)
  }

  /**
   * True when the event only sends packets to its player: it then runs in the thread of [Ambience].
   */
  val offMain: Boolean get() = false

  /**
   * One try for one player. The chance comes first: it is the cheapest test and stops most of the tries.
   */
  fun attempt(player: Player, delta: Int) {
    if (!canRun(delta) || !checkProbability()) return
    val context = BiomeEventContext(player, player.world, delta)
    if (!context.canTrigger()) return
    context.run()
    markTriggered(player.uniqueId, delta)
  }

  /**
   * Evaluates the event.
   */
  fun BiomeEventContext.run()

  /**
   * Checks if this event can run based on its cooldown.
   */
  fun canRun(delta: Int): Boolean {
    // delta = seconds since the start; runs every `globalCooldown` seconds
    return globalCooldown <= 0 || delta % globalCooldown == 0
  }

  /**
   * Checks if this event passes the probability check.
   */
  fun checkProbability(): Boolean {
    if (probability >= 1f) return true
    if (probability <= 0f) return false
    return Math.random() < probability
  }
}


/**
 * Shortcut for running a biome event synchronously.
 */
fun BiomeEvent.runSync(runnable: Runnable) {
  BiomeEventScheduler.runSync(runnable)
}

/**
 * Shortcut for running a biome event after a delay synchronously.
 */
fun BiomeEvent.runAfterSync(delay: Long, runnable: Runnable) {
  BiomeEventScheduler.runAfterSync(delay, runnable)
}

/**
 * Shortcut for running a biome event repeatedly synchronously.
 */
fun BiomeEvent.runRepeatedSync(delay: Long, period: Long, runnable: Runnable) {
  BiomeEventScheduler.runRepeatedSync(delay, period, runnable)
}
