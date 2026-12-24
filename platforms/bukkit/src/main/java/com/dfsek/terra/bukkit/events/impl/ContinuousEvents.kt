package com.dfsek.terra.bukkit.events.impl

import com.dfsek.terra.bukkit.events.*
import it.unimi.dsi.fastutil.objects.Object2DoubleOpenHashMap
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import net.minecraft.world.entity.EquipmentSlot
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.WeatherType
import org.bukkit.entity.EntityType
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Monster
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun Player.isPlaying() = gameMode == GameMode.SURVIVAL || gameMode == GameMode.ADVENTURE

// =====================================================================================================================
// POTION: potion effects while in the biome
// =====================================================================================================================

/**
 * ```yaml
 * - type: potion
 *   effects:
 *     - { effect: night_vision, amplifier: 0, particles: false, icon: false }
 *     - { effect: slowness, amplifier: 1 }
 *   protection-tag: swamp_boots_tag   # optional: a helmet with this tag ignores the event
 * ```
 * The effects are infinite and are only removed on leaving if they are still "ours" (infinite, same level),
 * so a potion the player drank is not erased. If they drink milk, it is reapplied within 1s.
 */
class PotionEvent : LingeringEvent("potion") {
  class Spec(val type: PotionEffectType, val amplifier: Int, val ambient: Boolean, val particles: Boolean, val icon: Boolean) {
    fun create() = PotionEffect(type, PotionEffect.INFINITE_DURATION, amplifier, ambient, particles, icon)
  }

  var effects: List<Spec> = emptyList()
  var protectionTag: String? = null

  override fun configureLingering(node: RawNode) {
    protectionTag = node.str("protection-tag")
    effects = node.nodes("effects").ifEmpty { if (node.containsKey("effect")) listOf(node) else emptyList() }.mapNotNull { n ->
      val name = n.str("effect") ?: return@mapNotNull null
      val type = NamespacedKey.fromString(name.lowercase())?.let { Registry.EFFECT.get(it) }
        ?: return@mapNotNull null.also { Bukkit.getLogger().warning("[BiomeEvents] unknown effect \"$name\"") }
      Spec(type, n.int("amplifier", 0).coerceIn(0, 255), n.bool("ambient", true), n.bool("particles", false), n.bool("icon", true))
    }
  }

  override fun onTick(player: Player, ticks: Int) {
    if (ticks % 20 != 0) return
    val protected = player.helmetHasTag(protectionTag)
    for (s in effects) {
      val cur = player.getPotionEffect(s.type)
      val ours = cur != null && cur.isInfinite && cur.amplifier == s.amplifier
      if (protected) { if (ours) player.removePotionEffect(s.type) }
      else if (cur == null || (cur.amplifier < s.amplifier)) player.addPotionEffect(s.create())
    }
  }

  override fun onStop(player: Player) {
    for (s in effects) {
      val cur = player.getPotionEffect(s.type) ?: continue
      if (cur.isInfinite && cur.amplifier == s.amplifier) player.removePotionEffect(s.type)
    }
  }
}

// =====================================================================================================================
// OXYGEN: air runs out outside water; a helmet with a tag protects
// =====================================================================================================================

/**
 * ```yaml
 * - type: oxygen
 *   drain: 20                  # air lost per second (the player's maximum is 300 -> 15s)
 *   refill: 60                 # air regained per second with the helmet
 *   damage: 2                  # damage per second without air
 *   protection-tag: oxygen_helmet
 *   message: "<#9AD8FF>The air is thin here..."   # action bar when out of air
 * ```
 * Underwater, vanilla takes over. On leaving the biome, air refills normally.
 */
class OxygenEvent : LingeringEvent("oxygen") {
  var drain = 20.0
  var refill = 60.0
  var damage = 2.0
  var protectionTag: String? = "oxygen_protection"
  var message = ""

  private val air = Object2DoubleOpenHashMap<UUID>()

  override fun configureLingering(node: RawNode) {
    drain = node.dbl("drain", 20.0).coerceAtLeast(0.0)
    refill = node.dbl("refill", 60.0).coerceAtLeast(0.0)
    damage = node.dbl("damage", 2.0)
    protectionTag = node.str("protection-tag", "oxygen_protection")
    message = node.str("message", "")!!
  }

  override fun onStart(player: Player) { air[player.uniqueId] = player.remainingAir.toDouble() }

  override fun onTick(player: Player, ticks: Int) {
    if (!player.isPlaying()) return
    if (player.isInWater) { air[player.uniqueId] = player.remainingAir.toDouble(); return }
    val max = player.maximumAir.toDouble()
    var cur = air[player.uniqueId] ?: player.remainingAir.toDouble()
    cur = if (player.helmetHasTag(protectionTag)) (cur + refill / 20.0).coerceAtMost(max) else (cur - drain / 20.0).coerceAtLeast(0.0)
    air[player.uniqueId] = cur
    player.remainingAir = cur.toInt()
    if (cur <= 0.0 && ticks % 20 == 0) {
      player.damage(damage)
      if (message.isNotEmpty()) player.actionBar(message)
    }
  }

  override fun onStop(player: Player) { air.remove(player.uniqueId) }
  override fun onQuit(uuid: UUID) { air.remove(uuid) }
}

// =====================================================================================================================
// WIND: wind pushing the player, with gusts
// =====================================================================================================================

/**
 * ```yaml
 * - type: wind
 *   direction: 90          # degrees (0 = south/+Z, 90 = west/-X, 180 = north, 270 = east)
 *   variance: 30           # the wind oscillates by +/- degrees over the day
 *   strength: 0.03         # blocks/tick added to the velocity
 *   gust-period: 6         # seconds of one gust cycle
 *   shelter: true          # no push under a roof
 *   glide-multiplier: 2.5  # stronger while gliding with an elytra
 *   particles: [ { particle: cloud, count: 1, spread: 0.3 } ]
 * ```
 */
class WindEvent : LingeringEvent("wind") {
  var direction = 90.0
  var variance = 30.0
  var strength = 0.03
  var gustPeriod = 6.0
  var shelter = true
  var glideMultiplier = 2.5
  var particles: List<ParticleSpec> = emptyList()

  override fun configureLingering(node: RawNode) {
    direction = node.dbl("direction", 90.0)
    variance = node.dbl("variance", 30.0)
    strength = node.dbl("strength", 0.03).coerceIn(0.0, 1.0)
    gustPeriod = node.dbl("gust-period", 6.0).coerceAtLeast(0.5)
    shelter = node.bool("shelter", true)
    glideMultiplier = node.dbl("glide-multiplier", 2.5)
    particles = ParticleSpec.list(node, "particles")
  }

  override fun onTick(player: Player, ticks: Int) {
    val loc = player.location
    val angle = Math.toRadians(direction + variance * sin(player.world.fullTime / 1200.0))
    val dir = Vector(-sin(angle), 0.0, cos(angle))

    if (particles.isNotEmpty() && ticks % 4 == 0) {
      val p = player.ringPoint(2.0, 8.0).add(dir.clone().multiply(-4.0)).add(0.0, 1.0 + Math.random() * 2, 0.0)
      particles.pickRandom()?.showTo(player, p.x, p.y, p.z)
    }

    if (!player.isPlaying() || player.isFlying || player.isInsideVehicle) return
    if (shelter && player.world.getHighestBlockYAt(loc) > loc.blockY + 1) return
    val gust = 0.55 + 0.45 * sin(ticks * 2 * PI / (gustPeriod * 20))
    var force = strength * gust
    if (player.isGliding) force *= glideMultiplier
    player.velocity = player.velocity.add(dir.multiply(force))
  }
}

// =====================================================================================================================
// MOB_BUFF: mobs near the player in the biome receive attributes
// =====================================================================================================================

/**
 * ```yaml
 * - type: mob_buff
 *   radius: 24
 *   entities: [zombie, skeleton]   # empty = every Monster
 *   modifiers:
 *     - { attribute: max_health, amount: 0.5, operation: add_multiplied_base }
 *     - { attribute: movement_speed, amount: 0.2, operation: add_multiplied_base }
 *   glow: false
 *   conditions: { time: night }
 * ```
 * Transient: nothing is saved on the mob. If it leaves the radius (x1.5) or the player leaves the effect, the buff is removed.
 */
class MobBuffEvent : LingeringEvent("mob_buff") {
  var radius = 24.0
  var entities: Set<EntityType> = emptySet()
  var modifiers: List<AttributeMod> = emptyList()
  var glow = false
  val key = uniqueKey("biome_mob_buff")

  private val buffed = Object2ObjectOpenHashMap<UUID, ObjectOpenHashSet<LivingEntity>>()

  override fun configureLingering(node: RawNode) {
    radius = node.dbl("radius", 24.0).coerceIn(1.0, 96.0)
    entities = node.strings("entities").mapNotNull { n ->
      NamespacedKey.fromString(n.lowercase())?.let { Registry.ENTITY_TYPE.get(it) }
    }.toSet()
    modifiers = AttributeMod.parseList(node)
    glow = node.bool("glow", false)
  }

  private fun matches(e: LivingEntity) = e !is Player && (if (entities.isEmpty()) e is Monster else e.type in entities)

  override fun onTick(player: Player, ticks: Int) {
    if (ticks % 20 != 0) return
    val set = buffed.getOrPut(player.uniqueId) { ObjectOpenHashSet() }
    val far = radius * 1.5
    set.removeIf { e ->
      val gone = !e.isValid || e.world != player.world || e.location.distanceSquared(player.location) > far * far
      if (gone) unbuff(e)
      gone
    }
    for (e in player.getNearbyEntities(radius, radius, radius)) {
      if (e !is LivingEntity || !matches(e)) continue
      AttributeMod.apply(e, key, modifiers)
      if (set.add(e)) {
        // max health increased: starts full
        e.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH)?.let { e.health = it.value }
        if (glow) e.isGlowing = true
      }
    }
  }

  private fun unbuff(e: LivingEntity) {
    if (!e.isValid) return
    AttributeMod.remove(e, key, modifiers)
    e.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH)?.let { if (e.health > it.value) e.health = it.value }
    if (glow) e.isGlowing = false
  }

  override fun onStop(player: Player) { buffed.remove(player.uniqueId)?.forEach(::unbuff) }
  override fun onQuit(uuid: UUID) { buffed.remove(uuid)?.forEach(::unbuff) }
}

// =====================================================================================================================
// TIME_DILATION: time/weather only for the player inside the biome
// =====================================================================================================================

/**
 * ```yaml
 * - type: time_dilation
 *   time: midnight      # number (0-24000) or day | noon | dusk | night | midnight | dawn
 *   freeze: true        # true = frozen at that time; false = starts there and keeps running
 *   weather: rain       # clear | rain (optional)
 *   smooth: 100         # transition ticks on entering and leaving (0 = instant)
 *   # or separately:
 *   # smooth: { in: 100, out: 60, easing: ease_in_out }   # linear | ease_in | ease_out | ease_in_out
 * ```
 * The transition takes the shortest path around the clock (the sun never goes all the way around).
 * On leaving, it smoothly returns to the world's time; re-entering midway continues from where it is.
 */
class TimeDilationEvent : LingeringEvent("time_dilation") {
  var time: Long? = null
  var freeze = true
  var weather: WeatherType? = null
  var smoothIn = 0
  var smoothOut = 0
  var easing: (Double) -> Double = ::easeInOut

  /** Ongoing transitions per player (entering and leaving). */
  private val fading = Object2ObjectOpenHashMap<UUID, Fade>()

  private class Fade(val from: Long, val duration: Int, val toWorld: Boolean, var tick: Int = 0, var task: org.bukkit.scheduler.BukkitTask? = null)

  override fun configureLingering(node: RawNode) {
    time = node.str("time")?.lowercase()?.let {
      when (it) {
        "day" -> 1000L; "noon" -> 6000L; "dusk", "sunset" -> 12000L; "night" -> 13000L
        "midnight" -> 18000L; "dawn", "sunrise" -> 23000L
        else -> it.toLongOrNull()
      }
    }
    freeze = node.bool("freeze", true)
    weather = when (node.str("weather")?.lowercase()) {
      "clear" -> WeatherType.CLEAR
      "rain", "downfall", "thunder" -> WeatherType.DOWNFALL
      else -> null
    }
    val s = node.node("smooth")
    if (s != null) {
      smoothIn = s.int("in", 0).coerceIn(0, 2400)
      smoothOut = s.int("out", smoothIn).coerceIn(0, 2400)
      easing = when (s.str("easing", "ease_in_out")!!.lowercase()) {
        "linear" -> { t -> t }
        "ease_in" -> { t -> t * t }
        "ease_out" -> { t -> 1 - (1 - t) * (1 - t) }
        else -> ::easeInOut
      }
    } else {
      smoothIn = node.int("smooth", 0).coerceIn(0, 2400); smoothOut = smoothIn
    }
  }

  /** Target time now (moves along if `freeze: false`). */
  private fun target(player: Player, elapsed: Int): Long = if (freeze) time!! else time!! + elapsed

  /** Interpolates from [from] to [to] along the shortest path around the clock. */
  private fun lerpClock(from: Long, to: Long, t: Double): Long {
    var delta = Math.floorMod(to - from, 24000L)
    if (delta > 12000L) delta -= 24000L
    return Math.floorMod(from + (delta * t).toLong(), 24000L)
  }

  /** Time of day the player is currently seeing. */
  private fun shownTime(player: Player) = Math.floorMod(player.playerTime, 24000L)

  private fun applyFinal(player: Player) {
    val t = time ?: return
    if (freeze) player.setPlayerTime(t, false)
    else player.setPlayerTime(Math.floorMod(t - player.world.time, 24000L), true)
  }

  override fun onStart(player: Player) {
    weather?.let { player.setPlayerWeather(it) }
    if (time == null) return
    // re-entered during the exit: continues from the current time
    fading.remove(player.uniqueId)?.task?.cancel()
    if (smoothIn <= 0) { applyFinal(player); return }
    fading[player.uniqueId] = Fade(shownTime(player), smoothIn, toWorld = false)
  }

  override fun onTick(player: Player, ticks: Int) {
    val f = fading[player.uniqueId] ?: return
    if (f.toWorld) return
    f.tick++
    if (f.tick >= f.duration) { fading.remove(player.uniqueId); applyFinal(player); return }
    player.setPlayerTime(lerpClock(f.from, target(player, f.tick), easing(f.tick.toDouble() / f.duration)), false)
  }

  override fun onStop(player: Player) {
    if (weather != null) player.resetPlayerWeather()
    if (time == null) return
    fading.remove(player.uniqueId)?.task?.cancel()
    if (smoothOut <= 0) { player.resetPlayerTime(); return }
    // the exit runs outside the LingerTracker (the effect has already ended)
    val f = Fade(shownTime(player), smoothOut, toWorld = true)
    fading[player.uniqueId] = f
    f.task = Bukkit.getScheduler().runTaskTimer(BiomeEventScheduler.plugin, Runnable {
      if (!player.isOnline) { f.task?.cancel(); fading.remove(player.uniqueId, f); return@Runnable }
      f.tick++
      if (f.tick >= f.duration) {
        f.task?.cancel(); fading.remove(player.uniqueId, f); player.resetPlayerTime(); return@Runnable
      }
      val worldTime = Math.floorMod(player.world.time, 24000L)
      player.setPlayerTime(lerpClock(f.from, worldTime, easing(f.tick.toDouble() / f.duration)), false)
    }, 1L, 1L)
  }

  override fun onQuit(uuid: UUID) { fading.remove(uuid)?.task?.cancel() }
}

private fun easeInOut(t: Double) = if (t < 0.5) 2 * t * t else 1 - Math.pow(-2 * t + 2, 2.0) / 2
