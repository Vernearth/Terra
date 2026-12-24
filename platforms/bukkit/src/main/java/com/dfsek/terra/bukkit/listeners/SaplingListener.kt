package com.dfsek.terra.bukkit.listeners

import com.dfsek.terra.api.structure.Structure
import com.dfsek.terra.bukkit.structure.Growth
import com.dfsek.terra.bukkit.structure.SaplingOptions
import com.dfsek.terra.bukkit.structure.Trees
import com.dfsek.terra.bukkit.structure.game
import com.dfsek.terra.bukkit.util.getPack
import com.dfsek.terra.bukkit.world.BukkitAdapter
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import net.minecraft.core.BlockPos
import net.minecraft.world.level.block.SaplingBlock
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.data.BlockData
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.world.StructureGrowEvent
import org.bukkit.event.world.WorldUnloadEvent
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.concurrent.ThreadLocalRandom

/**
 * Every sapling grows into a tree of the pack. The blocks of the event are changed, before anyone else looks at it: what protects
 * a claim sees the tree that really comes, and can refuse it or take blocks out as with any tree of the game.
 */
class SaplingListener(private val plugin: Plugin) : Listener {
  private data class Place(val world: UUID, val x: Int, val z: Int)

  /** What grows around, by squares of 8 blocks. Reading a place takes too long for the thread of the server, so it is done before. */
  private val places = object : LinkedHashMap<Place, Map<Structure, Double>>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<Place, Map<Structure, Double>>) = size > 2048
  }
  private val asked = ObjectOpenHashSet<Place>()

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOWEST)
  fun StructureGrowEvent.onSaplingGrow() {
    val (kind, four) = Trees.sapling(species) ?: return
    val world = location.world ?: return
    val pack = world.getPack() ?: return
    val options = if (pack.context.has(SaplingOptions::class.java)) pack.context.get(SaplingOptions::class.java) else return
    if (!options.enabled) return
    val y = location.blockY
    val corner = square(location, four)
    val x = corner?.blockX ?: location.blockX
    val z = corner?.blockZ ?: location.blockZ
    val biome = pack.biomeProvider.getBiome(x, y, z, world.seed) ?: return
    val terra = BukkitAdapter.adapt(world)

    val place = Place(world.uid, x shr 3, z shr 3)
    var around = places[place]
    if (around == null) {
      val block = (world as CraftWorld).handle.getBlockState(BlockPos(location.blockX, y, location.blockZ)).block
      if (block is SaplingBlock && Trees.readsThePlace(pack, biome)) {
        isCancelled = true
        read(place, location.clone(), block) { Trees.around(pack, terra, biome, x, z) }
        return
      }
      around = Trees.around(pack, terra, biome, x, z, false)
      if (!Trees.readsThePlace(pack, biome)) places[place] = around
    }

    val random = java.util.Random(ThreadLocalRandom.current().nextLong())
    val trees = Trees.candidates(pack, options, kind, corner != null, around, random)
    if (trees.isEmpty()) return
    val grown = Growth.grow(trees, terra, x, y, z, corner != null, random) { cx, cz -> world.isChunkLoaded(cx shr 4, cz shr 4) }
    if (grown == null) {
      if (options.withoutRoom == SaplingOptions.WithoutRoom.WAIT) isCancelled = true
      return
    }
    blocks.clear()
    for ((at, state) in grown.second) {
      if (at.y < world.minHeight || at.y >= world.maxHeight) continue
      val block = world.getBlockAt(at.x, at.y, at.z).state
      block.blockData = org.bukkit.craftbukkit.block.data.CraftBlockData.createData(state.game())
      blocks.add(block)
    }
  }

  /** Learns what grows in a place, and then the sapling grows. */
  private fun read(place: Place, at: Location, sapling: SaplingBlock, look: () -> Map<Structure, Double>) {
    if (!asked.add(place)) return
    Bukkit.getScheduler().runTaskAsynchronously(plugin, Runnable {
      val found = try {
        look()
      } catch (problem: Exception) {
        plugin.slF4JLogger.error("Could not read what grows at {} {} in {}", at.blockX, at.blockZ, at.world.name, problem)
        emptyMap()
      }
      Bukkit.getScheduler().runTask(plugin, Runnable {
        asked.remove(place)
        places[place] = found
        val world = at.world
        if (Bukkit.getWorld(world.uid) !== world || !world.isChunkLoaded(at.blockX shr 4, at.blockZ shr 4)) return@Runnable
        val level = (world as CraftWorld).handle
        val pos = BlockPos(at.blockX, at.blockY, at.blockZ)
        val state = level.getBlockState(pos)
        if (state.block === sapling) sapling.advanceTree(level, pos, state, level.random)
      })
    })
  }

  @EventHandler
  fun WorldUnloadEvent.onUnload() {
    places.keys.removeIf { it.world == world.uid }
  }

  companion object {
    /** The corner with the smallest x and z of four equal saplings in a square, one of them at a place. Null when there is no square. */
    fun square(at: Location, sure: Boolean): Location? {
      val world: World = at.world
      val type = world.getBlockAt(at).type
      fun four(x: Int, z: Int, type: Material) = (0..1).all { dx -> (0..1).all { dz -> world.getBlockAt(x + dx, at.blockY, z + dz).type == type } }
      for (dx in 0 downTo -1) for (dz in 0 downTo -1) if (org.bukkit.Tag.SAPLINGS.isTagged(type) && four(at.blockX + dx, at.blockZ + dz, type)) {
        return Location(world, (at.blockX + dx).toDouble(), at.y, (at.blockZ + dz).toDouble())
      }
      return if (sure) at else null
    }
  }
}
