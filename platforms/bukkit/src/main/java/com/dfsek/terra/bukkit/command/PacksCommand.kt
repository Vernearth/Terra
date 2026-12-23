package com.dfsek.terra.bukkit.command

import com.dfsek.terra.config.diagnostic.*
import com.dfsek.terra.api.*
import kotlin.time.*
import com.dfsek.terra.bukkit.regen.*
import org.bukkit.*
import org.bukkit.entity.*
import org.bukkit.plugin.*
import java.io.*

private val SIZES = listOf("5", "10", "16", "loaded")
private const val MAX_RADIUS = 32

/** [AutoRegen.LOADED] for "loaded", null when it is neither that nor a radius that is allowed. */
private fun size(text: String?): Int? = when {
  text == null -> 10
  text.equals("loaded", true) -> AutoRegen.LOADED
  else -> text.toIntOrNull()?.takeIf { it in 1..MAX_RADIUS }
}

private fun label(size: Int) = if (size == AutoRegen.LOADED) "all loaded chunks" else "$size chunks around you"

fun packsCommand(platform: Platform, plugin: Plugin) {
  val auto = AutoRegen(File(plugin.dataFolder, "auto-regen.yml"))
  val confirmed = HashSet<String>()

  fun Context.wrongSize() = msg(" <#FF3B5C>Use a radius from 1 to $MAX_RADIUS, or <white>loaded<#FF3B5C>.")

  fun regen(player: Player, size: Int, biome: String? = null) {
    val world = player.world
    var chunks = if (size == AutoRegen.LOADED) ChunkRegen.loaded(world, player.chunk) else ChunkRegen.around(listOf(player.chunk), size)
    if (biome != null) {
      chunks = ChunkRegen.withBiome(world, chunks, biome)
      if (chunks.isEmpty) return player.sendRichMessage(" <#FF3B5C>| <#C8C8C8>No chunk there has the biome <white>$biome<#C8C8C8>.")
      player.sendRichMessage(" <#A8FF60>| <#C8C8C8>${chunks.size} chunks have <white>$biome<#C8C8C8>.")
    }
    while (chunks.size > ChunkRegen.MAX_CHUNKS) chunks.removeLong(chunks.size - 1)
    ChunkRegen.start(plugin, world, chunks, player)
  }

  /** False, with the reason in chat, when the chunks around the sender can't be regenerated now. */
  fun Context.canRegen(size: Int, command: String): Boolean {
    if (!isPlayer) {
      msg(" <#FF3B5C>Only a player can do this: it needs a place in the world.")
      return false
    }
    if (!ChunkRegen.isTerra(player.world)) {
      msg(" <#FF3B5C>This world is not made by Terra.")
      return false
    }
    if (confirmed.add(player.world.name)) {
      msg(" <#FFD24A><bold>This erases what was built</bold> <#6E6E6E>in ${label(size)}")
      msg(" <#FFD24A>| <#C8C8C8>Buildings, chests and furniture there are lost. Asked once per world.")
      msg(" <#FFD24A>| <click:run_command:'$command'><white><u>Click here to continue</u></white></click>")
      return false
    }
    return true
  }

  ComplexCommand("packs", permission = "terra.packs") {
    performs {
      val packs = platform.configRegistry.entries()
      msg(" <#A8FF60><bold>Terra packs</bold> <#6E6E6E>(${packs.size})")
      for (pack in packs) msg(" <#A8FF60>| <white>${pack.id} <#C8C8C8>${pack.version.formatted}")
      val problems = PackReports.problems()
      if (problems.isNotEmpty()) msg(" <#FF3B5C>| <white>${problems.size} <#C8C8C8>problems: <click:run_command:'/packs errors'><#FF3B5C><u>/packs errors</u></click>")
    }

    sub("reload") {
      val regenNow = optionalString(index = 0)?.equals("regen", true) == true
      val size = if (regenNow) size(optionalString(index = 1)) ?: return@sub wrongSize() else null
      if (size != null && !canRegen(size, "/packs reload regen ${if (size == AutoRegen.LOADED) "loaded" else size}")) return@sub

      msg(" <#C8C8C8>Reloading the Terra packs...")
      logInfo("Reloading Terra...")
      val result = measureTimedValue { platform.reload() }
      val time = result.duration.toString(DurationUnit.SECONDS, 1)
      val packs = platform.configRegistry.entries()
      val failed = PackReports.problems().filter { !it.warning() }.map { it.pack() }.distinct()

      if (result.value) {
        logInfo("Terra reloaded in $time.")
        msg(" <#A8FF60><bold>Terra reloaded</bold> <#6E6E6E>in $time")
        for (pack in packs) msg(" <#A8FF60>| <white>${pack.id} <#C8C8C8>${pack.version.formatted}")
      } else {
        logInfo("Terra reloaded in $time, but these packs failed: ${failed.joinToString()}.")
        msg(" <#FF3B5C><bold>${failed.joinToString()} did not load</bold> <#6E6E6E>in $time")
        msg(" <#FF3B5C>| <#C8C8C8>Worlds that use it keep the version from before the reload.")
        if (packs.isNotEmpty()) msg(" <#FF3B5C>| <#C8C8C8>Loaded: <white>${packs.joinToString { it.id }}")
      }
      PackProblemsChat.summary(sender)

      // One per world: two players in the same place would undo each other's.
      val players = LinkedHashMap<World, Pair<Player, Int>>()
      if (size != null) players[player.world] = player to size
      for (other in Bukkit.getOnlinePlayers()) {
        val wanted = auto[other] ?: continue
        if (ChunkRegen.isTerra(other.world)) players.putIfAbsent(other.world, other to wanted)
      }
      for ((world, wanted) in players) {
        val id = (world.generator as? com.dfsek.terra.bukkit.generator.BukkitChunkGeneratorWrapper)?.pack?.id
        if (id in failed) wanted.first.sendRichMessage(" <#FF3B5C>| <#C8C8C8>Nothing was regenerated: <white>$id<#C8C8C8> did not load.")
        else regen(wanted.first, wanted.second)
      }
    }.apply {
      addSequentialArg("[regen]", "regen")
      addSequentialArg("[radius]") { SIZES }
    }

    // /packs regen 12 FROSTED_PEAKS: only the chunks of that biome, to see a change in one biome without touching the rest.
    sub("regen") {
      val size = size(optionalString(index = 0)) ?: return@sub wrongSize()
      val biome = optionalString(index = 1)?.uppercase()
      if (canRegen(size, "/packs regen ${if (size == AutoRegen.LOADED) "loaded" else size}${biome?.let { " $it" } ?: ""}")) regen(player, size, biome)
    }.apply {
      addSequentialArg("[radius]") { SIZES }
      addSequentialArg("[biome]") { context -> runCatching { com.dfsek.terra.bukkit.world.BukkitAdapter.adapt(context.player.world).pack.getRegistry(com.dfsek.terra.api.world.biome.Biome::class.java).keys().map { it.id.uppercase() } }.getOrDefault(emptyList()) }
    }

    sub("auto") {
      val text = optionalString(index = 0)
      if (!isPlayer) return@sub msg(" <#FF3B5C>Only a player can do this: it needs a place in the world.")
      if (text == null || text.equals("off", true)) {
        auto[player] = null
        return@sub msg(" <#C8C8C8>Reloads no longer regenerate chunks.")
      }
      val size = size(text) ?: return@sub wrongSize()
      if (!canRegen(size, "/packs auto $text")) return@sub
      auto[player] = size
      msg(" <#A8FF60><bold>Automatic regeneration on</bold>")
      msg(" <#A8FF60>| <#C8C8C8>Every <white>/packs reload<#C8C8C8> regenerates ${label(size)}.")
      msg(" <#A8FF60>| <#C8C8C8>Turn it off with <white>/packs auto off<#C8C8C8>.")
    }.apply {
      addSequentialArg("<radius>") { SIZES + "off" }
    }

    sub("errors") {
      PackProblemsChat.show(sender, optionalInt(index = 0) ?: 1)
    }
  }
}
