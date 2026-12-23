package com.dfsek.terra.bukkit.mythic

import io.lumine.mythic.bukkit.BukkitAPIHelper
import io.lumine.mythic.bukkit.MythicBukkit
import org.bukkit.Location

/**
 * Direct calls to the MythicMobs API (compileOnly + softdepend). Kept in a separate object so the
 * MythicMobs classes are only loaded after [MythicSpawns] confirms the plugin is active: without it, Terra keeps
 * working.
 */
internal object MythicBridge {
  private val api: BukkitAPIHelper by lazy { MythicBukkit.inst().apiHelper }

  /** Forces the API to resolve now (so an error shows up on enable, not on the first spawn). */
  fun init() { api }

  fun exists(mob: String): Boolean = api.getMythicMob(mob) != null

  fun spawn(mob: String, at: Location, level: Int): org.bukkit.entity.Entity? = api.spawnMythicMob(mob, at, level)
}
