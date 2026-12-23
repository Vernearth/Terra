package com.dfsek.terra.bukkit.events

import com.mojang.brigadier.StringReader
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.Component
import net.kyori.adventure.title.Title
import net.minecraft.commands.arguments.ParticleArgument
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.server.MinecraftServer
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.SoundCategory
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player
import java.time.Duration
import java.util.concurrent.ThreadLocalRandom

// =====================================================================================================================
// Reading the raw YAML node (visual events read their own config from here, after the default loader)
// =====================================================================================================================

typealias RawNode = Map<String, Any?>

@Suppress("UNCHECKED_CAST")
fun RawNode.node(key: String): RawNode? = this[key] as? Map<String, Any?>

@Suppress("UNCHECKED_CAST")
fun RawNode.nodes(key: String): List<RawNode> = when (val v = this[key]) {
  is List<*> -> v.filterIsInstance<Map<String, Any?>>()
  is Map<*, *> -> listOf(v as Map<String, Any?>)
  else -> emptyList()
}

fun RawNode.str(key: String, def: String? = null): String? = this[key]?.toString() ?: def
fun RawNode.int(key: String, def: Int): Int = (this[key] as? Number)?.toInt() ?: this[key]?.toString()?.toIntOrNull() ?: def
fun RawNode.dbl(key: String, def: Double): Double = (this[key] as? Number)?.toDouble() ?: this[key]?.toString()?.toDoubleOrNull() ?: def
fun RawNode.bool(key: String, def: Boolean): Boolean = (this[key] as? Boolean) ?: this[key]?.toString()?.toBooleanStrictOrNull() ?: def
fun RawNode.strings(key: String): List<String> = when (val v = this[key]) {
  is List<*> -> v.mapNotNull { it?.toString() }
  null -> emptyList()
  else -> listOf(v.toString())
}

/** `{ min: a, max: b }` or a single number. */
fun RawNode.range(key: String, defMin: Double, defMax: Double): ClosedFloatingPointRange<Double> {
  val v = this[key]
  if (v is Number) return v.toDouble()..v.toDouble()
  val n = node(key) ?: return defMin..defMax
  val min = n.dbl("min", defMin)
  return min..n.dbl("max", min.coerceAtLeast(defMax))
}

fun ClosedFloatingPointRange<Double>.random(): Double =
  if (endInclusive <= start) start else ThreadLocalRandom.current().nextDouble(start, endInclusive)

// =====================================================================================================================
// Conditions
// =====================================================================================================================

/**
 * Conditions common to all events (`conditions:` in the event's YAML):
 * ```yaml
 * conditions:
 *   time: night          # day | night | dusk | dawn | any
 *   weather: clear       # clear | rain | thunder | any
 *   y: { min: 60, max: 320 }
 *   sky-visible: true    # only with open sky above the player
 *   light: { min: 0, max: 7 }
 *   gamemode: [SURVIVAL, ADVENTURE]
 *   permission: myplugin.events.storm
 *   worlds: [world]
 * ```
 */
class EventConditions {
  var time = "any"
  var weather = "any"
  var yMin = Int.MIN_VALUE
  var yMax = Int.MAX_VALUE
  var skyVisible: Boolean? = null
  var lightMin = 0
  var lightMax = 15
  var gamemodes: Set<GameMode> = emptySet()
  var permission: String? = null
  var worlds: Set<String> = emptySet()

  fun test(player: Player): Boolean {
    val world = player.world
    if (worlds.isNotEmpty() && world.name !in worlds) return false
    if (gamemodes.isNotEmpty() && player.gameMode !in gamemodes) return false
    permission?.let { if (!player.hasPermission(it)) return false }
    val loc = player.location
    if (loc.blockY < yMin || loc.blockY > yMax) return false
    val t = world.time
    val okTime = when (time) {
      "day" -> t in 0L until 12000L
      "night" -> t in 13000L until 23000L
      "dusk" -> t in 12000L until 13800L
      "dawn" -> t >= 22200L || t < 1000L
      else -> true
    }
    if (!okTime) return false
    val okWeather = when (weather) {
      "clear" -> world.isClearWeather
      "rain" -> !world.isClearWeather
      "thunder" -> world.isThundering
      else -> true
    }
    if (!okWeather) return false
    if (skyVisible != null) {
      // read from the chunks that are loaded: never waits for the main thread, and never loads one
      val chunk = (world as CraftWorld).handle.chunkSource.getChunkAtIfLoadedImmediately(loc.blockX shr 4, loc.blockZ shr 4) ?: return false
      val open = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, loc.blockX, loc.blockZ) <= loc.blockY
      if (open != skyVisible) return false
    }
    if (lightMin > 0 || lightMax < 15) {
      val light = loc.block.lightLevel.toInt()
      if (light < lightMin || light > lightMax) return false
    }
    return true
  }

  companion object {
    fun parse(n: RawNode?): EventConditions {
      val c = EventConditions()
      if (n == null) return c
      c.time = n.str("time", "any")!!.lowercase()
      c.weather = n.str("weather", "any")!!.lowercase()
      n.node("y")?.let { c.yMin = it.int("min", Int.MIN_VALUE); c.yMax = it.int("max", Int.MAX_VALUE) }
      if (n.containsKey("sky-visible")) c.skyVisible = n.bool("sky-visible", true)
      n.node("light")?.let { c.lightMin = it.int("min", 0); c.lightMax = it.int("max", 15) }
      c.gamemodes = n.strings("gamemode").mapNotNull { runCatching { GameMode.valueOf(it.uppercase()) }.getOrNull() }.toSet()
      c.permission = n.str("permission")
      c.worlds = n.strings("worlds").toSet()
      return c
    }
  }
}

// =====================================================================================================================
// Announcements
// =====================================================================================================================

/**
 * Announcement shown when the event starts (`announce:`):
 * ```yaml
 * announce:
 *   title: "<#FF7A3D>Sandstorm"
 *   subtitle: "<gray>seek shelter"
 *   actionbar: "<#FFB070>The red wind is coming..."
 *   chat: "<gray>…"
 *   sound: { id: minecraft:item.goat_horn.sound.5, volume: 0.6, pitch: 0.8 }
 *   bossbar: { text: "<#FF7A3D>Storm", color: RED, overlay: PROGRESS }   # lasts as long as the event
 * ```
 * Text in MiniMessage. `{biome}` is replaced with the biome name.
 */
class EventAnnounce {
  var title: String? = null
  var subtitle: String? = null
  var actionbar: String? = null
  var chat: String? = null
  var sound: SoundSpec? = null
  var bossbarText: String? = null
  var bossbarColor = BossBar.Color.WHITE
  var bossbarOverlay = BossBar.Overlay.PROGRESS

  val isEmpty get() = title == null && subtitle == null && actionbar == null && chat == null && sound == null && bossbarText == null

  /** Shows the announcement; if there is a boss bar, it disappears by itself after [seconds]. */
  fun show(player: Player, seconds: Int, biome: String) {
    if (isEmpty) return
    fun fmt(s: String): Component = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(s.replace("{biome}", biome).replace("{player}", player.name))
    BiomeEventScheduler.runSync {
      if (title != null || subtitle != null) {
        player.showTitle(Title.title(title?.let(::fmt) ?: Component.empty(), subtitle?.let(::fmt) ?: Component.empty(),
          Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(3), Duration.ofMillis(800))))
      }
      actionbar?.let { player.sendActionBar(fmt(it)) }
      chat?.let { player.sendMessage(fmt(it)) }
      sound?.playTo(player, player.location)
      val text = bossbarText ?: return@runSync
      if (seconds <= 0) return@runSync
      val bar = BossBar.bossBar(fmt(text), 1f, bossbarColor, bossbarOverlay)
      player.showBossBar(bar)
      var left = seconds
      val task = Bukkit.getScheduler().runTaskTimer(BiomeEventScheduler.plugin, Runnable {
        left--
        bar.progress((left.toFloat() / seconds).coerceIn(0f, 1f))
      }, 20L, 20L)
      Bukkit.getScheduler().runTaskLater(BiomeEventScheduler.plugin, Runnable { task.cancel(); player.hideBossBar(bar) }, seconds * 20L)
    }
  }

  companion object {
    fun parse(n: RawNode?): EventAnnounce {
      val a = EventAnnounce()
      if (n == null) return a
      a.title = n.str("title"); a.subtitle = n.str("subtitle"); a.actionbar = n.str("actionbar"); a.chat = n.str("chat")
      a.sound = n.node("sound")?.let(SoundSpec::parse) ?: n.str("sound")?.let { SoundSpec(it) }
      n.node("bossbar")?.let { b ->
        a.bossbarText = b.str("text")
        runCatching { a.bossbarColor = BossBar.Color.valueOf(b.str("color", "WHITE")!!.uppercase()) }
        runCatching { a.bossbarOverlay = BossBar.Overlay.valueOf(b.str("overlay", "PROGRESS")!!.uppercase()) }
      }
      return a
    }
  }
}

// =====================================================================================================================
// Particles and sounds (sent only to the event's player)
// =====================================================================================================================

/** Particle with the full /particle syntax (e.g. `dust{color:[1,0.4,0.2],scale:1.5}`). */
class ParticleSpec(val raw: String, val count: Int = 1, val spread: Double = 0.0, val speed: Double = 0.0) {
  val options: ParticleOptions? by lazy {
    runCatching { ParticleArgument.readParticle(StringReader(raw), MinecraftServer.getServer().registryAccess()) }
      .onFailure { Bukkit.getLogger().warning("[BiomeEvents] invalid particle \"$raw\": ${it.message}") }
      .getOrNull()
  }

  /** Sends to a player at a point (with [spread] dispersion). Call on the main thread. */
  fun showTo(player: Player, x: Double, y: Double, z: Double, count: Int = this.count, spread: Double = this.spread) {
    val opts = options ?: return
    val level = (player.world as CraftWorld).handle
    level.sendParticles((player as CraftPlayer).handle, opts, true, true, x, y, z, count, spread, spread, spread, speed)
  }

  companion object {
    /** `"ash"` or `{ particle: ash, count: 8, spread: 0.5, speed: 0 }`. */
    fun parse(v: Any?): ParticleSpec? = when (v) {
      is String -> ParticleSpec(v)
      is Map<*, *> -> {
        @Suppress("UNCHECKED_CAST") val n = v as RawNode
        n.str("particle")?.let { ParticleSpec(it, n.int("count", 1), n.dbl("spread", 0.0), n.dbl("speed", 0.0)) }
      }
      else -> null
    }

    fun list(n: RawNode, key: String): List<ParticleSpec> = when (val v = n[key]) {
      is List<*> -> v.mapNotNull(::parse)
      null -> emptyList()
      else -> listOfNotNull(parse(v))
    }
  }
}

/** Sound (game or resource pack id) with volume and pitch. */
class SoundSpec(val id: String, val volume: Float = 1f, val pitch: Float = 1f, val category: SoundCategory = SoundCategory.AMBIENT) {
  fun playTo(player: Player, at: Location) {
    player.playSound(at, id, category, volume, pitch)
  }

  companion object {
    fun parse(n: RawNode): SoundSpec? {
      val id = n.str("id") ?: return null
      val cat = runCatching { SoundCategory.valueOf(n.str("category", "AMBIENT")!!.uppercase()) }.getOrDefault(SoundCategory.AMBIENT)
      return SoundSpec(id, n.dbl("volume", 1.0).toFloat(), n.dbl("pitch", 1.0).toFloat(), cat)
    }

    fun list(n: RawNode, key: String): List<SoundSpec> = when (val v = n[key]) {
      is List<*> -> v.mapNotNull { if (it is String) SoundSpec(it) else (it as? Map<*, *>)?.let { m -> @Suppress("UNCHECKED_CAST") parse(m as RawNode) } }
      is String -> listOf(SoundSpec(v))
      is Map<*, *> -> listOfNotNull(@Suppress("UNCHECKED_CAST") parse(v as RawNode))
      else -> emptyList()
    }
  }
}

fun <T> List<T>.pickRandom(): T? = if (isEmpty()) null else this[ThreadLocalRandom.current().nextInt(size)]

/** Random point on a ring around the player ([min]..[max] blocks on the XZ plane). */
fun Player.ringPoint(min: Double, max: Double): Location {
  val rnd = ThreadLocalRandom.current()
  val angle = rnd.nextDouble(0.0, Math.PI * 2)
  val dist = if (max <= min) min else rnd.nextDouble(min, max)
  return location.clone().add(Math.cos(angle) * dist, 0.0, Math.sin(angle) * dist)
}

/** Players with an active event (so the same visual event is not stacked). */
object ActiveEvents {
  private val active = it.unimi.dsi.fastutil.objects.ObjectOpenHashSet<String>()
  fun tryStart(player: Player, id: String): Boolean = synchronized(active) { active.add("${player.uniqueId}:$id") }
  fun finish(player: Player, id: String) = synchronized(active) { active.remove("${player.uniqueId}:$id") }
  fun isActive(player: Player, id: String) = synchronized(active) { active.contains("${player.uniqueId}:$id") }
}

/** Shows a MiniMessage text over the hotbar. */
internal fun Player.actionBar(text: String) = sendActionBar(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(text))

/** True when the custom data of the helmet has this key. */
internal fun Player.helmetHasTag(tag: String?): Boolean {
  if (tag.isNullOrEmpty()) return false
  val helmet = (this as CraftPlayer).handle.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)
  return helmet.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA)?.copyTag()?.contains(tag) == true
}
