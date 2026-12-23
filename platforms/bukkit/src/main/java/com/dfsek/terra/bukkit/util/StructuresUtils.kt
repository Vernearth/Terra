package com.dfsek.terra.bukkit.util

import com.dfsek.terra.api.util.collection.*
import com.dfsek.terra.bukkit.world.*
import org.bukkit.*

object StructuresUtils {

  /**
   * Default ignored material set for structures.
   */
  @JvmField
  val DEFAULT_IGNORED_LOADS: MaterialSetFilter = MaterialSetFilter.of(BukkitAdapter.adapt(Material.AIR))

  /**
   * Default ignored material set for structures.
   */
  @JvmField
  val DEFAULT_IGNORED_PLACES: MaterialSetFilter = MaterialSetFilter.blacklist(BukkitAdapter.adapt(Material.AIR))
}
