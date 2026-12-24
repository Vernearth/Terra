package com.dfsek.terra.bukkit.regen

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import java.io.File
import java.util.UUID

/** Who wants the chunks around regenerated after every reload, and how many. Kept between restarts. */
class AutoRegen(private val file: File) {
  private val radius = Object2IntLinkedOpenHashMap<UUID>()

  init {
    val config = YamlConfiguration.loadConfiguration(file)
    for (key in config.getKeys(false)) runCatching { radius[UUID.fromString(key)] = config.getInt(key) }
  }

  operator fun get(player: Player): Int? = radius[player.uniqueId]

  /** [LOADED] for all the loaded chunks, null to turn it off. */
  operator fun set(player: Player, value: Int?) {
    if (value == null) radius.remove(player.uniqueId) else radius[player.uniqueId] = value
    val config = YamlConfiguration()
    for ((id, chunks) in radius) config.set(id.toString(), chunks)
    config.save(file)
  }

  companion object {
    const val LOADED = 0
  }
}
