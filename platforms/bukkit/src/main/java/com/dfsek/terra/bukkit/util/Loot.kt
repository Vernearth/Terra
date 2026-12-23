package com.dfsek.terra.bukkit.util

import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.loot.LootTable
import org.bukkit.loot.LootTables
import java.util.Locale

object Loot {
  @JvmStatic
  fun find(name: String): LootTable? {
    runCatching { return LootTables.valueOf(name.uppercase(Locale.ROOT)).lootTable }
    val key = NamespacedKey.fromString(name.lowercase(Locale.ROOT)) ?: return null
    return Bukkit.getLootTable(key)
  }
}
