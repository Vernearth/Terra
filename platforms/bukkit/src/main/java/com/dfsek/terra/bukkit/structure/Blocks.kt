package com.dfsek.terra.bukkit.structure

import com.dfsek.terra.api.block.state.BlockState
import com.dfsek.terra.api.world.biome.Biome
import com.dfsek.terra.bukkit.nms.config.VanillaBiomeProperties
import com.dfsek.terra.bukkit.world.BukkitPlatformBiome
import com.dfsek.terra.bukkit.structure.Placement.Companion.column
import com.dfsek.terra.bukkit.structure.Placement.Companion.columnX
import com.dfsek.terra.bukkit.structure.Placement.Companion.columnZ
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.server.MinecraftServer
import net.minecraft.tags.BlockTags
import net.minecraft.world.level.block.*
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import java.util.concurrent.ConcurrentHashMap
import com.dfsek.tectonic.api.loader.type.TypeLoader
import kotlin.math.*

/** Another block of the same shape: stairs stay stairs, with the same facing. */
fun copy(state: BlockState, id: String): BlockState {
  val block = BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(id)).orElse(null) ?: return state
  var made = block.defaultBlockState()
  val from = state.game()
  for (property in from.properties) if (made.hasProperty(property)) made = set(made, property, from)
  return made.terra()
}

@Suppress("UNCHECKED_CAST")
private fun <T : Comparable<T>> set(to: net.minecraft.world.level.block.state.BlockState, property: net.minecraft.world.level.block.state.properties.Property<T>, from: net.minecraft.world.level.block.state.BlockState) =
  to.setValue(property, from.getValue(property))
