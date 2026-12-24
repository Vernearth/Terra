/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.chunkgenerator.generation;


import com.dfsek.terra.addons.chunkgenerator.generation.natural.Waters;
import com.dfsek.terra.api.world.chunk.generation.util.TerrainBlend;
import com.dfsek.terra.addons.chunkgenerator.generation.math.samplers.BlendedSampler;
import com.dfsek.terra.addons.chunkgenerator.config.noise.BiomeNoiseProperties;
import com.dfsek.terra.addons.chunkgenerator.generation.math.SlantCalculationMethod;
import com.dfsek.terra.addons.chunkgenerator.generation.math.interpolation.LazilyEvaluatedInterpolator;
import com.dfsek.terra.addons.chunkgenerator.generation.math.samplers.*;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.AquiferSettings;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.NaturalSettings;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.RiverLevels;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.RiverSettings;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.Storeys;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.Tunnels;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.addons.chunkgenerator.palette.BiomePaletteInfo;
import com.dfsek.terra.addons.chunkgenerator.palette.slant.SlantHolder;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.properties.PropertyKey;
import com.dfsek.terra.api.util.Column;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;
import com.dfsek.terra.api.world.chunk.generation.*;
import com.dfsek.terra.api.world.chunk.generation.util.Palette;
import com.dfsek.terra.api.world.info.WorldProperties;
import com.dfsek.terra.api.world.landscape.GroundSection;
import com.dfsek.terra.api.world.landscape.Landscape;
import org.jetbrains.annotations.NotNull;


public class NoiseChunkGenerator3D implements ChunkGenerator {
  /** Blocks under the ground that stay as they are where a tunnel comes near to it from below. */
  private static final int SOIL = 5;
  private final Platform platform;
  
  private final int highestSea;
  private final Waters waters;
  private final SamplerProvider samplerCache;
  
  private final BlockState air;
  
  private final int carverHorizontalResolution;
  private final int carverVerticalResolution;
  
  private final PropertyKey<BiomePaletteInfo> paletteInfoPropertyKey;
  private final PropertyKey<BiomeNoiseProperties> noisePropertiesKey;
  
  private final SlantCalculationMethod slantCalculationMethod;
  
  private final boolean useSlantPalettes;
  
  /** What the world file of the pack decides, or null. */
  private final GroundSection ground, caves;
  private final LandRelief relief;
  
  private final NaturalSettings natural;
  /** Whether any biome of the pack opens caves with its carving. Without it there is nothing to ask block by block. */
  private final boolean carves;
  private final boolean naturalColumns;
  
  public NoiseChunkGenerator3D(ConfigPack pack, Platform platform, int elevationBlend, int carverHorizontalResolution,
                               int carverVerticalResolution,
                               PropertyKey<BiomeNoiseProperties> noisePropertiesKey,
                               PropertyKey<BiomePaletteInfo> paletteInfoPropertyKey,
                               SlantCalculationMethod slantCalculationMethod, boolean useSlantPalettes) {
    this(pack, platform, elevationBlend, carverHorizontalResolution, carverVerticalResolution, noisePropertiesKey,
      paletteInfoPropertyKey, slantCalculationMethod, useSlantPalettes, NaturalSettings.OFF);
  }
  
  public NoiseChunkGenerator3D(ConfigPack pack, Platform platform, int elevationBlend, int carverHorizontalResolution,
                               int carverVerticalResolution,
                               PropertyKey<BiomeNoiseProperties> noisePropertiesKey,
                               PropertyKey<BiomePaletteInfo> paletteInfoPropertyKey,
                               SlantCalculationMethod slantCalculationMethod, boolean useSlantPalettes,
                               NaturalSettings natural) {
    this.natural = natural;
    this.naturalColumns = natural.paletteDepth() != null || natural.aquifers() != null || natural.carverEdge() != null ||
                          natural.rivers() != null || natural.riverLevels() != null || natural.waters() != null || natural.tunnels() != null || natural.storeys() != null;
    this.platform = platform;
    this.air = platform.getWorldHandle().air();
    this.waters = natural.waters() == null ? null : new Waters(natural.waters(), natural.waterLayers(), platform);
    this.carverHorizontalResolution = carverHorizontalResolution;
    this.carverVerticalResolution = carverVerticalResolution;
    this.paletteInfoPropertyKey = paletteInfoPropertyKey;
    this.noisePropertiesKey = noisePropertiesKey;
    this.slantCalculationMethod = slantCalculationMethod;
    this.useSlantPalettes = useSlantPalettes;
    // The rough edge is also around a carving of 0, so with it every block counts.
    this.carves = natural.carverEdge() != null || pack
      .getBiomeProvider()
      .stream()
      .anyMatch(biome -> biome.getContext().get(noisePropertiesKey).carving() != NoiseSampler.zero());
    int maxBlend = pack
      .getBiomeProvider()
      .stream()
      .map(biome -> biome.getContext().get(noisePropertiesKey))
      .mapToInt(properties -> properties.blendDistance() * properties.blendStep())
      .max()
      .orElse(0);
    
    this.highestSea = pack
      .getBiomeProvider()
      .stream()
      .mapToInt(biome -> biome.getContext().get(paletteInfoPropertyKey).seaLevel())
      .max()
      .orElse(Integer.MAX_VALUE);
    
    this.samplerCache = new SamplerProvider(platform, elevationBlend, noisePropertiesKey, maxBlend, natural);
    Landscape landscape = pack.getContext().has(Landscape.class) ? pack.getContext().get(Landscape.class) : null;
    this.ground = landscape == null ? null : landscape.ground();
    this.caves = landscape == null ? null : landscape.caves();
    this.relief = landscape == null ? null : new LandRelief(pack, landscape, samplerCache, waters, natural.tunnels(), paletteInfoPropertyKey);
    if (landscape != null) landscape.relief(relief);
  }
  
  /**
   * The block of the ground the world file wants, or null for the one of the biome.
   *
   * @param soil solid blocks from this one to the air above, whether a cave opened it or not
   */
  private BlockState decided(boolean cave, int soil, int x, int y, int z, long seed, Biome biome) {
    GroundSection section = cave ? caves : ground;
    if (section == null || soil >= section.layers()) return null;
    Palette palette = section.at(seed, x, y, z, soil, biome);
    return palette == null ? null : palette.get(soil, x, y, z, seed);
  }
  
  /** The rock around a tunnel: the ground of the caves decides it too, with a depth below 0. */
  private BlockState lining(int side, int x, int y, int z, long seed, Biome biome) {
    if (side == 0 || caves == null) return null;
    Palette palette = caves.at(seed, x, y, z, side, biome);
    return palette == null ? null : palette.get(0, x, y, z, seed);
  }
  
  private Palette paletteAt(int x, int y, int z, Sampler3D sampler, BiomePaletteInfo paletteInfo, int depth) {
    SlantHolder slantHolder = paletteInfo.slantHolder();
    Palette normal = paletteInfo.paletteHolder().getPalette(y);
    if (useSlantPalettes && slantHolder.isAboveDepth(depth) && !slantHolder.always(normal, y)) {
      double slant = slantCalculationMethod.slant(sampler, x, y, z);
      if (slantHolder.isInSlantThreshold(slant)) {
        return slantHolder.getPalette(slant).getPalette(y);
      }
    }
    return normal;
  }
  
  /**
   * The column whose palette a column uses. With natural.palette-blend, a column near a border can take the ground of a
   * neighbour a few blocks away: the two surfaces mix in patches over that band instead of meeting on a line.
   */
  private Column<Biome> paletteColumn(BiomeProvider provider, Column<Biome> own, int x, int z, WorldProperties world, long seed) {
    int r = natural.paletteBlend();
    if (r <= 0) return own;
    // Patches (a slow noise) with ragged edges (a fast one), the same for the same place and seed.
    double px = (smooth(x / 6.0, z / 6.0, seed) * 0.65 + (hash(x, z, seed) - 0.5) * 0.7) * r;
    double pz = (smooth(x / 6.0 + 41.3, z / 6.0 - 17.7, seed ^ 0x5DEECE66DL) * 0.65 + (hash(z, x, seed ^ 77) - 0.5) * 0.7) * r;
    int dx = (int) Math.round(px);
    int dz = (int) Math.round(pz);
    if (dx == 0 && dz == 0) return own;
    return provider.getColumn(x + dx, z + dz, world);
  }
  
  private static double hash(int x, int z, long seed) {
    long h = seed * 0x9E3779B97F4A7C15L + x * 0xBF58476D1CE4E5B9L + z * 0x94D049BB133111EBL;
    h ^= h >>> 31;
    h *= 0xD6E8FEB86659FD93L;
    h ^= h >>> 32;
    return (h >>> 11) * 0x1.0p-53;
  }
  
  /** Value noise from -1 to 1. */
  private static double smooth(double x, double z, long seed) {
    int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
    double fx = x - x0, fz = z - z0;
    fx = fx * fx * (3 - 2 * fx);
    fz = fz * fz * (3 - 2 * fz);
    double a = hash(x0, z0, seed), b = hash(x0 + 1, z0, seed), c = hash(x0, z0 + 1, seed), d = hash(x0 + 1, z0 + 1, seed);
    return ((a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fz) * 2 - 1;
  }
  
  @Override
  @SuppressWarnings("try")
  public void generateChunkData(@NotNull ProtoChunk chunk, @NotNull WorldProperties world,
                                @NotNull BiomeProvider biomeProvider,
                                int chunkX, int chunkZ) {
    generateChunkData(chunk, world, biomeProvider, chunkX, chunkZ, null);
  }
  
  @Override
  public int groundHeight(WorldProperties world, int x, int z, BiomeProvider biomeProvider) {
    Sampler3D sampler = samplerCache.get(x, z, world, biomeProvider);
    int cx = Math.floorMod(x, 16), cz = Math.floorMod(z, 16);
    return TerrainBlend.ground(y -> sampler.sample(cx, y, cz) > 0, world.getMinHeight(), world.getMaxHeight());
  }
  
  @Override
  @SuppressWarnings("try")
  public void generateChunkData(@NotNull ProtoChunk chunk, @NotNull WorldProperties world,
                                @NotNull BiomeProvider pack, int chunkX, int chunkZ, TerrainBlend blend) {
    platform.getProfiler().push("chunk_base_3d");
    if (relief != null) relief.heights(world);
    // Only the surface takes the old biomes. The shape of the terrain still comes from the ones of the pack.
    BiomeProvider biomeProvider = blend == null ? pack : blend.biomes(pack);
    int xOrig = (chunkX << 4);
    int zOrig = (chunkZ << 4);
    
    platform.getProfiler().push("terrain_noise");
    Sampler3D terrain = samplerCache.getChunk(chunkX, chunkZ, world, pack);
    platform.getProfiler().pop("terrain_noise");
    Sampler3D sampler = blend == null ? terrain : new BlendedSampler(terrain, blend, world.getMinHeight(), world.getMaxHeight());
    
    long seed = world.getSeed();
    
    LazilyEvaluatedInterpolator carver = !carves ? null : new LazilyEvaluatedInterpolator(pack,
      chunkX,
      chunkZ,
      world.getMaxHeight(),
      noisePropertiesKey, world.getMinHeight(),
      carverHorizontalResolution,
      carverVerticalResolution,
      seed);
    if (naturalColumns) {
      generateNatural(chunk, world, biomeProvider, sampler, carver, blend, xOrig, zOrig, seed);
      platform.getProfiler().pop("chunk_base_3d");
      return;
    }
    for (int x = 0; x < 16; x++) {
      for (int z = 0; z < 16; z++) {
        int paletteLevel = 0;
        int soil = 0;
        boolean cave = false;
        
        int cx = xOrig + x;
        int cz = zOrig + z;
        
        BlockState data;
        Column<Biome> biomeColumn = biomeProvider.getColumn(cx, cz, world);
        Column<Biome> paletteColumn = paletteColumn(biomeProvider, biomeColumn, cx, cz, world, seed);
        for (int y = highest(sampler, x, z, world.getMaxHeight()); y >= world.getMinHeight(); y--) {
          Biome biome = paletteColumn.get(y);
          int above = soil;
          boolean opened = cave;
          soil = 0;
          cave = false;
          
          BiomePaletteInfo paletteInfo = biome.getContext().get(paletteInfoPropertyKey);
          
          int sea = paletteInfo.seaLevel();
          Palette seaPalette = paletteInfo.ocean();
          
          if (sampler.sample(x, y, z) > 0) {
            if (blend != null && blend.isClosed(x, y, z) || carver == null || carver.sample(x, y, z) <= 0) {
              data = decided(opened, above, cx, y, cz, seed, biome);
              if (data == null) data = paletteAt(x, y, z, sampler, paletteInfo, paletteLevel).get(paletteLevel, cx, y, cz, seed);
              soil = above + 1;
              cave = opened;
              chunk.setBlock(x, y, z, data);
              paletteLevel++;
            } else {
              cave = true;
              if (paletteInfo.updatePaletteWhenCarving()) paletteLevel = 0;
              else paletteLevel++;
            }
          } else if (y <= sea) {
            chunk.setBlock(x, y, z, seaPalette.get(sea - y, x + xOrig, y, z + zOrig, seed));
            paletteLevel = 0;
          } else {
            paletteLevel = 0;
          }
        }
      }
    }
    platform.getProfiler().pop("chunk_base_3d");
  }
  
  /**
   * Column loop with the optional natural features: (5) palette depth, (7) aquifers, (8) rough cave walls and
   * (10) rivers. Only used when at least one of them is configured; otherwise the vanilla loop above runs.
   */
  private void generateNatural(ProtoChunk chunk, WorldProperties world, BiomeProvider biomeProvider, Sampler3D sampler,
                               LazilyEvaluatedInterpolator carver, TerrainBlend blend, int xOrig, int zOrig, long seed) {
    AquiferSettings aquifers = natural.aquifers();
    RiverLevels riverLevels = natural.riverLevels();
    RiverSettings rivers = natural.rivers();
    NoiseSampler carverEdge = natural.carverEdge();
    double edgeWidth = natural.carverEdgeWidth();
    int minY = world.getMinHeight();
    Waters.Chunk pools = waters == null ? null : waters.chunk(seed, xOrig, zOrig, minY);
    int maxY = world.getMaxHeight();
    Tunnels.Chunk tunnels = natural.tunnels() == null ? null : natural.tunnels().chunk(seed, xOrig, zOrig);
    Storeys.Chunk storeys = natural.storeys() == null ? null : natural.storeys().chunk(seed, xOrig, zOrig, minY, maxY);
    for (int x = 0; x < 16; x++) {
      for (int z = 0; z < 16; z++) {
        int cx = xOrig + x;
        int cz = zOrig + z;
        
        // (5) thicker or thinner surface layers from region to region
        double depthScale = 1;
        if (natural.paletteDepth() != null) {
          depthScale = Math.max(0.1, 1 + natural.paletteDepthAmount() * natural.paletteDepth().noise(seed, cx, cz));
        }
        
        // (7) local water table
        int aquiferLevel = aquifers == null ? Integer.MIN_VALUE : aquifers.levelAt(seed, cx, cz);
        
        // (10) river channel and valley for this column
        boolean river = false;
        double channel = 0, valley = 0, bed = 0;
        int riverLevel = 0;
        if (rivers != null) {
          double path = rivers.pathValue(seed, cx, cz);
          valley = rivers.valley(path);
          if (valley > 0) {
            riverLevel = Math.max(minY, Math.min(maxY - 1, rivers.waterLevelAt(seed, cx, cz)));
            // Only on land: oceans and deep valleys below the river level are left alone.
            river = sampler.sample(x, riverLevel, z) > 0;
            channel = rivers.channel(path);
            bed = riverLevel - rivers.depth() * channel;
          }
        }
        
        int paletteLevel = 0;
        int soil = 0;
        boolean cave = false;
        int cover = 0; // solid blocks placed above, in this column
        Column<Biome> biomeColumn = biomeProvider.getColumn(cx, cz, world);
        
        // Stepped rivers, only in biomes tagged for them.
        RiverLevels.Profile stepped = RiverLevels.Profile.NONE;
        if (riverLevels != null) {
          stepped = riverLevels.profile(seed, cx, cz);
          // The banks lie outside the river biome, so check the biome at the river centre line.
          if (stepped.active() && !biomeProvider.getBiome(stepped.centreX(), riverLevels.seaLevel(), stepped.centreZ(), seed)
            .getTags().contains(riverLevels.biomeTag())) {
            stepped = RiverLevels.Profile.NONE;
          }
        }
        boolean reachedGround = false;
        
        Column<Biome> paletteColumn = paletteColumn(biomeProvider, biomeColumn, cx, cz, world, seed);
        // A river has water and banks above the ground: there every block counts.
        boolean pooled = pools != null && pools.column(x, z);
        int held = 0; // blocks of rock in a row under the water
        Tunnels.Column tunnel = tunnels == null ? null : tunnels.column(x, z);
        int start = stepped.active() || river ? maxY - 1 : highest(sampler, x, z, maxY);
        for (int y = pooled ? Math.min(maxY - 1, Math.max(start, pools.top())) : start; y >= minY; y--) {
          Biome biome = paletteColumn.get(y);
          int above = soil;
          boolean opened = cave;
          soil = 0;
          cave = false;
          BiomePaletteInfo paletteInfo = biome.getContext().get(paletteInfoPropertyKey);
          int sea = paletteInfo.seaLevel();
          Palette seaPalette = paletteInfo.ocean();
          
          if (stepped.active()) {
            if (stepped.forcedAir(y)) { // above the water / above the bank terrace
              paletteLevel = 0;
              continue;
            }
            if (stepped.water(y)) {
              chunk.setBlock(x, y, z, seaPalette.get(stepped.level() - y, cx, y, cz, seed));
              paletteLevel = 0;
              continue;
            }
            int top = stepped.solidTop();
            if (y <= top && (y > top - 4 || !reachedGround)) {
              // A solid shell at least 4 blocks thick under the water and the banks, filled down to the natural
              // ground where the terrain was lower: water never has air below or beside it.
              if (sampler.sample(x, y, z) > 0 && y <= top - 4) reachedGround = true;
              BlockState bedBlock = stepped.channel() && y >= stepped.bed() - 1 ? riverLevels.bedBlock(cx, y, cz) : null;
              if (bedBlock == null) {
                int level = depthScale == 1 ? paletteLevel : (int) (paletteLevel / depthScale);
                bedBlock = paletteAt(x, y, z, sampler, paletteInfo, level).get(level, cx, y, cz, seed);
              }
              chunk.setBlock(x, y, z, bedBlock);
              soil = above + 1;
              cave = opened;
              paletteLevel++;
              cover++;
              continue;
            }
          }
          
          double density = sampler.sample(x, y, z);
          boolean hollow = tunnel != null && tunnel.open(y) && !(blend != null && blend.isClosed(x, y, z));
          int storey = storeys == null || hollow || density <= 0 || blend != null && blend.isClosed(x, y, z) ? Storeys.CLOSED : storeys.at(x, y, z);
          if (storey >= Storeys.WATER) {
            chunk.setBlock(x, y, z, storey == Storeys.LAVA ? natural.storeys().molten() : seaPalette.get(0, cx, y, cz, seed));
            cave = true;
            paletteLevel = paletteInfo.updatePaletteWhenCarving() ? 0 : paletteLevel + 1;
            continue;
          }
          if (storey == Storeys.OPEN) hollow = true;
          boolean covered = hollow && density > 0;
          // A cave under the bed of a river is no part of it: neither its water nor the rock of its banks goes on down there
          if (pooled && held < BED && y <= pools.top()) held = density > 0 && !hollow ? held + 1 : 0;
          if (pooled && !(covered && held >= BED)) {
            // Lakes at any height: what is done here stays as it is when the game lets the water flow.
            if (pools.air(y) && (tunnel == null || y <= tunnel.roof())) {
              cave = covered || opened;
              paletteLevel = cave && !paletteInfo.updatePaletteWhenCarving() ? paletteLevel + 1 : 0;
              continue;
            }
            BlockState fall = pools.fall(y);
            if (fall != null) {
              chunk.setBlock(x, y, z, fall);
              cave = covered || opened;
              paletteLevel = cave && !paletteInfo.updatePaletteWhenCarving() ? paletteLevel + 1 : 0;
              continue;
            }
            if (pools.pool(y, density > 0 && !hollow)) {
              chunk.setBlock(x, y, z, pools.surface(y, seaPalette.get(pools.level() - y, cx, y, cz, seed)));
              cave = covered || opened;
              paletteLevel = cave && !paletteInfo.updatePaletteWhenCarving() ? paletteLevel + 1 : 0;
              continue;
            }
            if (pools.dam(y, sea)) {
              density = Math.max(density, 1);
              hollow = false;
            }
          }
          if (river) {
            if (y > riverLevel) {
              density -= rivers.valleySlope() * valley * (y - riverLevel); // pull the banks down into a valley
              if (channel > 0) density = Math.min(density, 0); // never a roof over the water
            } else if (channel > 0 && y > bed) {
              chunk.setBlock(x, y, z, seaPalette.get(riverLevel - y, cx, y, cz, seed)); // the river itself
              paletteLevel = 0;
              continue;
            }
          }
          
          if (density > 0) {
            double carve = carver == null ? 0 : carver.sample(x, y, z);
            boolean carved;
            if (hollow) {
              carved = true;
            } else if (pooled && !pools.caves(y) && (tunnel == null || !tunnel.caves(y))) {
              carved = false;
            } else if (storeys != null && !storeys.caves(x, y, z)) {
              carved = false;
            } else if (carverEdge != null && Math.abs(carve) < edgeWidth) {
              carved = carve > carverEdge.noise(seed, cx, y, cz) * edgeWidth; // (8) rough cave walls
            } else {
              carved = carve > 0;
            }
            if (!carved || blend != null && blend.isClosed(x, y, z)) {
              BlockState data = decided(opened, above, cx, y, cz, seed, biome);
              if (data == null && tunnels != null && paletteLevel >= SOIL) data = lining(tunnels.lining(x, y, z), cx, y, cz, seed, biome);
              if (data == null && storeys != null && paletteLevel >= SOIL) data = lining(storeys.lining(x, y, z), cx, y, cz, seed, biome);
              if (data == null) {
                int level = depthScale == 1 ? paletteLevel : (int) (paletteLevel / depthScale);
                data = paletteAt(x, y, z, sampler, paletteInfo, level).get(level, cx, y, cz, seed);
              }
              chunk.setBlock(x, y, z, data);
              soil = above + 1;
              cave = opened;
              paletteLevel++;
              cover++;
            } else {
              cave = true;
              if (isAquifer(aquifers, aquiferLevel, cover, seed, cx, y, cz)) {
                chunk.setBlock(x, y, z, seaPalette.get(aquiferLevel - y, cx, y, cz, seed));
              }
              if (paletteInfo.updatePaletteWhenCarving()) {
                paletteLevel = 0;
              } else {
                paletteLevel++;
              }
            }
          } else if (y <= sea) {
            chunk.setBlock(x, y, z, seaPalette.get(sea - y, cx, y, cz, seed));
            paletteLevel = 0;
          } else {
            if (isAquifer(aquifers, aquiferLevel, cover, seed, cx, y, cz)) {
              chunk.setBlock(x, y, z, seaPalette.get(aquiferLevel - y, cx, y, cz, seed));
            }
            paletteLevel = 0;
          }
        }
      }
    }
  }
  
  /** Above the ground and every sea of the pack there is nothing to do: where to start going down. A biome can have other ones above it. */
  private int highest(Sampler3D sampler, int x, int z, int maxY) {
    return Math.min(maxY - 1, Math.max(sampler.top(x, z), highestSea));
  }
  
  /** How much rock holds the water of a river over a cave. */
  private static final int BED = 4;

  private static boolean isAquifer(AquiferSettings aquifers, int level, int cover, long seed, int x, int y, int z) {
    return aquifers != null && y <= level && cover >= aquifers.minCover() &&
           aquifers.presence().noise(seed, x, y, z) > aquifers.threshold();
  }
  
  @Override
  public BlockState getBlock(WorldProperties world, int x, int y, int z, BiomeProvider biomeProvider) {
    Biome biome = biomeProvider.getBiome(x, y, z, world.getSeed());
    Sampler3D sampler = samplerCache.get(x, z, world, biomeProvider);
    
    BiomePaletteInfo paletteInfo = biome.getContext().get(paletteInfoPropertyKey);
    
    int fdX = Math.floorMod(x, 16);
    int fdZ = Math.floorMod(z, 16);
    
    Palette palette = paletteAt(fdX, y, fdZ, sampler, paletteInfo, 0);
    double noise = sampler.sample(fdX, y, fdZ);
    if (noise > 0) {
      int level = 0;
      for (int yi = world.getMaxHeight() - 1; yi > y; yi--) {
        if (sampler.sample(fdX, yi, fdZ) > 0) level++;
        else level = 0;
      }
      return palette.get(level, x, y, z, world.getSeed());
    } else if (y <= paletteInfo.seaLevel()) {
      return paletteInfo.ocean().get(paletteInfo.seaLevel() - y, x, y, z, world.getSeed());
    } else return air;
  }
  
  @Override
  public Palette getPalette(int x, int y, int z, WorldProperties world, BiomeProvider biomeProvider) {
    return biomeProvider.getBiome(x, y, z, world.getSeed()).getContext().get(paletteInfoPropertyKey).paletteHolder().getPalette(y);
  }
  
  public double getSlant(int x, int y, int z, WorldProperties world, BiomeProvider biomeProvider) {
    int fdX = Math.floorMod(x, 16);
    int fdZ = Math.floorMod(z, 16);
    Sampler3D sampler = samplerCache.get(x, z, world, biomeProvider);
    return slantCalculationMethod.slant(sampler, fdX, y, fdZ);
  }
  
  public SamplerProvider samplerProvider() {
    return samplerCache;
  }
}
