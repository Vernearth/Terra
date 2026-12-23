package com.dfsek.terra.bukkit.listeners

import com.dfsek.terra.api.world.landscape.Landscape
import com.dfsek.terra.bukkit.util.*
import org.bukkit.*
import org.bukkit.block.*
import org.bukkit.block.data.*
import org.bukkit.event.*
import org.bukkit.event.block.*
import org.bukkit.event.player.*
import org.bukkit.plugin.*

/**
 * Holds the rivers that go down in layers (`natural.water-layers`). The game only knows water that gets an eighth lower with each block
 * from its source, so the first time a block changes next to a river it would dry some of it and flood the rest. Here the water that the
 * pack put in a place stays as it is, and comes back where a block was taken out of the surface. Everything else flows as always: a hole
 * in the bank still lets the river out. What stays and what flows is in [RiverRules].
 */
class RiverWater(private val plugin: Plugin) : Listener {
  private val levels = Array(16) { level -> (Material.WATER.createBlockData() as Levelled).also { it.level = level } }

  /** The river of a world, or null when it has none in layers. */
  private fun rules(world: World): RiverRules? {
    val context = world.getPack()?.context ?: return null
    if (!context.has(Landscape::class.java)) return null
    return context.get(Landscape::class.java).relief()?.let { RiverRules(it, world.seed) }
  }

  private fun isWater(block: Block) = block.type == Material.WATER

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onLevel(event: FluidLevelChangeEvent) {
    val block = event.block
    if (!isWater(block)) return
    val change = rules(block.world)?.change(block.x, block.y, block.z, (block.blockData as Levelled).level) ?: return
    when (change) {
      RiverRules.FREE -> return
      RiverRules.KEEP -> {
        event.isCancelled = true
        closeHoles(block)
      }
      else -> event.newData = levels[change]
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onFlow(event: BlockFromToEvent) {
    val from = event.block
    if (!isWater(from)) return
    val to = event.toBlock
    val rules = rules(from.world) ?: return
    if (rules.flows(from.x, from.y, from.z, to.x, to.y, to.z)) return
    event.isCancelled = true
    val level = rules.surface(to.x, to.y, to.z)
    if (level != RiverRules.FREE && to.isEmpty) to.setBlockData(levels[level], false)
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  fun onBreak(event: BlockBreakEvent) = heal(event.block)

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  fun onFill(event: PlayerBucketFillEvent) = heal(event.block)

  /** Water whose level is held does not run in that tick, so what an explosion, a piston or a command emptied next to it is closed here. */
  private fun closeHoles(block: Block) {
    for (side in SIDES) {
      if (!block.world.isChunkLoaded((block.x + side.modX) shr 4, (block.z + side.modZ) shr 4)) continue
      val near = block.getRelative(side)
      if (near.isEmpty) heal(near)
    }
  }

  /** A place of the surface that was emptied is water again, if there still is a river around it. */
  private fun heal(block: Block) {
    val level = rules(block.world)?.surface(block.x, block.y, block.z) ?: return
    if (level == RiverRules.FREE) return
    plugin.server.scheduler.runTask(plugin, Runnable {
      if (!block.isEmpty || !isWater(block.getRelative(BlockFace.DOWN)) && SIDES.none { isWater(block.getRelative(it)) }) return@Runnable
      block.setBlockData(levels[level], false)
    })
  }

  private companion object {
    val SIDES = arrayOf(BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST)
  }
}
