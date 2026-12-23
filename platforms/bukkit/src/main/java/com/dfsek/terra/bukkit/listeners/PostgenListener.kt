package com.dfsek.terra.bukkit.listeners

import com.dfsek.terra.api.postgen.*
import com.dfsek.terra.bukkit.world.*
import it.unimi.dsi.fastutil.longs.*
import it.unimi.dsi.fastutil.objects.*
import org.bukkit.*
import org.bukkit.event.*
import org.bukkit.event.world.*

/**
 * Listener for post-generation events.
 */
object PostgenListener : Listener {

  /**
   * Chunk post-generation callbacks.
   */
  val callbacks = Long2ObjectOpenHashMap<ObjectArrayList<PostgenCallback>>()

  /**
   * Gets the post-generation callbacks for a chunk.
   */
  fun getCallbacks(chunkPos: Long): ObjectArrayList<PostgenCallback> {
    return callbacks.getOrPut(chunkPos) { ObjectArrayList(256) }
  }

  /**
   * Adds a post-generation callback to a chunk.
   */
  fun addCallback(chunkPos: Long, callback: PostgenCallback) {
    synchronized(callbacks) { getCallbacks(chunkPos).add(callback) } // chunks generate in many threads
  }

  /**
   * Gets the post-generation callbacks for a chunk.
   */
  fun getCallbacks(chunk: Chunk): ObjectArrayList<PostgenCallback> {
    return getCallbacks(asLong(chunk.x, chunk.z))
  }

  /**
   * Adds a post-generation callback to a chunk.
   */
  fun addCallback(chunk: Chunk, callback: PostgenCallback) {
    addCallback(asLong(chunk.x, chunk.z), callback)
  }

  /**
   * Gets the post-generation callbacks for a chunk.
   */
  fun getCallbacks(globalX: Int, globalZ: Int): ObjectArrayList<PostgenCallback> {
    return getCallbacks(asLong(globalX shr 4, globalZ shr 4))
  }

  /**
   * Adds a post-generation callback to a chunk.
   */
  fun addCallback(globalX: Int, globalZ: Int, callback: PostgenCallback) {
    addCallback(asLong(globalX shr 4, globalZ shr 4), callback)
  }

  /**
   * Converts a chunk position to a long.
   */
  fun asLong(x: Int, z: Int): Long {
    return x.toLong() and 4294967295L or ((z.toLong() and 4294967295L) shl 32)
  }

  /**
   * Handles post-generation of chunks.
   */
  @EventHandler(priority = EventPriority.LOW)
  fun ChunkLoadEvent.onPostgen() {
    if (isNewChunk) com.dfsek.terra.bukkit.structure.StructureStats.chunks.increment()
    // A structure can also reach a chunk that was already there: it gets its part when it loads.
    if (com.dfsek.terra.bukkit.regen.ChunkRegen.isTerra(world) || com.dfsek.terra.bukkit.regen.ChunkRegen.isHidden(world)) {
      val pos = asLong(chunk.x, chunk.z)
      val callbacks = synchronized(callbacks) { callbacks.remove(pos) } ?: return
      if (com.dfsek.terra.bukkit.regen.ChunkRegen.isHidden(world)) {
        com.dfsek.terra.bukkit.regen.ChunkRegen.keepPostgen(world, pos, callbacks)
        return
      }
      val terraWorld = BukkitAdapter.adapt(world)
      val terraChunk = BukkitAdapter.adapt(chunk)
      for (callback in callbacks) {
        callback.postgen(terraWorld, terraChunk)
      }
    }
  }
}
