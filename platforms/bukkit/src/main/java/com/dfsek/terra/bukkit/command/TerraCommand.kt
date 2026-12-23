package com.dfsek.terra.bukkit.command

import com.dfsek.terra.api.noise.*
import com.dfsek.terra.api.world.landscape.Landscape
import com.dfsek.terra.bukkit.generator.BukkitChunkGeneratorWrapper
import com.dfsek.terra.bukkit.locate.*
import com.dfsek.terra.bukkit.world.*
import org.bukkit.*
import java.util.*
import java.util.concurrent.*

private const val ACCENT = "<#F1194E>"
private const val MOST_LINES = 40

private enum class TerrainPart { BASE, ELEVATION, CARVING }

/** Tools to see why the terrain is as it is. */
fun terraCommand() {
  ComplexCommand("terra", permission = "terra.expr") {
    // The nearest place of a biome, without a chunk and without the main thread.
    complex("locate", permission = "terra.locate") {
      addSequentialArg("<biome>") { context -> biomeNames(context) }
      addSequentialArg("[radius]", "5000", "10000", "20000")
      registerArgument("count", listOf("1", "3", "5"), false)
      // From another place than where the player stands, and the only way from the console.
      registerArgumentWorld("world", false)
      for (name in listOf("x", "z")) registerArgument(name, required = false)
      performs { locate() }
    }
    // What a click on a result does.
    complex("visit", permission = "terra.locate") {
      performs {
        val parts = (0..3).map { optionalString(index = it) ?: fail(" <#FF3B5C>Use a result of <white>/terra locate<#FF3B5C>.") }
        val (x, y, z) = parts.drop(1).map { it.toDoubleOrNull() ?: fail(" <#FF3B5C>Use a result of <white>/terra locate<#FF3B5C>.") }
        val world = Bukkit.getWorld(parts[0]) ?: fail(" <#FF3B5C>There is no world called ${parts[0]}.")
        player.teleportAsync(Location(world, x + 0.5, y, z + 0.5, player.location.yaw, player.location.pitch))
      }
    }
    // What every variable of the terrain expression is worth where the player stands; --costs is how long each takes.
    complex("expr") {
      registerArgument("part", TerrainPart::class, false)
      registerArgument("costs", BooleanCompleter, false)
      // Another place than where the player stands, and the only way from the console.
      registerArgumentWorld("world", false)
      for (name in listOf("x", "y", "z")) registerArgument(name, required = false)
      performs {
        val named = optionalString("world")?.let { Bukkit.getWorld(it) ?: fail("${ACCENT}There is no world called $it.") }
        if (named == null && !isPlayer) fail("${ACCENT}Say where: /terra expr --world <name> --x 0 --y 64 --z 0")
        val place = named ?: player.world
        if (place.generator !is BukkitChunkGeneratorWrapper) fail("$ACCENT${place.name} is not a Terra world.")
        val world = BukkitAdapter.adapt(place)
        val at = if (isPlayer && player.world == place) player.location else Location(place, 0.0, 65.0, 0.0)
        val x = optionalString("x")?.toIntOrNull() ?: at.blockX
        val y = optionalString("y")?.toIntOrNull() ?: (at.blockY - 1)
        val z = optionalString("z")?.toIntOrNull() ?: at.blockZ
        val biome = world.biomeProvider.getBiome(x, y, z, world.seed)
        // What the world file of the pack knows of this column.
        val shared = world.pack.context
        if (shared.has(Landscape::class.java)) {
          val known = shared.get(Landscape::class.java).overview().at(world.seed, x, z)
          msg("${ACCENT}The world file <gray>at $x $z:")
          for ((name, value) in known.entries.take(MOST_LINES)) msg("$ACCENT| <white>$name</white> <gray>= $value")
          if (known.size > MOST_LINES) msg("<gray>... and ${known.size - MOST_LINES} more")
        }
        if (!biome.context.has(TerrainSamplers::class.java)) fail("$ACCENT${biome.id} has no noise terrain.")
        val terrain = biome.context.get(TerrainSamplers::class.java)
        val part = optionalEnum<TerrainPart>("part") ?: TerrainPart.BASE
        val sampler = when (part) {
          TerrainPart.BASE -> terrain.base()
          TerrainPart.ELEVATION -> terrain.elevation()
          TerrainPart.CARVING -> terrain.carving()
        }
        val base = terrain.base().noise(world.seed, x.toDouble(), y.toDouble(), z.toDouble())
        val elevation = terrain.elevation().noise(world.seed, x.toDouble(), z.toDouble())
        val carving = terrain.carving().noise(world.seed, x.toDouble(), y.toDouble(), z.toDouble())
        msg("$ACCENT${biome.id} <gray>at $x $y $z: base <white>${short(base)}</white> + elevation <white>${short(elevation)}</white> = ${if (base + elevation > 0) "<green>ground" else "<aqua>air"}<gray>, carving <white>${short(carving)}${if (carving > 0) " <aqua>(carved)" else ""}")
        if (sampler !is InspectableSampler) {
          fail("<gray>The ${part.name.lowercase()} of this biome is not an expression, so it has no variables to show.")
        }
        val seed = world.seed
        if (optionalString("costs") != "true") {
          val values = sampler.inspect(seed, x.toDouble(), if (part == TerrainPart.ELEVATION) 0.0 else y.toDouble(), z.toDouble())
          if (values.isEmpty()) msg("<gray>The expression has no variables. Give names to its parts with <white>let name = ...;</white> to see them here.")
          for ((name, value) in values.entries.take(MOST_LINES)) msg("$ACCENT| <white>$name</white> <gray>= ${short(value)}")
          if (values.size > MOST_LINES) msg("<gray>... and ${values.size - MOST_LINES} more")
          return@performs
        }
        msg("<gray>Measuring...")
        CompletableFuture.supplyAsync { sampler.costs(seed, x.toDouble(), z.toDouble()) }.whenComplete { costs, error ->
          if (error != null) {
            msg("${ACCENT}Could not measure it: ${error.cause?.message ?: error.message}")
            return@whenComplete
          }
          val whole = costs[""] ?: 0.0
          msg("${ACCENT}The whole expression: <white>${"%.1f".format(Locale.ROOT, whole)} ns</white> <gray>for each block. " + if (costs.size > 1) "Each part with everything it needs:" else "Give names to its parts with <white>let name = ...;</white> to see what each one costs.")
          for ((name, time) in costs.entries.filter { it.key.isNotEmpty() }.take(20)) {
            val share = if (whole > 0) (time / whole * 100).coerceAtMost(100.0) else 0.0
            msg("$ACCENT| <white>$name</white> <gray>${"%.1f".format(Locale.ROOT, time)} ns (${"%.0f".format(Locale.ROOT, share)}%)")
          }
        }
      }
    }
  }
}

private const val FAR = 10000
private const val FARTHEST = 60000

private fun biomeNames(context: Context): List<String> {
  val world = (context.sender as? org.bukkit.entity.Player)?.world
  val worlds = if (world?.generator is BukkitChunkGeneratorWrapper) listOf(world) else Bukkit.getWorlds()
  return worlds.mapNotNull { (it.generator as? BukkitChunkGeneratorWrapper)?.pack }.distinct()
    .flatMap { pack -> pack.biomeProvider.biomes.map { it.id.lowercase() } }.distinct().sorted()
}

private fun Context.locate() {
  val named = optionalString("world")?.let { Bukkit.getWorld(it) ?: fail(" <#FF3B5C>There is no world called $it.") }
  if (named == null && !isPlayer) fail(" <#FF3B5C>Say where: <white>/terra locate <biome> --world <name> --x 0 --z 0")
  val world = named ?: player.world
  val locator = Locators.of(world) ?: fail(" <#FF3B5C>${world.name} is not a Terra world.")
  val name = optionalString(index = 0) ?: fail(" <#FF3B5C>Say which biome: <white>/terra locate <biome> [radius]")
  val ids = locator.provider().biomes.map { it.id }
  val id = ids.firstOrNull { it.equals(name, true) } ?: ids.filter { it.contains(name, true) }.singleOrNull()
    ?: fail(" <#FF3B5C>This world has no biome called <white>${name.lowercase()}<#FF3B5C>.")
  val here = if (isPlayer && player.world == world) player.location else Location(world, 0.0, 64.0, 0.0)
  val x = optionalString("x")?.toIntOrNull() ?: here.blockX
  val z = optionalString("z")?.toIntOrNull() ?: here.blockZ
  val radius = (optionalString(index = 1)?.toIntOrNull() ?: FAR).coerceIn(100, FARTHEST)
  val count = (optionalString("count")?.toIntOrNull() ?: 1).coerceIn(1, 10)
  locator.locate(x, z, radius, count, 20_000) { it.id == id }.whenComplete { result, error ->
    if (error != null) return@whenComplete msg(" <#FF3B5C>Could not search: ${error.cause?.message ?: error.message}")
    val time = "%.1f".format(Locale.ROOT, result.milliseconds)
    if (result.places.isEmpty()) {
      val late = if (result.complete) "" else ", ran out of time"
      return@whenComplete msg(" <#FFD24A><bold>${id.lowercase()}</bold> <#C8C8C8>is not within <white>$radius<#C8C8C8> blocks <#6E6E6E>($time ms$late)")
    }
    msg(" <#A8FF60><bold>${id.lowercase()}</bold> <#6E6E6E>($time ms)")
    for (place in result.places) {
      val at = "${place.x} ${place.y} ${place.z}"
      msg(" <#A8FF60>| <hover:show_text:'<white>Click to go there'><click:run_command:'/terra visit ${world.name} $at'><white><u>$at</u></click></hover> <#C8C8C8>${place.distance.toInt()} blocks to the ${direction(place.x - x, place.z - z)}")
    }
  }
}

private fun direction(dx: Int, dz: Int): String {
  val names = listOf("south", "southwest", "west", "northwest", "north", "northeast", "east", "southeast")
  return names[Math.floorMod(Math.round(Math.toDegrees(Math.atan2(-dx.toDouble(), dz.toDouble())) / 45).toInt(), 8)]
}

private fun short(value: Double) = "%.3f".format(Locale.ROOT, value)
