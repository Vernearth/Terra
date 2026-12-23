package com.dfsek.terra.bukkit.events

import com.dfsek.terra.api.config.*
import com.dfsek.terra.api.world.biome.*
import com.dfsek.terra.bukkit.events.impl.*
import com.dfsek.terra.bukkit.nms.*
import it.unimi.dsi.fastutil.objects.*

/**
 * Registry for biome events
 */
object BiomeEventRegistry {

  /**
   * The event registry mapping biome IDs to biome events.
   */
  val events = java.util.concurrent.ConcurrentHashMap<String, BiomeEvents>()

  /**
   * The event types registry mapping event types to event factories.
   */
  val types = Object2ObjectOpenHashMap<String, () -> BiomeEvent>()

  init {
    registerType("damage") { DamageEvent() }
    registerType("random_teleport") { RandomTeleportEvent() }
    registerType("black_hole") { BlackHoleEvent() }
    registerType("storm") { StormEvent() }
    registerType("aurora") { AuroraEvent() }
    registerType("ambient_burst") { AmbientBurstEvent() }
    registerType("meteor") { MeteorEvent() }
    registerType("command") { CommandEvent() }
    registerType("attribute") { AttributeEvent() }
    registerType("potion") { PotionEvent() }
    registerType("oxygen") { OxygenEvent() }
    registerType("wind") { WindEvent() }
    registerType("mob_buff") { MobBuffEvent() }
    registerType("time_dilation") { TimeDilationEvent() }
  }

  /**
   * Registers a biome event type with a factory function.
   */
  fun registerType(type: String, factory: () -> BiomeEvent) {
    types[type.lowercase()] = factory
  }

  /**
   * Creates a biome event from a type string.
   */
  fun createEvent(type: String): BiomeEvent? {
    return types[type.lowercase()]?.invoke()
  }

  /**
   * Collects biome events from a pack and returns a map of biome IDs to biome events.
   */
  fun collectFromPack(pack: ConfigPack): Object2ObjectOpenHashMap<String, BiomeEvents>? {
    val biomes = pack.getRegistry(Biome.BIOME_TYPE_TOKEN) ?: return null
    if (biomes.isEmpty) {
      return null
    }

    val result = Object2ObjectOpenHashMap<String, BiomeEvents>()
    biomes.forEach { key, biome ->
      val biomeEvents = biome.context.getOrNull(BiomeEvents::class.java)
      val location = AwfulBukkitHacks.getLocation(pack, key).toString()
      // a biome that lost its events in a reload stops having them now, not in the next start
      if (biomeEvents != null) result[location] = biomeEvents else events.remove(location)
    }
    return result
  }

  /**
   * Registers biome events from a pack and returns true if any events were registered
   */
  @JvmStatic
  fun register(pack: ConfigPack): Boolean {
    val collected = collectFromPack(pack)
    if (collected != null && collected.isNotEmpty()) {
      events.putAll(collected)
      return true
    }
    return false
  }

  /**
   * Gets the events for a biome
   */
  fun getEvents(biome: String): BiomeEvents? {
    return events[biome]
  }
}
