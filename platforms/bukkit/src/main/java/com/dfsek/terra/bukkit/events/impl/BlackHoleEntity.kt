package com.dfsek.terra.bukkit.events.impl

import com.dfsek.terra.bukkit.world.block.data.*
import net.minecraft.core.particles.*
import net.minecraft.server.level.*
import net.minecraft.sounds.*
import net.minecraft.world.entity.*
import net.minecraft.world.level.block.*
import net.minecraft.world.level.block.state.*
import net.minecraft.world.phys.*
import org.bukkit.*
import org.bukkit.util.*
import org.joml.AxisAngle4f
import org.joml.Vector3f
import java.lang.Math
import kotlin.math.*
import kotlin.random.*

/**
 * Configuration for the black hole entity.
 */
data class BlackHoleConfig(
  val radius: Double = 10.0,
  val suckRadius: Double = 5.0,
  val durationTicks: Int = 20 * 30,
  val blackHoleBlock: Block = Blocks.OBSIDIAN,
  val particleCount: Int = 50,
  val suckStrength: Double = 0.2,
  val destroyBlocks: Boolean = true,
  val spawnSound: SoundEvent = SoundEvents.ENDER_DRAGON_GROWL,
  val suckSound: SoundEvent = SoundEvents.END_PORTAL_SPAWN,
  val pulseAmplitude: Float = 0.1f,
  val affectEntities: Boolean = true,
  val entitySuckForce: Double = 0.1,
  val pulseFrequency: Float = 0.2f
)

/**
 * Interface for custom behaviors of the black hole.
 */
interface BlackHoleBehavior {

  /**
   * Emits particles around the black hole.
   */
  fun emitParticles(blackHole: BlackHoleEntity)

  /**
   * Sucks nearbies blocks or entities around the black hole.
   */
  fun suckNearby(blackHole: BlackHoleEntity)

  /**
   * Plays sounds for the black hole.
   */
  fun playSounds(blackHole: BlackHoleEntity)
}

/**
 * Default behavior for the black hole.
 */
open class DefaultBlackHoleBehavior : BlackHoleBehavior {
  override fun emitParticles(blackHole: BlackHoleEntity) {
    val level = blackHole.level() as? ServerLevel ?: return
    repeat(blackHole.event.particleCount) {
      val angle = Random.nextDouble() * Math.PI * 2
      val radius = Random.nextDouble() * blackHole.event.suckRadius
      val x = blackHole.x + radius * cos(angle)
      val z = blackHole.z + radius * sin(angle)
      val y = blackHole.y + Random.nextDouble(-1.0, 1.0)
      val spiralOffset = Random.nextDouble() * 0.5
      level.sendParticles(
        ParticleTypes.DUST_PLUME, x + spiralOffset, y, z + spiralOffset, 1, 0.05, 0.05, 0.05, 0.1
      )
    }
  }

  override fun suckNearby(blackHole: BlackHoleEntity) {
    val level = blackHole.level() as? ServerLevel ?: return
    val center = blackHole.blockPosition()
    val suckRadius = blackHole.event.suckRadius
    val radiusInt = suckRadius.toInt()

    for (x in -radiusInt..radiusInt) {
      for (y in -radiusInt..radiusInt) {
        for (z in -radiusInt..radiusInt) {
          val pos = center.offset(x, y, z)
          val distanceSq = pos.distSqr(center)
          if (distanceSq > suckRadius * suckRadius) {
            continue
          }

          val state = level.getBlockState(pos)
          if (state.isAir) {
            continue
          }

          val chance = 1.0 - (sqrt(distanceSq) / suckRadius)
          if (Random.nextDouble() > chance) {
            continue
          }

          if (blackHole.event.destroyBlocks) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3)
          }

          level.addFreshEntity(SuckedBlockEntity(level, blackHole, state, Vec3.atCenterOf(pos)))
        }
      }
    }

    if (blackHole.event.affectEntities) {
      level.getEntitiesOfClass(LivingEntity::class.java, blackHole.boundingBox.inflate(suckRadius)) { true }.forEach { entity ->
          val direction = Vec3(blackHole.x - entity.x, blackHole.y - entity.y, blackHole.z - entity.z).normalize()
          entity.deltaMovement = entity.deltaMovement.add(direction.scale(blackHole.event.entitySuckForce))
        }
    }
  }

  override fun playSounds(blackHole: BlackHoleEntity) {
    val level = blackHole.level() as? ServerLevel ?: return
    level.playSound(null, blackHole.blockPosition(), blackHole.event.suckSound, SoundSource.AMBIENT, 0.5f, 0.1f)
  }
}

/**
 * Represents a black hole behavior that emits electric sparks and strikes lightning.
 */
object ElectricBlackHoleBehavior : DefaultBlackHoleBehavior() {
  override fun emitParticles(blackHole: BlackHoleEntity) {
    super.emitParticles(blackHole)
    val level = blackHole.level() as? ServerLevel ?: return
    repeat(blackHole.event.particleCount / 3) {
      level.sendParticles(ParticleTypes.ELECTRIC_SPARK, blackHole.x, blackHole.y + Random.nextDouble(), blackHole.z, 2, 1.0, 1.0, 1.0, 0.3)
    }
  }

  override fun suckNearby(blackHole: BlackHoleEntity) {
    super.suckNearby(blackHole)
    if (Random.nextDouble() < 0.3) {
      val level = blackHole.level() as? ServerLevel ?: return
      level.world.strikeLightning(Location(level.world, blackHole.x, blackHole.y, blackHole.z))
    }
  }

  override fun playSounds(blackHole: BlackHoleEntity) {
    val level = blackHole.level() as? ServerLevel ?: return
    level.playSound(null, blackHole.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 0.3f, 0.5f)
  }
}

/**
 * Main entity for the black hole.
 */
open class BlackHoleEntity(
  level: ServerLevel, val event: BlackHoleEvent, pos: Vec3, val behavior: BlackHoleBehavior = DefaultBlackHoleBehavior()
) : Display.BlockDisplay(net.minecraft.world.entity.EntityTypes.BLOCK_DISPLAY, level) {

  var age = 0

  init {
    setPos(pos)
    blockState = event.blackHoleBlock.let { (it as BukkitBlockState).asNms() }
    updateTransformation()
    transformationInterpolationDuration = 5
    transformationInterpolationDelay = -1
    level.playSound(null, blockPosition(), event.spawnSound, SoundSource.AMBIENT, 2f, 0.5f)
  }

  /**
   * Main tick method for the black hole.
   */
  override fun tick() {
    super.tick()
    age++
    if (age >= event.durationTicks) {
      explode()
      discard()
      return
    }

    updateTransformation()
    if (age % 5 == 0) behavior.suckNearby(this)
    if (age % 20 == 0) behavior.playSounds(this)
    behavior.emitParticles(this)
  }

  /**
   * Updates the transformation with rotation and pulsations.
   */
  open fun updateTransformation() {
    val rotationAngle = getRotationAngle(age)
    val baseScale = 2f
    val pulse = baseScale + event.pulseAmplitude * sin(age * event.pulseFrequency)
    setBukkitTransformation(
      Transformation(
        Vector3f(-0.5f, -0.5f, -0.5f), AxisAngle4f(rotationAngle, 0f, 1f, 0f), Vector3f(pulse, pulse, pulse), AxisAngle4f(0f, 0f, 0f, 0f)
      )
    )
  }

  /**
   * Calculates the rotation angle with acceleration (non-linear).
   */
  protected open fun getRotationAngle(age: Int): Float {
    return (age * 0.1f) + (age / 10f)
  }

  /**
   * Explodes the black hole.
   */
  private fun explode() {
    val level = level() as? ServerLevel ?: return
    repeat(25) {
      level.sendParticles(
        ParticleTypes.EXPLOSION,
        x + Random.nextDouble(-event.suckRadius, event.suckRadius),
        y + Random.nextDouble(-2.0, 2.0),
        z + Random.nextDouble(-event.suckRadius, event.suckRadius),
        1,
        0.0,
        0.0,
        0.0,
        0.0
      )
    }
  }
}

/**
 * Sucked block entity that moves towards the black hole.
 */
class SuckedBlockEntity(level: ServerLevel, val blackHole: BlackHoleEntity, blockState: BlockState, startPos: Vec3) :
  Display.BlockDisplay(net.minecraft.world.entity.EntityTypes.BLOCK_DISPLAY, level) {

  var ticks = 0
  val maxTicks = 20
  val start = startPos
  val randomRotationAxis: Vector3f = Vector3f(Random.nextFloat(), Random.nextFloat(), Random.nextFloat()).normalize()

  init {
    setPos(start)
    setBlockState(blockState)
    updateTransformation(0f)
  }

  override fun tick() {
    super.tick()
    ticks++
    if (ticks >= maxTicks || blackHole.isRemoved) {
      discard()
      return
    }

    val progress = ticks.toFloat() / maxTicks
    val easedProgress = easeInOutQuad(progress)
    val target = Vec3(blackHole.x, blackHole.y, blackHole.z)
    val curveOffset = sin(easedProgress * Math.PI).toFloat() * 0.5f
    val newPos = start.lerp(target, easedProgress.toDouble()).add(0.0, curveOffset.toDouble(), 0.0)
    val scale = 1.0f - (easedProgress * 0.9f)
    updateTransformation(easedProgress)
    setPos(newPos)
  }

  /**
   * Updates the transformation of the block display entity.
   */
  private fun updateTransformation(progress: Float) {
    val scale = 1.0f - (progress * 0.9f)
    setBukkitTransformation(
      Transformation(
        Vector3f(0f, 0f, 0f),
        AxisAngle4f(progress * 10f, randomRotationAxis.x, randomRotationAxis.y, randomRotationAxis.z),
        Vector3f(scale, scale, scale),
        AxisAngle4f(0f, 0f, 0f, 0f)
      )
    )
  }

  /**
   * Easing function for smooth animation.
   */
  private fun easeInOutQuad(t: Float): Float {
    return if (t < 0.5f) 2 * t * t else 1 - (-2 * t + 2).pow(2f) / 2
  }
}

/**
 * Sets the transformation for a BlockDisplay entity.
 */
fun Display.BlockDisplay.setBukkitTransformation(transformation: Transformation) {
  val handle = bukkitEntity
  if (handle is org.bukkit.entity.BlockDisplay) {
    handle.transformation = transformation
  }
}
