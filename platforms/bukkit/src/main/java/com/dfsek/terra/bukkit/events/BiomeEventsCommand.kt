package com.dfsek.terra.bukkit.events

import com.dfsek.terra.bukkit.command.*

/**
 * /terraevents: looks at the biome events of the place where the player stands, and tries them.
 *   /terraevents list            events of this biome (index, type, chance, cooldown)
 *   /terraevents trigger <n>     runs event n now (ignores chance, cooldown and conditions)
 *   /terraevents cost            how long the events take
 *   /terraevents types           the types of event there are
 */
fun biomeEventsCommand() {
  ComplexCommand("terraevents|biomeevents", permission = "terra.events") {
    sub("list", sender = Sender.PLAYER) {
      val biome = getBiomeId(player)
      val events = BiomeEventRegistry.getEvents(biome)?.events.orEmpty()
      if (events.isEmpty()) {
        msg("<#8C8C8C>No events in <white>$biome</white>.")
        return@sub
      }
      msg("<#7AE7FF>Events of <white>$biome</white>:")
      events.forEachIndexed { i, e ->
        msg(" <white>$i</white> <#FFD65C>${e.id}</#FFD65C> <#8C8C8C>chance ${e.probability} · global ${e.globalCooldown}s · player ${e.playerCooldown}s")
      }
    }

    sub("trigger", sender = Sender.PLAYER) {
      val index = optionalInt(0)!!
      val biome = getBiomeId(player)
      val events = BiomeEventRegistry.getEvents(biome)?.events.orEmpty()
      val event = events.getOrNull(index) ?: fail("<red>There is no event $index in $biome (see /terraevents list).")
      val ctx = BiomeEventContext(player, player.world, 0)
      with(event) { ctx.run() }
      msg("<#7CD957>✔ ${event.id} started.")
    }.apply {
      addSequentialArg("<index>") { context -> BiomeEventRegistry.getEvents(getBiomeId(context.player))?.events.orEmpty().indices.map { it.toString() } }
    }

    sub("cost") {
      msg("<#7AE7FF>Cost of each second of game, with all players:")
      msg(" <white>main thread <#FFD65C>${"%.3f".format(BiomeEventScheduler.cost / 1e6)} ms")
      msg(" <white>sound and particle thread <#FFD65C>${"%.3f".format(Ambience.cost / 1e6)} ms")
    }

    sub("types") {
      msg("<#7AE7FF>Types: <white>${BiomeEventRegistry.types.keys.sorted().joinToString(", ")}")
    }
  }
}
