package com.dfsek.terra.bukkit.events.impl

import com.dfsek.terra.bukkit.events.*
import org.bukkit.Bukkit
import org.bukkit.WeatherType
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask
import java.util.concurrent.ThreadLocalRandom
import kotlin.math.cos
import kotlin.math.sin

/** "terra:mypack/mypack/rusted_eden" -> "Rusted Eden" */
internal fun prettyBiome(id: String): String =
  id.substringAfterLast('/').substringAfter(':').split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }

/**
 * Base for events that last for a while: avoids stacking the same event on the same player, shows the announcement, runs [tick]
 * every [period] ticks and ends when the time runs out, when leaving the biome or on logout.
 */
abstract class TimedVisualEvent(id: String) : BaseBiomeEvent(id) {
  var durationMin = 60.0
  var durationMax = 120.0
  /** End when the player leaves the biome where the event started. */
  var endOnLeave = true
  open val period: Long = 2L

  override fun configure(node: RawNode) {
    val d = node.range("duration", durationMin, durationMax)
    durationMin = d.start; durationMax = d.endInclusive
    endOnLeave = node.bool("end-on-leave", true)
  }

  override fun BiomeEventContext.run() {
    if (!ActiveEvents.tryStart(player, id)) return
    val p = player
    val startBiome = biomeId
    val seconds = d(durationMin, durationMax).toInt().coerceAtLeast(1)
    announce.show(p, seconds, prettyBiome(startBiome))
    start(p)
    val totalTicks = seconds * 20L
    var elapsed = 0L
    var task: BukkitTask? = null
    task = Bukkit.getScheduler().runTaskTimer(BiomeEventScheduler.plugin, Runnable {
      elapsed += period
      val gone = !p.isOnline || elapsed >= totalTicks ||
        (endOnLeave && elapsed % 20L == 0L && getBiomeId(p) != startBiome)
      if (gone) {
        task?.cancel()
        runCatching { if (p.isOnline) stop(p) }
        ActiveEvents.finish(p, id)
        return@Runnable
      }
      tick(p, elapsed, totalTicks)
    }, period, period)
  }

  /** Start (main thread). */
  open fun start(player: Player) {}

  /** Every [period] ticks. */
  abstract fun tick(player: Player, elapsed: Long, total: Long)

  /** End: undo what [start] changed. */
  open fun stop(player: Player) {}

  protected fun d(min: Double, max: Double): Double = if (max <= min) min else ThreadLocalRandom.current().nextDouble(min, max)
}

// =====================================================================================================================
// STORM: local storm: weather only for the player, dense particles, wind, lightning and reduced visibility
// =====================================================================================================================

/**
 * ```yaml
 * - type: storm
 *   probability: 0.02
 *   global-cooldown: 30
 *   duration: { min: 60, max: 150 }
 *   weather: rain              # rain (rain/snow depending on the biome) | clear | none (leaves it alone)
 *   radius: 14                 # radius of the particles around the player
 *   particles:                 # each one: how many per second
 *     - { particle: "dust{color:[0.85,0.38,0.2],scale:2.5}", count: 120 }
 *     - { particle: white_ash, count: 60 }
 *   wind: { x: 0.8, z: 0.3 }   # particle drift (wind speed)
 *   sounds:                    # played in a loop
 *     - { id: minecraft:weather.rain, volume: 0.5, pitch: 0.6 }
 *   sound-interval: 4          # seconds between sound repeats
 *   lightning: { chance: 0.04, distance: { min: 30, max: 80 } }   # chance per second (cosmetic)
 *   visibility: darkness       # darkness | blindness | none
 *   conditions: { sky-visible: true }
 *   announce: { actionbar: "<#FF8A5C>A red sandstorm is approaching..." }
 * ```
 */
class StormEvent : TimedVisualEvent("storm") {
  var weather = "rain"
  var radius = 14.0
  var particles: List<ParticleSpec> = emptyList()
  var windX = 0.0
  var windZ = 0.0
  var sounds: List<SoundSpec> = emptyList()
  var soundInterval = 4
  var lightningChance = 0.0
  var lightningMin = 30.0
  var lightningMax = 80.0
  var visibility = "none"

  override fun configure(node: RawNode) {
    super.configure(node)
    weather = node.str("weather", "rain")!!.lowercase()
    radius = node.dbl("radius", 14.0)
    particles = ParticleSpec.list(node, "particles")
    node.node("wind")?.let { windX = it.dbl("x", 0.0); windZ = it.dbl("z", 0.0) }
    sounds = SoundSpec.list(node, "sounds")
    soundInterval = node.int("sound-interval", 4).coerceAtLeast(1)
    node.node("lightning")?.let { l ->
      lightningChance = l.dbl("chance", 0.0)
      val r = l.range("distance", 30.0, 80.0); lightningMin = r.start; lightningMax = r.endInclusive
    }
    visibility = node.str("visibility", "none")!!.lowercase()
  }

  override fun start(player: Player) {
    when (weather) {
      "rain" -> player.setPlayerWeather(WeatherType.DOWNFALL)
      "clear" -> player.setPlayerWeather(WeatherType.CLEAR)
    }
  }

  override fun tick(player: Player, elapsed: Long, total: Long) {
    // 6 s ramp in/out: the storm grows and fades instead of switching on/off
    val ramp = minOf(elapsed, total - elapsed).toDouble() / 120.0
    val intensity = ramp.coerceIn(0.15, 1.0)
    val loc = player.location
    val rnd = ThreadLocalRandom.current()
    for (spec in particles) {
      val perTick = spec.count * intensity * period / 20.0
      var n = perTick.toInt() + if (rnd.nextDouble() < perTick % 1) 1 else 0
      while (n-- > 0) {
        val x = loc.x + rnd.nextDouble(-radius, radius)
        val y = loc.y + rnd.nextDouble(-2.0, 8.0)
        val z = loc.z + rnd.nextDouble(-radius, radius)
        if (windX != 0.0 || windZ != 0.0) {
          // count 0 = "spread" becomes the direction: the particle flies off with the wind
          spec.options?.let { opts ->
            (player.world as org.bukkit.craftbukkit.CraftWorld).handle.sendParticles(
              (player as org.bukkit.craftbukkit.entity.CraftPlayer).handle, opts, true, true, x, y, z, 0, windX, 0.0, windZ, 0.6)
          }
        } else spec.showTo(player, x, y, z, 1, 0.0)
      }
    }
    if (elapsed % 20L == 0L) {
      val second = (elapsed / 20L).toInt()
      if (sounds.isNotEmpty() && second % soundInterval == 0) sounds.forEach { it.playTo(player, loc) }
      if (lightningChance > 0 && rnd.nextDouble() < lightningChance * intensity) {
        val at = player.ringPoint(lightningMin, lightningMax)
        at.y = player.world.getHighestBlockYAt(at).toDouble() + 1
        player.world.strikeLightningEffect(at)
      }
      if (visibility != "none") {
        val type = if (visibility == "blindness") PotionEffectType.BLINDNESS else PotionEffectType.DARKNESS
        player.addPotionEffect(PotionEffect(type, 60, 0, true, false, false))
      }
    }
  }

  override fun stop(player: Player) {
    if (weather != "none") player.resetPlayerWeather()
    if (visibility == "blindness") player.removePotionEffect(PotionEffectType.BLINDNESS)
    if (visibility == "darkness") player.removePotionEffect(PotionEffectType.DARKNESS)
  }
}

// =====================================================================================================================
// AURORA: curtains of colored light rippling in the sky (dust particles, only for the player)
// =====================================================================================================================

/**
 * ```yaml
 * - type: aurora
 *   probability: 0.03
 *   global-cooldown: 60
 *   duration: { min: 90, max: 240 }
 *   colors: [0x3DFF9A, 0x37E8FF, 0xB06BFF]   # gradient along the curtain
 *   height: 70                 # how many blocks above the player
 *   width: 90                  # length of each band
 *   bands: 2                   # how many bands
 *   curtain: 10                # curtain height (blocks)
 *   scale: 3.0                 # size of each particle
 *   speed: 1.0                 # ripple speed
 *   sounds: [ { id: minecraft:block.amethyst_block.resonate, volume: 0.3, pitch: 0.5 } ]
 *   sound-interval: 20
 *   conditions: { time: night, sky-visible: true }
 * ```
 */
class AuroraEvent : TimedVisualEvent("aurora") {
  override val period: Long = 4L
  var colors: List<Int> = listOf(0x3DFF9A, 0x37E8FF, 0xB06BFF)
  var height = 70.0
  var width = 90.0
  var bands = 2
  var curtain = 10.0
  var scale = 3.0
  var speed = 1.0
  var sounds: List<SoundSpec> = emptyList()
  var soundInterval = 20
  /** particle per color (pre-built) */
  private var palette: List<ParticleSpec> = emptyList()
  /** orientation drawn per event (the bands cross the sky at different angles) */
  private val angles = it.unimi.dsi.fastutil.objects.Object2DoubleOpenHashMap<java.util.UUID>()

  override fun configure(node: RawNode) {
    super.configure(node)
    if (node["colors"] is List<*>) colors = (node["colors"] as List<*>).mapNotNull { (it as? Number)?.toInt() ?: it?.toString()?.removePrefix("#")?.removePrefix("0x")?.toIntOrNull(16) }
    height = node.dbl("height", 70.0)
    width = node.dbl("width", 90.0)
    bands = node.int("bands", 2).coerceIn(1, 5)
    curtain = node.dbl("curtain", 10.0)
    scale = node.dbl("scale", 3.0).coerceIn(0.5, 4.0)
    speed = node.dbl("speed", 1.0)
    sounds = SoundSpec.list(node, "sounds")
    soundInterval = node.int("sound-interval", 20).coerceAtLeast(1)
    palette = colors.ifEmpty { listOf(0x3DFF9A) }.map { c ->
      val r = (c shr 16 and 255) / 255.0; val g = (c shr 8 and 255) / 255.0; val b = (c and 255) / 255.0
      ParticleSpec("dust{color:[${"%.3f".format(java.util.Locale.ROOT, r)},${"%.3f".format(java.util.Locale.ROOT, g)},${"%.3f".format(java.util.Locale.ROOT, b)}],scale:$scale}")
    }
  }

  override fun start(player: Player) {
    angles.put(player.uniqueId, ThreadLocalRandom.current().nextDouble(0.0, Math.PI))
  }

  override fun tick(player: Player, elapsed: Long, total: Long) {
    val fade = (minOf(elapsed, total - elapsed).toDouble() / 200.0).coerceIn(0.0, 1.0) // 10 s fade
    if (fade <= 0.05) return
    val loc = player.location
    val ang = angles.getDouble(player.uniqueId)
    val dirX = cos(ang); val dirZ = sin(ang)        // along the band
    val sideX = -dirZ; val sideZ = dirX              // perpendicular (ripple)
    val t = elapsed / 20.0 * speed
    val rnd = ThreadLocalRandom.current()
    val step = 3.0
    for (band in 0 until bands) {
      val offset = (band - (bands - 1) / 2.0) * 18.0
      var s = -width / 2
      while (s <= width / 2) {
        if (rnd.nextDouble() < fade) {
          val wave = sin(s * 0.06 + t + band) * 9.0 + sin(s * 0.023 - t * 0.6) * 5.0
          val x = loc.x + dirX * s + sideX * (wave + offset)
          val z = loc.z + dirZ * s + sideZ * (wave + offset)
          val top = loc.y + height + sin(s * 0.04 + t * 0.5) * 4.0
          val colorIdx = (((s + width / 2) / width) * (palette.size - 1) + band * 0.5).toInt().coerceIn(0, palette.size - 1)
          val spec = palette[colorIdx]
          // curtain: denser at the top, sparser at the bottom
          var h = 0.0
          while (h < curtain) {
            if (rnd.nextDouble() > h / curtain * 0.8) spec.showTo(player, x, top - h, z, 1, 0.4)
            h += 2.0
          }
        }
        s += step
      }
    }
    if (elapsed % 20L == 0L && sounds.isNotEmpty() && (elapsed / 20L) % soundInterval == 0L) sounds.forEach { it.playTo(player, loc) }
  }

  override fun stop(player: Player) {
    angles.removeDouble(player.uniqueId)
  }
}

// =====================================================================================================================
// AMBIENT BURST: a one-off sound and effect in the distance (bell, howl, crackling radio, flurry of sparks...)
// =====================================================================================================================

/**
 * ```yaml
 * - type: ambient_burst
 *   probability: 0.04
 *   player-cooldown: 30
 *   distance: { min: 12, max: 40 }     # where the sound originates, around the player
 *   height: { min: 0, max: 10 }
 *   sounds:                            # picks ONE per burst
 *     - { id: minecraft:block.bell.use, volume: 2.0, pitch: 0.6 }
 *     - { id: minecraft:block.amethyst_block.chime, volume: 1.5, pitch: 0.8 }
 *   particles:                         # all of them, at the same point as the sound
 *     - { particle: end_rod, count: 12, spread: 0.6, speed: 0.02 }
 *   repeat: { count: 3, interval: 30 } # repeats N times, every X ticks (e.g. a bell ringing 3x)
 * ```
 */
class AmbientBurstEvent : BaseBiomeEvent("ambient_burst") {
  var distMin = 12.0
  var distMax = 40.0
  var hMin = 0.0
  var hMax = 8.0
  var sounds: List<SoundSpec> = emptyList()
  var particles: List<ParticleSpec> = emptyList()
  var repeatCount = 1
  var repeatInterval = 20L
  private var announced = false

  // a light condition reads the light engine, and an announcement can open a boss bar: those stay on the main thread
  override val offMain get() = !announced && conditions.lightMin <= 0 && conditions.lightMax >= 15

  override fun configure(node: RawNode) {
    announced = node.node("announce") != null
    val d = node.range("distance", 12.0, 40.0); distMin = d.start; distMax = d.endInclusive
    val h = node.range("height", 0.0, 8.0); hMin = h.start; hMax = h.endInclusive
    sounds = SoundSpec.list(node, "sounds")
    particles = ParticleSpec.list(node, "particles")
    node.node("repeat")?.let { repeatCount = it.int("count", 1).coerceIn(1, 20); repeatInterval = it.int("interval", 20).toLong().coerceAtLeast(1) }
  }

  override fun BiomeEventContext.run() {
    val p = player
    val at = p.ringPoint(distMin, distMax)
    at.y = p.location.y + (hMin..hMax).random()
    val sound = sounds.pickRandom()
    if (announced) announce.show(p, 0, prettyBiome(biomeId))
    for (i in 0 until repeatCount) Ambience.run(i * repeatInterval) {
      if (p.isOnline && p.world == at.world) {
        sound?.playTo(p, at)
        particles.forEach { it.showTo(p, at.x, at.y, at.z) }
      }
    }
  }
}
