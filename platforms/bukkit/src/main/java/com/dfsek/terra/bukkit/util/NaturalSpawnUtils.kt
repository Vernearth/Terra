package com.dfsek.terra.bukkit.util

import com.dfsek.terra.bukkit.nms.Reflection
import net.minecraft.core.Direction
import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceKey
import net.minecraft.server.MinecraftServer
import net.minecraft.util.RandomSource
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.chunk.ChunkAccess
import net.minecraft.world.level.levelgen.structure.BoundingBox
import net.minecraft.world.level.levelgen.structure.Structure
import net.minecraft.world.level.levelgen.structure.StructureStart
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentPieces

/**
 * Registers a natural spawn for a structure.
 */
object NaturalSpawnUtils {

  /**
   * Registers a natural spawn for a structure: a structure start covering [minX]..[maxX] (and y, z) is added to the
   * chunk, so the structure's spawn overrides (e.g. guardians, witches) apply inside that box.
   *
   * Before: looked up `net.minecraft.core.EnumDirection` and the field `h` by name. Those are Spigot-obfuscated names
   * that do not exist on Mojang-mapped Paper 1.21.11, so every call failed. Now the direction is referenced directly
   * and the bounding box goes through the typed proxy in [Reflection].
   */
  fun registerNaturalSpawns(chunkAccess: ChunkAccess, structure: ResourceKey<Structure>, minX: Int, minY: Int, minZ: Int, maxX: Int, maxY: Int, maxZ: Int, chunkPos: ChunkPos) {
    val structureFeature = MinecraftServer.getServer().registryAccess().lookupOrThrow(Registries.STRUCTURE)
      .get(structure).orElseThrow { IllegalArgumentException("unknown structure $structure") }.value()

    // any piece works as a carrier: the start's bounding box below is what the spawn check uses
    // (Direction.DOWN is the constant the old code meant with the obfuscated `EnumDirection.a`)
    val piece = OceanMonumentPieces.MonumentBuilding(RandomSource.create(), minX, minZ, Direction.DOWN)
    val start = StructureStart(structureFeature, chunkPos, 0, PiecesContainer(listOf(piece)))
    Reflection.STRUCTURE_START.setCachedBoundingBox(start, BoundingBox(minX, minY, minZ, maxX, maxY, maxZ))

    chunkAccess.setStartForStructure(structureFeature, start)
    chunkAccess.addReferenceForStructure(structureFeature, chunkPos.pack())
  }
}
