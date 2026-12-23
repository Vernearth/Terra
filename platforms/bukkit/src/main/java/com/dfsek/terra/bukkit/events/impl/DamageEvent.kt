package com.dfsek.terra.bukkit.events.impl

import com.dfsek.tectonic.api.config.template.annotations.*
import com.dfsek.terra.bukkit.events.*
import net.minecraft.world.entity.*
import org.bukkit.*

/**
 * A damage event that deals damage to players in survival mode.
 */
class DamageEvent : BaseBiomeEvent("damage") {

  /**
   * The amount of damage to deal.
   */
  @Value("amount")
  @Default
  var damage = 1.0

  /**
   * The message to send to the player.
   */
  @Value("message")
  @Default
  var message = "<red>You are taking damage!"

  /**
   * Runs the damage event.
   */
  override fun BiomeEventContext.run() {
    if (player.gameMode == GameMode.SURVIVAL) {

      if (player.helmetHasTag("biome_damage_protection")) return

      runSync {
        player.damage(damage)
      }

      if (message.isNotEmpty()) {
        player.actionBar(message)
      }
    }
  }
}
