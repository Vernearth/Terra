package com.dfsek.terra.bukkit.events

import com.dfsek.tectonic.api.config.template.*
import com.dfsek.tectonic.api.config.template.annotations.*
import com.dfsek.tectonic.api.depth.*
import com.dfsek.tectonic.api.loader.*
import com.dfsek.tectonic.api.loader.type.*
import com.dfsek.tectonic.impl.*
import com.dfsek.terra.api.properties.*
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import java.lang.reflect.*

/**
 * Represents a collection of biome events.
 */
class BiomeEvents : ConfigTemplate, Properties {

  /**
   * List of biome events.
   */
  @Value("events")
  @Default
  var events: MutableList<BiomeEvent> = ObjectArrayList()

  /** The events of every second that need the main thread, and the ones that do not. */
  val onMain by lazy { events.filter { it.trigger == EventTrigger.TICK && !it.offMain } }
  val offMain by lazy { events.filter { it.trigger == EventTrigger.TICK && it.offMain } }

  /**
   * Loader for BiomeEvents.
   */
  companion object Loader : TypeLoader<BiomeEvents> {

    /**
     * Loads a BiomeEvents object from a configuration node.
     */
    override fun load(type: AnnotatedType, node: Any, loader: ConfigLoader, tracker: DepthTracker): BiomeEvents {
      val events = BiomeEvents()

      when (node) {
        is List<*> -> node.filterIsInstance<Map<String, Any>>().forEach { processEventNode(it, events, loader, tracker) }
        is Map<*, *> -> processEventNode(node as Map<String, Any>, events, loader, tracker)
      }

      return events
    }

    /**
     * Processes a single event node and adds it to the events list.
     */
    fun processEventNode(node: Map<String, Any>, events: BiomeEvents, loader: ConfigLoader, tracker: DepthTracker) {
      val event = loader.loadType(BiomeEvent::class.java, node, tracker)
      events.events.add(event)
    }
  }
}

/**
 * Loader for BiomeEvent.
 */
class BiomeEventLoader : TypeLoader<BiomeEvent> {
  override fun load(type: AnnotatedType, node: Any, loader: ConfigLoader, tracker: DepthTracker): BiomeEvent {
    if (node !is Map<*, *>) {
      throw IllegalArgumentException("BiomeEvent must be configured as a map")
    }

    val typeName = node["type"] as? String ?: throw IllegalArgumentException("BiomeEvent is missing required field 'type'")

    val event = BiomeEventRegistry.createEvent(typeName) ?: throw IllegalArgumentException("Unknown BiomeEvent type: $typeName")

    (node["global-cooldown"] as? Number)?.toInt()?.let {
      event.globalCooldown = it
    }

    (node["player-cooldown"] as? Number)?.toInt()?.let {
      event.playerCooldown = it
    }

    // `chance` is accepted as an alias (older packs used this key and it used to be ignored)
    ((node["probability"] ?: node["chance"]) as? Number)?.toFloat()?.let {
      event.probability = it
    }

    @Suppress("UNCHECKED_CAST")
    val raw = node as Map<String, Any?>
    event.conditions = EventConditions.parse(raw.node("conditions"))
    event.announce = EventAnnounce.parse(raw.node("announce"))
    event.trigger = EventTrigger.parse(raw.str("trigger"))

    val loaded = loader.load(event, MapConfiguration(node as Map<String, Any>), tracker) as BiomeEvent
    loaded.configure(raw)
    return loaded
  }
}
