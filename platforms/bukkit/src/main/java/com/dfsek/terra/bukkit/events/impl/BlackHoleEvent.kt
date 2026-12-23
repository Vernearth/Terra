package com.dfsek.terra.bukkit.events.impl

import com.dfsek.tectonic.api.config.template.annotations.*
import com.dfsek.terra.api.block.state.*
import com.dfsek.terra.bukkit.events.*
import com.dfsek.terra.bukkit.world.*
import net.minecraft.sounds.*
import net.minecraft.world.phys.*
import org.bukkit.*
import kotlin.random.*

/**
 * Represents a black hole event that creates a vortex that sucks blocks around it.
 */
class BlackHoleEvent : BaseBiomeEvent("black_hole") {

  /**
   * The radius of the black hole.
   */
  @Value("radius")
  @Default
  var radius: Double = 30.0

  /**
   * The radius of the area where blocks are sucked in.
   */
  @Value("suck_radius")
  @Default
  var suckRadius: Double = 5.0

  /**
   * The duration of the black hole in ticks.
   */
  @Value("duration")
  @Default
  var durationTicks: Int = 150

  /**
   * The block to use for the black hole.
   */
  @Value("block")
  @Default
  var blackHoleBlock: BlockState = BukkitAdapter.adapt(Material.OBSIDIAN.createBlockData())

  /**
   * The number of particles to spawn.
   */
  @Value("particles")
  @Default
  var particleCount: Int = 25

  /**
   * The strength of the suck force.
   */
  @Value("suck_strength")
  @Default
  var suckStrength: Double = 0.2

  /**
   * Whether to destroy blocks when the black hole is active.
   */
  @Value("destroy_blocks")
  @Default
  var destroyBlocks: Boolean = true

  /**
   * The sound to play when the black hole spawns.
   */
  @Value("spawn_sound")
  @Default
  var spawnSound: SoundEvent = SoundEvents.ENDER_DRAGON_GROWL

  /**
   * The sound to play when the black hole sucks in blocks.
   */
  @Value("suck_sound")
  @Default
  var suckSound: SoundEvent = SoundEvents.END_PORTAL_SPAWN

  /**
   * The amplitude of the pulse effect.
   */
  @Value("pulse_amplitude")
  @Default
  var pulseAmplitude: Float = 0.1f

  /**
   * Whether to affect entities.
   */
  @Value("affect_entities")
  @Default
  var affectEntities: Boolean = true

  /**
   * The force to apply to entities.
   */
  @Value("entity_suck_force")
  @Default
  var entitySuckForce: Double = 0.1

  /**
   * The frequency of the pulse effect.
   */
  @Value("pulse_frequency")
  @Default
  var pulseFrequency: Float = 0.2f

  /**
   * Whether the black hole is a electric black hole.
   */
  @Value("is_electric")
  @Default
  var electric = false

  /**
   * Runs the black hole event.
   */
  override fun BiomeEventContext.run() {
    val randomX = x + Random.nextDouble(-radius, radius)
    val randomZ = z + Random.nextDouble(-radius, radius)
    val highestBlock = world.getHighestBlockAt(randomX.toInt(), randomZ.toInt())
    if (highestBlock.type.isAir) {
      return
    }

    val level = level
    val spawnPos = Vec3(randomX, highestBlock.y.toDouble(), randomZ)
    val nearby = level.getEntitiesOfClass(
      BlackHoleEntity::class.java, AABB(
        spawnPos.x - radius * 2,
        spawnPos.y - radius * 2,
        spawnPos.z - radius * 2,
        spawnPos.x + radius * 2,
        spawnPos.y + radius * 2,
        spawnPos.z + radius * 2
      )
    )

    if (nearby.isNotEmpty()) {
      return
    }

    runSync {
      level.addFreshEntity(
        BlackHoleEntity(
          level,
          this@BlackHoleEvent,
          spawnPos,
          if (electric) ElectricBlackHoleBehavior else DefaultBlackHoleBehavior()
        )
      )
    }
  }
}
