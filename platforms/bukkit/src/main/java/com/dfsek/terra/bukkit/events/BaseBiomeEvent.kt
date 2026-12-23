package com.dfsek.terra.bukkit.events

/**
 * Base implementation of a biome event.
 */
abstract class BaseBiomeEvent(override val id: String) : BiomeEvent {
  override var globalCooldown: Int = 0
  override var playerCooldown: Int = 0
  override var probability: Float = 1f
  override var conditions: EventConditions = EventConditions()
  override var announce: EventAnnounce = EventAnnounce()
  override var trigger: EventTrigger = EventTrigger.TICK

  private val lastTrigger = it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<java.util.UUID>()

  override fun playerReady(player: java.util.UUID, now: Int): Boolean {
    if (playerCooldown <= 0) return true
    val last = synchronized(lastTrigger) { if (lastTrigger.containsKey(player)) lastTrigger.getInt(player) else return true }
    return now - last >= playerCooldown
  }

  override fun markTriggered(player: java.util.UUID, now: Int) {
    if (playerCooldown > 0) synchronized(lastTrigger) { lastTrigger.put(player, now) }
  }
}
