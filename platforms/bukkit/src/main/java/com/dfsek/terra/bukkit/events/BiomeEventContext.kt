package com.dfsek.terra.bukkit.events

import net.minecraft.core.*
import net.minecraft.server.level.*
import net.minecraft.world.level.biome.*
import org.bukkit.*
import org.bukkit.craftbukkit.*
import org.bukkit.entity.*

/**
 * Represents a context for a world event.
 *
 * @param player The player associated with the event.
 * @param world The world where the event occurs.
 */
data class BiomeEventContext(val player: Player, val world: World, val deltaTime: Int) {

  /**
   * The x location of the player.
   */
  val x get() = player.x

  /**
   * The y location of the player.
   */
  val y get() = player.y

  /**
   * The z location of the player.
   */
  val z get() = player.z

  /**
   * The location of the player.
   */
  val location get() = player.location

  /**
   * The server level of the world.
   */
  val level: ServerLevel get() = (world as CraftWorld).handle

  /**
   * The biome holder at the player's location.
   */
  val biomeHolder: Holder<Biome> get() = level.getNoiseBiome(x.toInt() shr 2, y.toInt() shr 2, z.toInt() shr 2)

  /**
   * The biome at the player's location.
   */
  val biome: Biome get() = biomeHolder.value()

  /**
   * The biome ID at the player's location.
   */
  val biomeKey get() = biomeHolder.unwrapKey().get()

  /**
   * The biome ID at the player's location.
   */
  val biomeId get() = biomeKey.identifier().toString()

  /**
   * Checks if the cooldown has passed.
   */
  fun passed(delta: Int): Boolean {
    return deltaTime % delta == 0
  }
}

/**
 * Gets the biome ID at the player's location.
 */
fun getBiomeId(player: Player): String {
  // floor, not toInt(): toInt() rounds toward zero, so at negative coordinates the player was read one block off
  // (x = -0.5 is block -1, but toInt() gave 0) and could get the biome next door near a border
  val x = Math.floor(player.x).toInt()
  val y = Math.floor(player.y).toInt()
  val z = Math.floor(player.z).toInt()
  val biomeHolder = (player.world as CraftWorld).handle.getNoiseBiome(x shr 2, y shr 2, z shr 2)
  // a direct (unregistered) holder has no key: no events instead of an exception every second
  return biomeHolder.unwrapKey().map { it.identifier().toString() }.orElse("")
}
