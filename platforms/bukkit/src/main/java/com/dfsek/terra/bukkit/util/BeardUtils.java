package com.dfsek.terra.bukkit.util;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.world.WritableWorld;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;
import com.dfsek.terra.api.world.chunk.generation.ChunkGenerator;
import com.dfsek.terra.api.world.info.WorldProperties;
import com.dfsek.terra.bukkit.config.PreLoadCompatibilityOptions;
import com.dfsek.terra.bukkit.world.block.data.BukkitBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.structure.*;
import org.bukkit.Material;

import java.util.List;

/**
 * Utility class for handling beard-related terrain modifications.
 */
public final class BeardUtils {
  
  public static final BlockState AIR = BukkitBlockState.newInstance(Material.AIR.createBlockData());
  
  /**
   * Applies beard modifications to a chunk.
   *
   * @param manager       The structure manager
   * @param chunk         The chunk to modify
   * @param world         The world properties
   * @param biomeProvider The biome provider
   * @param options       Compatibility options
   */
  public static void applyBeard(StructureManager manager, ChunkAccess chunk, WorldProperties world, BiomeProvider biomeProvider, PreLoadCompatibilityOptions options, ChunkGenerator gen) {
    var structureWeightSampler = Beardifier.forStructuresInChunk(manager, chunk.getPos());
    var threshold = options.getBeardThreshold();
    var airThreshold = options.getAirThreshold();
    var chunkX = chunk.getPos().x() << 4;
    var chunkZ = chunk.getPos().z() << 4;
    var seed = world.getSeed();
    
    for (var localX = 0; localX < 16; localX++) {
      var x = localX + chunkX;
      for (var localZ = 0; localZ < 16; localZ++) {
        var z = localZ + chunkZ;
        var depth = 0;
        for (var y = world.getMaxHeight() - 1; y >= world.getMinHeight(); y--) {
          var noise = structureWeightSampler.sampleValue(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED, x, y, z);
          
          if (noise > threshold) {
            var palette = gen.getPalette(x, y, z, world, biomeProvider);
            var state = ((BukkitBlockState) palette.get(depth, x, y, z, seed)).getHandle();
            chunk.setBlockState(new BlockPos(localX, y, localZ), state.getState());
            depth++;
          } else if (noise < airThreshold) {
            chunk.setBlockState(new BlockPos(localX, y, localZ), Blocks.AIR.defaultBlockState());
          } else {
            depth = 0;
          }
        }
      }
    }
  }
  
  /**
   * Creates a beardifier for the given chunk.
   *
   * @param minX              The minimum X coordinate of the chunk
   * @param minY              The minimum Y coordinate of the chunk
   * @param minZ              The minimum Z coordinate of the chunk
   * @param maxX              The maximum X coordinate of the chunk
   * @param maxY              The maximum Y coordinate of the chunk
   * @param maxZ              The maximum Z coordinate of the chunk
   * @param terrainAdjustment The terrain adjustment to apply
   * @param groundLevelData   The ground level data
   * @return The beardifier for the chunk
   */
  public static Beardifier createBeardifier(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, TerrainAdjustment terrainAdjustment, int groundLevelData) {
    var box = new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
    var rigid = new Beardifier.Rigid(box, terrainAdjustment, groundLevelData);
    return new Beardifier(List.of(), List.of(), null);
  }
  
  /**
   * Applies beardifier to a chunk.
   *
   * @param beardifier     The beardifier to apply
   * @param chunkX         The X coordinate of the chunk
   * @param chunkZ         The Z coordinate of the chunk
   * @param world          The world to apply the beardifier to
   * @param beardThreshold The beard threshold
   * @param airThreshold   The air threshold
   */
  public static void applyBeard(Beardifier beardifier, int chunkX, int chunkZ, WritableWorld world, double beardThreshold, double airThreshold) {
    var seed = world.getSeed();
    var gen = world.getGenerator();
    var provider = world.getBiomeProvider();
    
    
    for (var localX = 0; localX < 16; localX++) {
      var x = localX + chunkX;
      for (var localZ = 0; localZ < 16; localZ++) {
        var z = localZ + chunkZ;
        var depth = 0;
        for (var y = world.getMaxHeight() - 1; y >= world.getMinHeight(); y--) {
          var noise = beardifier.sampleValue(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED, x, y, z);
          if (noise > beardThreshold) {
            var palette = gen.getPalette(x, y, z, world, provider);
            var state = palette.get(depth, x, y, z, seed);
            world.setBlock(x, y, z, state, false);
            System.out.println("PLACED BLOCK AT " + x + ", " + y + ", " + z);
            depth++;
          } else if (noise < airThreshold) {
            world.setBlock(x, y, z, AIR, false);
          } else {
            depth = 0;
          }
        }
      }
    }
  }
  
  public static void applyBeard(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, TerrainAdjustment terrainAdjustment, int groundLevelData, int chunkX, int chunkZ, WritableWorld world, double beardThreshold, double airThreshold) {
    var seed = world.getSeed();
    var gen = world.getGenerator();
    var provider = world.getBiomeProvider();
    var beardifier = createBeardifier(minX, minY, minZ, maxX, maxY, maxZ, terrainAdjustment, groundLevelData);
    
    // Iterate over every position inside the bounding box
    for (int x = minX; x <= maxX; x++) {
      for (int z = minZ; z <= maxZ; z++) {
        int depth = 0;
        for (int y = minY; y >= maxY; y--) {
          var noise = beardifier.sampleValue(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED, x, y, z);
          if (noise > beardThreshold) {
            var palette = gen.getPalette(x, y, z, world, provider);
            var state = palette.get(depth, x, y, z, seed);
            world.setBlock(x, y, z, state, false);
            depth++;
          } else if (noise < airThreshold) {
            world.setBlock(x, y, z, AIR, false);
          } else {
            depth = 0;
          }
        }
      }
    }
  }
}
