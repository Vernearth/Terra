package com.dfsek.terra.bukkit.events.impl

import com.dfsek.tectonic.api.config.template.annotations.*
import com.dfsek.terra.bukkit.events.*
import org.bukkit.*
import org.bukkit.potion.*
import kotlin.random.*

/**
 * Random teleport event that teleports the player to a random location within a specified radius.
 * Optionally finds a safe location and applies blindness and nausea effects.
 */
class RandomTeleportEvent : BaseBiomeEvent("random_teleport") {

  @Value("radius")
  @Default
  var radius = 20

  @Value("safe")
  @Default
  var findSafeLocation = true

  @Value("effects.apply")
  @Default
  var applyEffects = true

  @Value("effects.duration")
  @Default
  var effectDuration = 40

  @Value("effects.amplifier")
  @Default
  var effectAmplifier = 0

  @Value("max-attempts")
  @Default
  var maxAttempts = 10

  override fun BiomeEventContext.run() {
    if (player.gameMode != GameMode.SURVIVAL) return

    val world = player.world
    val originalX = player.x.toInt()
    val originalZ = player.z.toInt()
    var attempts = 0
    val maxAttempts = maxAttempts

    while (attempts < maxAttempts) {
      val x = originalX + Random.nextInt(-radius, radius)
      val z = originalZ + Random.nextInt(-radius, radius)
      val y = world.getHighestBlockYAt(x, z).toDouble()

      val location = Location(world, x.toDouble(), y, z.toDouble())

      if (!findSafeLocation || isSafeLocation(location)) {
        runSync {
          player.teleportAsync(location.add(0.0, 1.0, 0.0))
        }

        if (applyEffects) {
          player.addPotionEffect(PotionEffect(PotionEffectType.BLINDNESS, effectDuration, effectAmplifier, false, false))
          player.addPotionEffect(PotionEffect(PotionEffectType.NAUSEA, effectDuration, effectAmplifier, false, false))
        }

        return
      }

      attempts++
    }
  }

  private fun isSafeLocation(location: Location): Boolean {
    val block = location.block
    val below = location.clone().subtract(0.0, 1.0, 0.0).block

    return block.type.isAir && below.type.isSolid && !below.type.name.endsWith("LAVA") && !below.type.name.endsWith("MAGMA") && location.y >= 0.0
  }
}
