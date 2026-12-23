package com.dfsek.terra.bukkit.structure

import com.dfsek.tectonic.api.depth.DepthTracker
import com.dfsek.tectonic.api.exception.LoadException
import com.dfsek.tectonic.api.loader.ConfigLoader
import com.dfsek.tectonic.api.loader.type.TypeLoader
import com.dfsek.terra.api.config.ConfigPack
import java.lang.reflect.AnnotatedType

/** A number, or a range to pick from: `3` or `-2..4`. */
class Span(val range: IntRange) {
  companion object {
    @JvmField
    val ZERO = Span(0..0)

    @JvmField
    val LOADER = TypeLoader<Span> { _: AnnotatedType, value: Any, _: ConfigLoader, depth: DepthTracker ->
      if (value is Number) return@TypeLoader Span(value.toInt()..value.toInt())
      val parts = value.toString().split("..").map { it.trim().toIntOrNull() ?: throw LoadException("\"$value\" is not a number or a range like -2..4", depth) }
      if (parts.size !in 1..2 || parts.last() < parts.first()) throw LoadException("\"$value\" is not a number or a range like -2..4 (the smaller first)", depth)
      Span(parts.first()..parts.last())
    }
  }
}

/** The files of a structure, with weights. */
class Schematics(val files: Map<String, Int>) {
  companion object {
    @JvmField
    val NONE = Schematics(emptyMap())

    @JvmField
    val LOADER = TypeLoader<Schematics> { _: AnnotatedType, value: Any, _: ConfigLoader, depth: DepthTracker ->
      when (value) {
        is Map<*, *> -> Schematics(value.entries.associate { (name, weight) ->
          name.toString() to ((weight as? Number)?.toInt()?.takeIf { it > 0 } ?: throw LoadException("schematic: the weight of $name must be a whole number above 0", depth))
        })
        is Collection<*> -> Schematics(value.associate { it.toString() to 1 })
        else -> if (value.toString().isEmpty()) NONE else Schematics(mapOf(value.toString() to 1))
      }
    }
  }
}

/** A loot table for all containers, or one for each kind of container or position: `{ default: X, barrel: Y, "3,1,5": Z }`. */
class StructureLoot(val tables: Map<String, String>) {
  companion object {
    @JvmField
    val NONE = StructureLoot(emptyMap())

    @JvmField
    val LOADER = TypeLoader<StructureLoot> { _: AnnotatedType, value: Any, loader: ConfigLoader, depth: DepthTracker ->
      StructureLoot(Extras.loot(Options(mapOf("loot" to value), loader, depth, "loot")))
    }
  }
}

class StructureMarkers(val markers: Map<String, Marker>) {
  companion object {
    @JvmField
    val NONE = StructureMarkers(emptyMap())

    @JvmField
    val LOADER = TypeLoader<StructureMarkers> { _: AnnotatedType, value: Any, loader: ConfigLoader, depth: DepthTracker ->
      StructureMarkers(Extras.markers(Options(mapOf("markers" to value), loader, depth, "markers")))
    }
  }
}

class StructurePieces(val pieces: List<Piece>) {
  companion object {
    @JvmField
    val NONE = StructurePieces(emptyList())

    @JvmField
    val LOADER = TypeLoader<StructurePieces> { _: AnnotatedType, value: Any, loader: ConfigLoader, depth: DepthTracker ->
      StructurePieces(Extras.pieces(Options(mapOf("pieces" to value), loader, depth, "pieces")))
    }
  }
}

object StructureLoaders {
  @JvmStatic
  fun register(pack: ConfigPack) {
    pack.applyLoader(StructureFoundation::class.java, StructureFoundation.LOADER)
    pack.applyLoader(Site::class.java, Site.LOADER)
    pack.applyLoader(Variation::class.java, Variation.LOADER)
    pack.applyLoader(Aging::class.java, Aging.LOADER)
    pack.applyLoader(Style::class.java, Style.LOADER)
    pack.applyLoader(Ground::class.java, Ground.LOADER)
    pack.applyLoader(Schematics::class.java, Schematics.LOADER)
    pack.applyLoader(Span::class.java, Span.LOADER)
    pack.applyLoader(Ruin::class.java, Ruin.LOADER)
    pack.applyLoader(History::class.java, History.LOADER)
    pack.applyLoader(TreeRule::class.java, TreeRule.LOADER)
    pack.applyLoader(Seasons::class.java, Seasons.LOADER)
    pack.applyLoader(StructureLoot::class.java, StructureLoot.LOADER)
    pack.applyLoader(StructureMarkers::class.java, StructureMarkers.LOADER)
    pack.applyLoader(StructurePieces::class.java, StructurePieces.LOADER)
    pack.applyLoader(AssemblyPieces::class.java, AssemblyPieces.LOADER)
    pack.applyLoader(AssemblyStart::class.java, AssemblyStart.LOADER)
    pack.applyLoader(com.dfsek.terra.bukkit.memory.Memory::class.java, com.dfsek.terra.bukkit.memory.Memory.LOADER)
  }
}
