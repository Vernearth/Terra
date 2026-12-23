package com.dfsek.terra.bukkit.events.impl

import com.dfsek.terra.bukkit.events.*
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.attribute.Attributable
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeModifier
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlotGroup
import java.util.concurrent.atomic.AtomicInteger

// =====================================================================================================================
// ATTRIBUTE: applies attribute modifiers while the player is in the biome (gravity, speed, scale...)
// =====================================================================================================================

/**
 * While the player is in the biome (and the `conditions` pass), the modifiers stay applied.
 * On leaving, they are removed after `linger` seconds. Modifiers are transient: logout/restart leave nothing behind.
 * ```yaml
 * - type: attribute
 *   linger: 2
 *   modifiers:
 *     - attribute: gravity          # any attribute in the registry (minecraft:gravity, movement_speed, scale, ...)
 *       amount: -0.6
 *       operation: add_multiplied_total   # add_value | add_multiplied_base | add_multiplied_total
 *     - attribute: safe_fall_distance
 *       amount: 10
 *   announce: { actionbar: "<#9AD8FF>You feel light..." }
 * ```
 * Shortcut for a single modifier: `attribute`, `amount`, `operation` directly on the event.
 */
class AttributeEvent : LingeringEvent("attribute") {

  var modifiers: List<AttributeMod> = emptyList()

  /** Unique key per instance, so two events in the same biome do not overwrite each other. */
  val key = uniqueKey("biome_attribute")

  override fun configureLingering(node: RawNode) {
    modifiers = AttributeMod.parseList(node)
    if (modifiers.isEmpty()) Bukkit.getLogger().warning("[BiomeEvents] 'attribute' event without valid modifiers")
  }

  override fun onStart(player: Player) = AttributeMod.apply(player, key, modifiers)
  override fun onStop(player: Player) = AttributeMod.remove(player, key, modifiers)
}

/** An attribute modifier coming from the YAML (`attribute`, `amount`, `operation`). */
class AttributeMod(val attribute: Attribute, val amount: Double, val operation: AttributeModifier.Operation) {
  companion object {
    fun parse(n: RawNode): AttributeMod? {
      val name = n.str("attribute") ?: return null
      val attrKey = NamespacedKey.fromString(name.lowercase()) ?: return null
      val attribute = Registry.ATTRIBUTE.get(attrKey)
        ?: return null.also { Bukkit.getLogger().warning("[BiomeEvents] unknown attribute \"$name\"") }
      val op = when (n.str("operation", "add_value")!!.lowercase()) {
        "add_multiplied_base", "multiply_base", "add_scalar" -> AttributeModifier.Operation.ADD_SCALAR
        "add_multiplied_total", "multiply_total", "multiply", "multiply_scalar_1" -> AttributeModifier.Operation.MULTIPLY_SCALAR_1
        else -> AttributeModifier.Operation.ADD_NUMBER
      }
      return AttributeMod(attribute, n.dbl("amount", 0.0), op)
    }

    /** `modifiers: [...]` or a single modifier directly on the node. */
    fun parseList(node: RawNode): List<AttributeMod> =
      node.nodes("modifiers").ifEmpty { if (node.containsKey("attribute")) listOf(node) else emptyList() }.mapNotNull(::parse)

    fun apply(target: Attributable, key: NamespacedKey, mods: List<AttributeMod>) {
      for (m in mods) {
        val inst = target.getAttribute(m.attribute) ?: continue
        inst.removeModifier(key)
        inst.addTransientModifier(AttributeModifier(key, m.amount, m.operation, EquipmentSlotGroup.ANY))
      }
    }

    fun remove(target: Attributable, key: NamespacedKey, mods: List<AttributeMod>) {
      for (m in mods) target.getAttribute(m.attribute)?.removeModifier(key)
    }
  }
}

private val KEY_COUNTER = AtomicInteger()

/** NamespacedKey unique per event instance. */
fun uniqueKey(prefix: String) = NamespacedKey("terra", "${prefix}_${KEY_COUNTER.incrementAndGet()}")
