package com.dfsek.terra.bukkit.events.impl

import com.dfsek.terra.api.structure.Structure
import com.dfsek.terra.api.util.Rotation
import com.dfsek.terra.bukkit.events.*
import com.dfsek.terra.bukkit.generator.BukkitChunkGeneratorWrapper
import com.dfsek.terra.bukkit.world.BukkitAdapter
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.SoundCategory
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Transformation
import org.bukkit.util.Vector
import org.joml.AxisAngle4f
import org.joml.Vector3f
import java.util.Random
import java.util.concurrent.ThreadLocalRandom

// =====================================================================================================================
// METEOR: a meteor falls near the player: trail, whistle, impact, optional crater and loot
// =====================================================================================================================

/**
 * The meteor is a BlockDisplay (visible to everyone nearby), so the fall/impact effects are global as well.
 * ```yaml
 * - type: meteor
 *   probability: 0.01
 *   global-cooldown: 120
 *   distance: { min: 25, max: 70 }       # where it lands, around the player
 *   block: minecraft:magma_block          # the meteor's block (visual)
 *   size: 2.5                             # block scale
 *   flight: 60                            # ticks of falling
 *   trail: [ { particle: flame, count: 6, spread: 0.6 }, { particle: large_smoke, count: 4, spread: 0.8 } ]
 *   impact:
 *     explosion: 3                        # visual/sound strength (0 = no explosion)
 *     break-blocks: false                 # does the explosion break blocks?
 *     fire: false
 *     crater: { radius: 3, blocks: { minecraft:magma_block: 3, minecraft:blackstone: 4, minecraft:obsidian: 1 } }
 *     structure: SOME_STRUCTURE_ID        # optional: pack structure generated on impact
 *     drops: [ { item: minecraft:raw_iron, amount: { min: 2, max: 5 } } ]
 *     particles: [ { particle: explosion_emitter, count: 1 } ]
 *     sound: { id: minecraft:entity.generic.explode, volume: 4, pitch: 0.7 }
 *   announce: { actionbar: "<#FF9A3D>☄ Something streaks across the sky..." }
 * ```
 */
class MeteorEvent : BaseBiomeEvent("meteor") {
  var distMin = 25.0
  var distMax = 70.0
  var block: Material = Material.MAGMA_BLOCK
  var size = 2.5f
  var flight = 60
  var trail: List<ParticleSpec> = emptyList()
  var explosion = 3f
  var breakBlocks = false
  var fire = false
  var craterRadius = 0
  var craterBlocks: List<Pair<Material, Int>> = emptyList()
  var structure: String? = null
  var drops: List<Triple<Material, Int, Int>> = emptyList()
  var impactParticles: List<ParticleSpec> = emptyList()
  var impactSound: SoundSpec? = SoundSpec("minecraft:entity.generic.explode", 4f, 0.7f)

  override fun configure(node: RawNode) {
    val d = node.range("distance", 25.0, 70.0); distMin = d.start; distMax = d.endInclusive
    Material.matchMaterial(node.str("block", "minecraft:magma_block")!!)?.takeIf { it.isBlock }?.let { block = it }
    size = node.dbl("size", 2.5).toFloat().coerceIn(0.5f, 8f)
    flight = node.int("flight", 60).coerceIn(10, 400)
    trail = ParticleSpec.list(node, "trail").ifEmpty { listOf(ParticleSpec("flame", 6, 0.6), ParticleSpec("large_smoke", 4, 0.8)) }
    val i = node.node("impact") ?: emptyMap()
    explosion = i.dbl("explosion", 3.0).toFloat()
    breakBlocks = i.bool("break-blocks", false)
    fire = i.bool("fire", false)
    i.node("crater")?.let { c ->
      craterRadius = c.int("radius", 3).coerceIn(0, 8)
      craterBlocks = (c.node("blocks") ?: emptyMap()).mapNotNull { (k, v) ->
        Material.matchMaterial(k)?.takeIf { it.isBlock }?.let { it to ((v as? Number)?.toInt() ?: 1) }
      }
    }
    structure = i.str("structure")
    drops = i.nodes("drops").mapNotNull { n ->
      val m = Material.matchMaterial(n.str("item") ?: return@mapNotNull null) ?: return@mapNotNull null
      val a = n.range("amount", 1.0, 1.0)
      Triple(m, a.start.toInt(), a.endInclusive.toInt())
    }
    impactParticles = ParticleSpec.list(i, "particles").ifEmpty { listOf(ParticleSpec("explosion_emitter", 1)) }
    i.node("sound")?.let { impactSound = SoundSpec.parse(it) }
  }

  override fun BiomeEventContext.run() {
    val p = player
    val world = p.world
    val target = p.ringPoint(distMin, distMax)
    target.y = world.getHighestBlockYAt(target).toDouble() + 1
    if (!world.isChunkLoaded(target.blockX shr 4, target.blockZ shr 4)) return
    announce.show(p, 0, prettyBiome(biomeId))

    val rnd = ThreadLocalRandom.current()
    // comes from above, tilted in a random direction
    val angle = rnd.nextDouble(0.0, Math.PI * 2)
    val start = target.clone().add(Math.cos(angle) * 70, 110.0, Math.sin(angle) * 70)
    val step = target.toVector().subtract(start.toVector()).multiply(1.0 / flight)

    val display = world.spawn(start, BlockDisplay::class.java) { d ->
      d.block = block.createBlockData()
      d.brightness = Display.Brightness(15, 15)
      d.teleportDuration = 2
      d.transformation = Transformation(Vector3f(-size / 2, -size / 2, -size / 2), AxisAngle4f(), Vector3f(size, size, size), AxisAngle4f())
      d.isPersistent = false
    }
    world.playSound(start, "minecraft:entity.blaze.shoot", SoundCategory.AMBIENT, 6f, 0.4f)

    var tick = 0
    var task: BukkitTask? = null
    task = Bukkit.getScheduler().runTaskTimer(BiomeEventScheduler.plugin, Runnable {
      tick++
      if (!display.isValid) { task?.cancel(); return@Runnable }
      val pos = display.location.add(step)
      display.teleport(pos)
      val spin = tick * 0.25f
      display.transformation = Transformation(Vector3f(-size / 2, -size / 2, -size / 2), AxisAngle4f(spin, 1f, 1f, 0.4f), Vector3f(size, size, size), AxisAngle4f())
      // trail visible to anyone near the meteor
      for (viewer in world.getNearbyPlayers(pos, 160.0)) trail.forEach { it.showTo(viewer, pos.x, pos.y, pos.z) }
      if (tick % 15 == 0) world.playSound(pos, "minecraft:entity.firework_rocket.launch", SoundCategory.AMBIENT, 3f, 0.5f)
      if (tick >= flight) {
        task?.cancel()
        display.remove()
        impact(target)
      }
    }, 1L, 1L)
  }

  private fun impact(at: Location) {
    val world = at.world ?: return
    if (explosion > 0) world.createExplosion(at, explosion, fire, breakBlocks)
    impactSound?.let { s -> world.getNearbyPlayers(at, 200.0).forEach { s.playTo(it, at) } }
    for (viewer in world.getNearbyPlayers(at, 160.0)) impactParticles.forEach { it.showTo(viewer, at.x, at.y, at.z) }

    if (craterRadius > 0 && craterBlocks.isNotEmpty()) {
      val total = craterBlocks.sumOf { it.second }
      val rnd = ThreadLocalRandom.current()
      val r = craterRadius
      for (x in -r..r) for (y in -r..1) for (z in -r..r) {
        if (x * x + y * y * 2 + z * z > r * r) continue
        val b = world.getBlockAt(at.blockX + x, at.blockY - 1 + y, at.blockZ + z)
        if (b.type.isAir || !b.type.isSolid) continue
        var pick = rnd.nextInt(total)
        val m = craterBlocks.first { pick -= it.second; pick < 0 }.first
        b.setType(m, false)
      }
    }

    structure?.let { id ->
      val pack = ((world as org.bukkit.craftbukkit.CraftWorld).handle.generator as? BukkitChunkGeneratorWrapper)?.pack
      val s = pack?.getRegistry(Structure::class.java)?.getByID(id)?.orElse(null)
      if (s == null) Bukkit.getLogger().warning("[BiomeEvents] meteor: structure \"$id\" does not exist in the world's pack")
      else s.generate(at.blockX, at.blockY, at.blockZ, BukkitAdapter.adapt(world), Random(), Rotation.NONE, at.blockX shr 4, at.blockZ shr 4)
    }

    val rnd = ThreadLocalRandom.current()
    for ((m, min, max) in drops) {
      val amount = if (max <= min) min else rnd.nextInt(min, max + 1)
      if (amount > 0) world.dropItemNaturally(at.clone().add(0.0, 1.0, 0.0), ItemStack(m, amount)).velocity = Vector(rnd.nextDouble(-0.2, 0.2), 0.4, rnd.nextDouble(-0.2, 0.2))
    }
  }
}

// =====================================================================================================================
// COMMAND: runs commands (console or player): the bridge to any other plugin
// =====================================================================================================================

/**
 * ```yaml
 * - type: command
 *   probability: 0.05
 *   player-cooldown: 300
 *   as: console                 # console | player
 *   delay: 0                    # ticks before running
 *   commands:
 *     - "mm mobs spawn SkeletalKnight 1 {world},{x},{y},{z}"
 *     - "tellraw {player} {\"text\":\"You hear footsteps...\",\"color\":\"gray\"}"
 * ```
 * Placeholders: {player} {uuid} {world} {x} {y} {z} (block) {biome} (full id) {biome_name}.
 */
class CommandEvent : BaseBiomeEvent("command") {
  var asConsole = true
  var delay = 0L
  var commands: List<String> = emptyList()

  override fun configure(node: RawNode) {
    asConsole = node.str("as", "console")!!.lowercase() != "player"
    delay = node.int("delay", 0).toLong().coerceAtLeast(0)
    commands = node.strings("commands").ifEmpty { node.strings("command") }
  }

  override fun BiomeEventContext.run() {
    if (commands.isEmpty()) return
    val p = player
    val loc = p.location
    val biome = biomeId
    announce.show(p, 0, prettyBiome(biome))
    val apply = { c: String ->
      c.replace("{player}", p.name).replace("{uuid}", p.uniqueId.toString()).replace("{world}", p.world.name)
        .replace("{x}", loc.blockX.toString()).replace("{y}", loc.blockY.toString()).replace("{z}", loc.blockZ.toString())
        .replace("{biome}", biome).replace("{biome_name}", prettyBiome(biome))
        .removePrefix("/")
    }
    Bukkit.getScheduler().runTaskLater(BiomeEventScheduler.plugin, Runnable {
      if (!p.isOnline) return@Runnable
      for (c in commands) {
        val cmd = apply(c)
        runCatching { Bukkit.dispatchCommand(if (asConsole) Bukkit.getConsoleSender() else p, cmd) }
          .onFailure { Bukkit.getLogger().warning("[BiomeEvents] command \"$cmd\": $it") }
      }
    }, delay)
  }
}
