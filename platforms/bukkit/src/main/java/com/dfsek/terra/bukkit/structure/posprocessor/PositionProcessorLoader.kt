package com.dfsek.terra.bukkit.structure.posprocessor

import com.dfsek.tectonic.api.depth.*
import com.dfsek.tectonic.api.exception.*
import com.dfsek.tectonic.api.loader.*
import com.dfsek.tectonic.api.loader.type.*
import com.dfsek.terra.api.world.*
import java.lang.reflect.*

/**
 * Type loader for [PositionProcessor] implementations.
 *
 * Supports loading from:
 * - String format: "offset:x,y,z" or "gravity:HEIGHTMAP"
 * - Map format: { type: "offset", x: 0, y: 0, z: 0 } or { type: "gravity", heightMap: "WORLD_SURFACE" }
 */
class PositionProcessorLoader : TypeLoader<PositionProcessor> {
  override fun load(type: AnnotatedType, value: Any, loader: ConfigLoader, tracker: DepthTracker): PositionProcessor {
    return when (value) {
      is String -> parseAsString(value, tracker)
      is Map<*, *> -> parseAsMap(value, tracker)
      else -> throw LoadException("Position processor must be a string or map, not ${value.javaClass.simpleName}", tracker)
    }
  }

  private fun parseAsString(value: String, tracker: DepthTracker): PositionProcessor {
    if (value.startsWith("offset:")) {
      val coords = value.substringAfter(":").split(",").map { it.trim() }.map { it.toIntOrNull() ?: throw LoadException("Invalid offset value: $it", tracker) }

      return when (coords.size) {
        1 -> OffsetPositionProcessor(coords[0], 0, 0)
        2 -> OffsetPositionProcessor(coords[0], coords[1], 0)
        3 -> OffsetPositionProcessor(coords[0], coords[1], coords[2])
        else -> throw LoadException("Offset must have 1-3 values (x,y,z), got ${coords.size}", tracker)
      }
    } else if (value.startsWith("gravity")) {
      val heightMapStr = value.substringAfter(":", "WORLD_SURFACE").trim()
      val heightMap = try {
        HeightMap.valueOf(heightMapStr.uppercase())
      } catch (e: IllegalArgumentException) {
        throw LoadException("Invalid height map type: $heightMapStr. Valid values: ${HeightMap.entries.joinToString()}", e, tracker)
      }
      return GravityPositionProcessor(heightMap)
    }

    throw LoadException("Invalid position processor format. Must start with 'offset:' or 'gravity:'", tracker)
  }

  private fun parseAsMap(value: Map<*, *>, tracker: DepthTracker): PositionProcessor {
    val type = value["type"]?.toString()?.lowercase() ?: throw LoadException("Position processor must have a 'type' field", tracker)

    return when (type) {
      "offset" -> {
        val x = (value["x"] as? Number)?.toInt() ?: 0
        val y = (value["y"] as? Number)?.toInt() ?: 0
        val z = (value["z"] as? Number)?.toInt() ?: 0
        OffsetPositionProcessor(x, y, z)
      }

      "gravity" -> {
        val heightMapStr = (value["heightMap"] as? String)?.uppercase() ?: "WORLD_SURFACE"
        val heightMap = try {
          HeightMap.valueOf(heightMapStr)
        } catch (e: IllegalArgumentException) {
          throw LoadException("Invalid height map type: $heightMapStr. Valid values: ${HeightMap.entries.joinToString()}", e, tracker)
        }

        GravityPositionProcessor(heightMap)
      }

      else -> throw LoadException("Unknown position processor type: $type. Valid types: offset, gravity", tracker)
    }
  }
}
