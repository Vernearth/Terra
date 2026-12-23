package com.dfsek.terra.bukkit.entity

import com.dfsek.terra.api.entity.ItemFrame
import com.dfsek.terra.api.inventory.*
import com.dfsek.terra.bukkit.*
import org.bukkit.entity.Entity

/**
 * Bukkit implementation of ItemFrame
 */
class BukkitItemFrame(entity: Entity, override var item: ItemStack) : BukkitEntity(entity), ItemFrame
