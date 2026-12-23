package com.dfsek.terra.bukkit.mythic

import com.dfsek.terra.api.config.ConfigPack
import com.dfsek.terra.api.registry.Registry
import com.dfsek.terra.bukkit.nms.AwfulBukkitHacks
import com.dfsek.terra.bukkit.nms.config.MythicSpawnTemplate
import com.dfsek.terra.bukkit.nms.config.VanillaBiomeProperties
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import net.minecraft.world.entity.MobCategory
import net.minecraft.world.level.biome.MobSpawnSettings
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.entity.SpawnCategory
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.plugin.Plugin
import java.util.EnumMap
import java.util.concurrent.ThreadLocalRandom

/**
 * MythicMobs spawns in Terra biomes, in the same spirit as vanilla spawns (`mythic-spawns` key in the biome).
 *
 * There is no parallel spawner: every NATURAL spawn of the game (which already respects mob cap, light, block, distance from the
 * player and category) may be swapped for a MythicMobs mob of the same category. The swap chance is
 *
 *     mythic_weight / (mythic_weight + vanilla_weight)   ÷ average group size of the chosen mob
 *
 * so a Mythic mob with weight 100 in a biome whose vanilla monsters add up to 100 shows up in ~half of the
 * monster spawns, exactly as if it were in the vanilla list. Biomes without vanilla spawns in the category
 * (e.g. `vanilla: minecraft:the_void`) fire no events and therefore get no Mythic mobs.
 *
 * MythicMobs is optional (softdepend): its API is only touched through [MythicBridge] after confirming it is active.
 */
object MythicSpawns : Listener {

  /** An already resolved entry. */
  class Entry(
    @JvmField val mob: String, @JvmField val category: SpawnCategory, @JvmField val weight: Int,
    @JvmField val groupMin: Int, @JvmField val groupMax: Int,
    @JvmField val levelMin: Int, @JvmField val levelMax: Int,
    @JvmField val yMin: Int, @JvmField val yMax: Int,
  ) {
    val averageGroup: Double get() = (groupMin + groupMax) / 2.0
  }

  /**
   * Data of a biome: entries per category (in YAML order) and the vanilla weight cache.
   *
   * The vanilla weight is stored together with the [MobSpawnSettings] it came from: if the biome's spawn settings
   * object is ever replaced, comparing the reference is enough to know whether the cache is still valid.
   */
  private class BiomeSpawns(@JvmField val id: String, @JvmField val byCategory: Map<SpawnCategory, Array<Entry>>) {
    @Volatile @JvmField var cache: VanillaWeights? = null
  }

  /** Vanilla weights per [MobCategory.ordinal], together with the object they came from (a single pair: never half-swapped). */
  private class VanillaWeights(@JvmField val from: MobSpawnSettings, @JvmField val byCategory: IntArray)

  /**
   * Biome key → data. Indexed by the [NamespacedKey] Bukkit already returns in `getBiome(...).key`, so the
   * spawn does not build a String on every event. Replaced whole on every (re)load.
   */
  @Volatile
  private var byBiome: Map<NamespacedKey, BiomeSpawns> = emptyMap()

  private var plugin: Plugin? = null
  /** true once the MythicMobs API has been resolved and the listener registered. */
  @Volatile
  private var active = false

  /** How many Mythic mobs have been placed since startup (for logging/diagnostics). */
  @Volatile
  var spawned = 0L
    private set

  // ------------------------------------------------------------------ configuration

  /** Reads `mythic-spawns` from every biome of the packs. Called when biomes are registered and on every `/packs reload`. */
  @JvmStatic
  fun rebuild(registry: Registry<ConfigPack>) {
    val map = Object2ObjectOpenHashMap<NamespacedKey, BiomeSpawns>()
    registry.forEach { pack ->
      pack.getRegistry(com.dfsek.terra.api.world.biome.Biome::class.java).forEach { key, biome ->
        val props = runCatching { biome.context.get(VanillaBiomeProperties::class.java) }.getOrNull() ?: return@forEach
        val list = props.mythicSpawns ?: return@forEach
        val entries = ObjectArrayList<Entry>(list.size)
        for (t in list) entry(t, "${pack.id}:${key}")?.let { entries.add(it) }
        if (entries.isEmpty()) return@forEach
        val byCategory = EnumMap<SpawnCategory, Array<Entry>>(SpawnCategory::class.java)
        for ((category, list) in entries.groupBy { it.category }) byCategory[category] = list.toTypedArray()
        val id = AwfulBukkitHacks.getLocation(pack, key).toString()
        val nk = NamespacedKey.fromString(id) ?: run { warn("[MythicSpawns] invalid biome id: $id"); return@forEach }
        map[nk] = BiomeSpawns(id, byCategory)
      }
    }
    byBiome = map
    val total = map.values.sumOf { b -> b.byCategory.values.sumOf { it.size } }
    if (total > 0) log("[MythicSpawns] $total MythicMobs spawn(s) in ${map.size} biome(s).")
    if (active) checkMobs()
  }

  private fun entry(t: MythicSpawnTemplate, where: String): Entry? {
    val mob = t.mob?.trim()
    if (mob.isNullOrEmpty()) { warn("[MythicSpawns] $where: entry without `mob`"); return null }
    val category = runCatching { SpawnCategory.valueOf(normalizeCategory(t.category)) }.getOrNull()
    if (category == null || category == SpawnCategory.MISC) {
      warn("[MythicSpawns] $where: invalid category \"${t.category}\" (MONSTER, ANIMAL, AMBIENT, WATER_ANIMAL, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE, AXOLOTL)")
      return null
    }
    if (t.weight <= 0) return null
    val g = t.groupSize
    val l = t.level
    val y = t.y
    // Terra ranges are [min, max): the YAML { min: 1, max: 3 } becomes 1..2; here max is treated as inclusive.
    return Entry(
      mob, category, t.weight,
      (g?.min ?: 1).coerceAtLeast(1), (g?.max ?: 1).coerceAtLeast(g?.min ?: 1),
      (l?.min ?: 1).coerceAtLeast(1), (l?.max ?: 1).coerceAtLeast(l?.min ?: 1),
      y?.min ?: Int.MIN_VALUE, y?.max ?: Int.MAX_VALUE,
    )
  }

  /** Also accepts the game's MobCategory names (CREATURE, WATER_CREATURE, AXOLOTLS...). */
  private fun normalizeCategory(raw: String?): String = when (raw?.uppercase()?.trim()) {
    null, "" -> "MONSTER"
    "CREATURE", "ANIMALS", "ANIMAL" -> "ANIMAL"
    "WATER_CREATURE", "WATER_ANIMAL" -> "WATER_ANIMAL"
    "UNDERGROUND_WATER_CREATURE", "WATER_UNDERGROUND_CREATURE" -> "WATER_UNDERGROUND_CREATURE"
    "AXOLOTLS", "AXOLOTL" -> "AXOLOTL"
    else -> raw.uppercase().trim()
  }

  // ------------------------------------------------------------------ lifecycle

  /** Enables the listener on the 1st tick (Terra enables at STARTUP, before MythicMobs). */
  @JvmStatic
  fun enable(terra: Plugin) {
    plugin = terra
    Bukkit.getScheduler().runTask(terra, Runnable {
      val mythic = Bukkit.getPluginManager().getPlugin("MythicMobs")
      if (mythic == null || !mythic.isEnabled) {
        if (byBiome.isNotEmpty()) warn("[MythicSpawns] MythicMobs is not active: `mythic-spawns` ignored.")
        return@Runnable
      }
      try {
        MythicBridge.init()
      } catch (e: Throwable) {
        warn("[MythicSpawns] could not access the MythicMobs API: $e")
        return@Runnable
      }
      active = true
      Bukkit.getPluginManager().registerEvents(this, terra)
      log("[MythicSpawns] MythicMobs integration active.")
      // Mythic mobs load during its own enable; check the ids a little later
      Bukkit.getScheduler().runTaskLater(terra, Runnable { checkMobs() }, 40L)
    })
  }

  /** Warns (once per load) about ids that do not exist in MythicMobs. */
  private fun checkMobs() {
    if (!active) return
    val missing = byBiome.values.flatMap { b -> b.byCategory.values.flatMap { it.asList() } }.map { it.mob }.distinct().filter { id ->
      runCatching { !MythicBridge.exists(id) }.getOrDefault(true)
    }
    if (missing.isNotEmpty()) warn("[MythicSpawns] mob(s) not found in MythicMobs: ${missing.joinToString()}")
  }

  // ------------------------------------------------------------------ spawn

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  fun onSpawn(e: CreatureSpawnEvent) {
    val reason = e.spawnReason
    if (reason != CreatureSpawnEvent.SpawnReason.NATURAL && reason != CreatureSpawnEvent.SpawnReason.CHUNK_GEN) return
    val map = byBiome
    if (map.isEmpty()) return
    val loc = e.location
    val world = loc.world ?: return
    val biome = map[world.getBiome(loc.blockX, loc.blockY, loc.blockZ).key] ?: return
    val category = e.entity.spawnCategory
    val all = biome.byCategory[category] ?: return
    val y = loc.blockY
    // sum of the weights of the entries valid at this height, without building an intermediate list
    var mythicWeight = 0
    for (entry in all) if (y >= entry.yMin && y <= entry.yMax) mythicWeight += entry.weight
    if (mythicWeight == 0) return

    val rnd = ThreadLocalRandom.current()
    val vanillaWeight = vanillaWeight(biome, category)
    // pick the Mythic mob first, to divide the chance by its average group size
    var pick = rnd.nextInt(mythicWeight)
    var chosen = all[0]
    for (entry in all) {
      if (y < entry.yMin || y > entry.yMax) continue
      pick -= entry.weight
      if (pick < 0) { chosen = entry; break }
    }
    val chance = mythicWeight.toDouble() / (mythicWeight + vanillaWeight) / chosen.averageGroup
    if (rnd.nextDouble() >= chance) return

    e.isCancelled = true
    val count = rnd.nextInt(chosen.groupMin, chosen.groupMax + 1)
    for (i in 0 until count) {
      val at = if (i == 0) loc else loc.clone().add(rnd.nextDouble(-1.5, 1.5), 0.0, rnd.nextDouble(-1.5, 1.5))
      if (i > 0 && !at.block.isPassable) continue
      val level = rnd.nextInt(chosen.levelMin, chosen.levelMax + 1)
      runCatching { MythicBridge.spawn(chosen.mob, at, level); spawned++ }
        .onFailure { warn("[MythicSpawns] failed to spawn ${chosen.mob}: $it") }
    }
  }

  /** The game's MobCategory equivalent to each Bukkit SpawnCategory (null = no vanilla spawns). */
  private val MOB_CATEGORY: Map<SpawnCategory, MobCategory> = EnumMap<SpawnCategory, MobCategory>(SpawnCategory::class.java).apply {
    put(SpawnCategory.MONSTER, MobCategory.MONSTER)
    put(SpawnCategory.ANIMAL, MobCategory.CREATURE)
    put(SpawnCategory.AMBIENT, MobCategory.AMBIENT)
    put(SpawnCategory.WATER_ANIMAL, MobCategory.WATER_CREATURE)
    put(SpawnCategory.WATER_AMBIENT, MobCategory.WATER_AMBIENT)
    put(SpawnCategory.WATER_UNDERGROUND_CREATURE, MobCategory.UNDERGROUND_WATER_CREATURE)
    put(SpawnCategory.AXOLOTL, MobCategory.AXOLOTLS)
  }

  /**
   * Sum of the vanilla weights of the category in the biome (current registry value).
   * Calculated once per [MobSpawnSettings]; recalculated automatically when the biome's spawns are replaced.
   */
  private fun vanillaWeight(biome: BiomeSpawns, category: SpawnCategory): Int {
    val mobCategory = MOB_CATEGORY[category] ?: return 0
    val settings = registeredSpawns(biome.id) ?: return 0
    var cache = biome.cache
    if (cache == null || cache.from !== settings) {
      val all = MobCategory.entries
      cache = VanillaWeights(settings, IntArray(all.size) { i -> settings.getMobsToSpawn(all[i]).unwrap().sumOf { it.weight() } })
      biome.cache = cache
    }
    return cache.byCategory[mobCategory.ordinal]
  }

  private fun log(msg: String) { (plugin?.logger ?: Bukkit.getLogger()).info(msg) }
  private fun warn(msg: String) { (plugin?.logger ?: Bukkit.getLogger()).warning(msg) }
}

/** What the game spawns in a biome, by the id it is registered with. */
private fun registeredSpawns(id: String): net.minecraft.world.level.biome.MobSpawnSettings? {
  val registry = net.minecraft.server.MinecraftServer.getServer().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME)
  val key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, net.minecraft.resources.Identifier.parse(id))
  val biome = registry.get(key).orElse(null)?.value() ?: return null
  return biome.attributes.applyModifier(net.minecraft.world.attribute.EnvironmentAttributes.NATURAL_MOB_SPAWNS, net.minecraft.world.level.biome.MobSpawnSettings.EMPTY)
}
