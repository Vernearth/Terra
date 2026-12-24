package com.dfsek.terra.bukkit.nms;

import com.dfsek.terra.api.world.chunk.generation.util.TerrainBlend;
import com.dfsek.terra.config.pack.PackVersion;
import com.dfsek.terra.bukkit.generator.BukkitChunkGeneratorWrapper;
import com.dfsek.terra.bukkit.nms.dimension.DimensionOptions;
import com.dfsek.terra.bukkit.nms.dimension.TerraDimensions;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import java.util.Set;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;
import com.dfsek.terra.api.world.info.WorldProperties;
import com.dfsek.terra.bukkit.config.PreLoadCompatibilityOptions;
import com.dfsek.terra.bukkit.util.BeardUtils;
import com.dfsek.terra.bukkit.world.BukkitWorldProperties;
import com.mojang.serialization.MapCodec;
import it.unimi.dsi.fastutil.longs.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.*;
import org.bukkit.craftbukkit.block.data.CraftBlockData;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;
import org.slf4j.*;

import java.util.*;
import java.util.concurrent.CompletableFuture;


public class NMSChunkGeneratorDelegate extends ChunkGenerator {
    private static final Logger LOGGER = LoggerFactory.getLogger(NMSChunkGeneratorDelegate.class);
    
    /** The step of the game that chooses the biomes is long before the terrain: the pack that chose them, until the terrain is there. */
    private static final org.bukkit.NamespacedKey BIOMES = new org.bukkit.NamespacedKey("terra", "biomes_version");
    /** The chunk kept some biomes of the chunks around it. */
    private static final org.bukkit.NamespacedKey KEPT = new org.bukkit.NamespacedKey("terra", "kept_biomes");
    
    private volatile com.dfsek.terra.api.world.chunk.generation.ChunkGenerator delegate;
    private final ChunkGenerator vanilla;
    private volatile ConfigPack pack;
    private final long seed;
    /** The limits of the world when it is the pack's own dimension; null = the ones of the vanilla generator. */
    private final Level dimension;
    
    public NMSChunkGeneratorDelegate(ChunkGenerator vanilla, ConfigPack pack, NMSBiomeProvider biomeProvider, Level level) {
        super(biomeProvider);
        this.delegate = pack.getGeneratorProvider().newInstance(pack);
        this.vanilla = vanilla;
        this.pack = pack;
        this.seed = ((ServerLevel) level).getSeed();
        this.dimension = TerraDimensions.isDimensionOf(level, pack) ? level : null;
    }
    
    @Override
    protected @NotNull MapCodec<? extends ChunkGenerator> codec() {
        return MapCodec.assumeMapUnsafe(CODEC);
    }
    
    @Override
    public void applyBiomeDecoration(@NotNull WorldGenLevel world, @NotNull ChunkAccess chunk, @NotNull StructureManager structureAccessor) {
        vanilla.applyBiomeDecoration(world, chunk, structureAccessor);
    }
    
    /**
     * The question whether a world wants the structures of the game is asked by the generator behind {@link #vanilla}, which the game does not
     * see. One that is only started gets no blocks, but the ground is still shaped for it.
     */
    @Override
    public void createStructures(@NotNull RegistryAccess registryAccess, @NotNull ChunkGeneratorStructureState state, @NotNull StructureManager structureManager, @NotNull ChunkAccess chunk,
                                 @NotNull net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates, @NotNull net.minecraft.resources.ResourceKey<Level> level) {
        if (!pack.vanillaStructures()) return;
        super.createStructures(registryAccess, state, structureManager, chunk, templates, level);
    }
    
    @Override
    public void spawnOriginalMobs(@NotNull WorldGenRegion region) {
        vanilla.spawnOriginalMobs(region);
    }
    
    @Override
    public int getGenDepth() {
        return dimension != null ? dimension.getHeight() : vanilla.getGenDepth();
    }
    
    /**
     * Since 26.3 the game builds terrain, surface and caves in one step. Terra's terrain comes from the Bukkit generator
     * behind {@link #vanilla}; its surface and caves are part of it, so only the structure beards are left to do.
     */
    @Override
    public @NonNull CompletableFuture<ChunkAccess> buildTerrain(@NotNull ChunkAccess chunk, @NotNull Blender blender, @NotNull RandomState noiseConfig, @NotNull StructureManager structureAccessor, @NotNull BiomeManager biomeManager, WorldGenRegion carverBiomeRegion, @NotNull Set<Holder<Biome>> possibleBiomes) {
        // A reload can come at any time. Everything in the chunk is of the pack it starts with.
        ConfigPack pack;
        com.dfsek.terra.api.world.chunk.generation.ChunkGenerator delegate;
        synchronized (this) {
            pack = this.pack;
            delegate = this.delegate;
        }
        BukkitChunkGeneratorWrapper wrapper = carverBiomeRegion != null && carverBiomeRegion.getMinecraftWorld().getWorld().getGenerator() instanceof BukkitChunkGeneratorWrapper found ? found : null;
        TerrainBlend blend = wrapper == null ? null : blend(chunk, carverBiomeRegion, pack, delegate);
        if (wrapper != null) wrapper.prepare(chunk.getPos().x(), chunk.getPos().z(), pack, delegate, blend);
        return vanilla.buildTerrain(chunk, blender, noiseConfig, structureAccessor, biomeManager, carverBiomeRegion, possibleBiomes).thenApply(c -> {
            if (!version(pack).equals(c.persistentDataContainer.get(BIOMES, org.bukkit.persistence.PersistentDataType.STRING))) fillBiomes(c, pack.getBiomeProvider());
            c.persistentDataContainer.remove(BIOMES);
            if (blend != null && blend.hasOtherBiome()) {
                keepBiomes(c, blend, pack);
                c.persistentDataContainer.set(KEPT, org.bukkit.persistence.PersistentDataType.BOOLEAN, true);
            }
            var compatibilityOptions = pack.getContext().get(PreLoadCompatibilityOptions.class);
            if (compatibilityOptions.isBeard() && pack.vanillaStructures()) {
                var level = Reflection.STRUCTURE_MANAGER.getLevel(structureAccessor);
                var biomeProvider = pack.getBiomeProvider();
                BeardUtils.applyBeard(structureAccessor, chunk, worldProperties(level.getMinecraftWorld().getWorld()), biomeProvider, compatibilityOptions, delegate);
            }
            return c;
        });
    }
    
    private static String version(ConfigPack pack) {
        return pack.getContext().has(PackVersion.class) ? pack.getContext().get(PackVersion.class).id() : "";
    }
    
    @Override
    public @NotNull CompletableFuture<ChunkAccess> createBiomes(@NotNull RandomState noiseConfig, @NotNull Blender blender, @NotNull StructureManager structureAccessor, @NotNull ChunkAccess chunk) {
        ConfigPack before = pack;
        return super.createBiomes(noiseConfig, blender, structureAccessor, chunk).thenApply(c -> {
            // Without the mark, the terrain step chooses them again.
            if (before == pack) c.persistentDataContainer.set(BIOMES, org.bukkit.persistence.PersistentDataType.STRING, version(before));
            return c;
        });
    }
    
    /** The biomes were chosen by another version of the pack than the one that makes the terrain. */
    private void fillBiomes(ChunkAccess chunk, BiomeProvider provider) {
        var resolver = ((NMSBiomeProvider) getBiomeSource()).resolver(provider);
        int startX = chunk.getPos().getMinBlockX() >> 2, startZ = chunk.getPos().getMinBlockZ() >> 2;
        for (int y = chunk.getMinY(); y <= chunk.getMaxY(); y += 4) {
            var section = chunk.getSection(chunk.getSectionIndex(y));
            for (int x = 0; x < 4; x++) {
                for (int z = 0; z < 4; z++) section.setNoiseBiome(x, (y >> 2) & 3, z, resolver.getNoiseBiome(startX + x, y >> 2, startZ + z));
            }
        }
    }
    
    /**
     * The biomes for the trees and plants of a chunk. Usually the ones of the pack; but where the terrain is of another version,
     * or kept a biome of its neighbours, the ones that the chunk has.
     */
    public BiomeProvider featureBiomes(net.minecraft.world.level.WorldGenLevel region, int chunkX, int chunkZ, ConfigPack pack) {
        BiomeProvider provider = pack.getBiomeProvider();
        ChunkAccess center = region.getChunk(chunkX, chunkZ);
        String made = OldTerrain.version(center);
        if (made == null || made.equals(version(pack)) && !center.persistentDataContainer.has(KEPT)) return provider;
        Map<net.minecraft.resources.Identifier, com.dfsek.terra.api.world.biome.Biome> known = joins(pack).biomes();
        return new BiomeProvider() {
            @Override
            public com.dfsek.terra.api.world.biome.Biome getBiome(int x, int y, int z, long seed) {
                if (Math.abs((x >> 4) - chunkX) > 1 || Math.abs((z >> 4) - chunkZ) > 1) return provider.getBiome(x, y, z, seed);
                ChunkAccess chunk = region.getChunk(x >> 4, z >> 4);
                int inside = Math.clamp(y, chunk.getMinY(), chunk.getMaxY());
                var biome = chunk.getNoiseBiome(x >> 2, inside >> 2, z >> 2).unwrapKey().map(key -> known.get(key.identifier())).orElse(null);
                return biome != null ? biome : provider.getBiome(x, y, z, seed);
            }
            
            @Override
            public java.util.Optional<com.dfsek.terra.api.world.biome.Biome> getBaseBiome(int x, int z, long seed) {
                return java.util.Optional.of(getBiome(x, Integer.MAX_VALUE, z, seed));
            }
            
            @Override
            public Iterable<com.dfsek.terra.api.world.biome.Biome> getBiomes() {
                return provider.getBiomes();
            }
        };
    }
    
    /** Edges of the chunks from before the pack changed, and the biomes of the pack. Both are for the current pack only. */
    private record Joins(ConfigPack pack, Map<Long, List<TerrainBlend.Edge>> edges, Map<net.minecraft.resources.Identifier, com.dfsek.terra.api.world.biome.Biome> biomes) {}
    
    private volatile Joins joins = null;
    
    private Joins joins(ConfigPack pack) {
        Joins current = joins;
        if (current == null || current.pack() != pack) {
            synchronized (this) {
                current = joins;
                if (current == null || current.pack() != pack) {
                    com.github.benmanes.caffeine.cache.Cache<Long, List<TerrainBlend.Edge>> edges =
                        com.github.benmanes.caffeine.cache.Caffeine.newBuilder().maximumSize(8192).build();
                    joins = current = new Joins(pack, edges.asMap(), OldTerrain.biomes(pack));
                }
            }
        }
        return current;
    }
    
    /** After a reload: structures, spawns and joins follow the new pack too. */
    public synchronized void setPack(ConfigPack pack) {
        this.pack = pack;
        this.delegate = pack.getGeneratorProvider().newInstance(pack);
        this.joins = null;
        if (getBiomeSource() instanceof NMSBiomeProvider biomes) biomes.setDelegate(pack.getBiomeProvider());
    }
    
    /** Marks the chunk with the version of the pack, and finds out how it joins the ones of other versions. */
    private TerrainBlend blend(ChunkAccess chunk, WorldGenRegion region, ConfigPack pack, com.dfsek.terra.api.world.chunk.generation.ChunkGenerator delegate) {
        if (!pack.getContext().has(PackVersion.class) || !pack.getContext().get(PreLoadCompatibilityOptions.class).blendsOldChunks()) return null;
        var world = region.getMinecraftWorld().getWorld();
        int x = chunk.getPos().x(), z = chunk.getPos().z();
        String version = pack.getContext().get(PackVersion.class).id();
        OldTerrain.mark(chunk, version);
        try {
            Joins joins = joins(pack);
            return TerrainBlend.of(x, z, new OldTerrain(region, version, joins.biomes()), delegate, worldProperties(world), pack.getBiomeProvider(), joins.edges());
        } catch (RuntimeException e) { // a cut in the terrain is better than a missing chunk
            LOGGER.error("Could not join the chunk {}, {} to the ones around it", x, z, e);
            return null;
        }
    }
    
    /** The game chose the biomes before the terrain: the ones that stay from the old chunks go in now. */
    private void keepBiomes(ChunkAccess chunk, TerrainBlend blend, ConfigPack pack) {
        var registry = RegistryFetcher.biomeRegistry();
        BiomeProvider biomes = blend.biomes(pack.getBiomeProvider());
        int startX = chunk.getPos().getMinBlockX(), startZ = chunk.getPos().getMinBlockZ();
        for (int x = 0; x < 16; x += 4) {
            for (int z = 0; z < 16; z += 4) {
                var kept = blend.biome(startX + x + 2, startZ + z + 2);
                if (kept == null) continue;
                Holder<Biome> holder = NMSBiomeProvider.holder(registry, kept);
                for (int y = chunk.getMinY(); y <= chunk.getMaxY(); y += 4) {
                    if (biomes.getBiome(startX + x + 2, y, startZ + z + 2, seed) == kept) {
                        chunk.getSection(chunk.getSectionIndex(y)).setNoiseBiome(x >> 2, (y >> 2) & 3, z >> 2, holder);
                    }
                }
            }
        }
    }
    
    /** Reused across chunks: it only wraps the world, so one instance per world is enough. */
    private volatile BukkitWorldProperties worldProperties = null;
    
    private BukkitWorldProperties worldProperties(org.bukkit.World world) {
        BukkitWorldProperties cached = this.worldProperties;
        if (cached == null || cached.getHandle() != world) {
            cached = new BukkitWorldProperties(world);
            this.worldProperties = cached;
        }
        return cached;
    }
    
    @Override
    public int getSeaLevel() {
        Integer seaLevel = dimension != null ? pack.getContext().get(DimensionOptions.class).seaLevel() : null;
        return seaLevel != null ? seaLevel : vanilla.getSeaLevel();
    }
    
    @Override
    public int getMinY() {
        return dimension != null ? dimension.getMinY() : vanilla.getMinY();
    }
    
    @Override
    public int getBaseHeight(int x, int z, @NotNull Types heightmap, @NotNull LevelHeightAccessor world, @NotNull RandomState noiseConfig) {
        WorldProperties properties = new NMSWorldProperties(seed, world);
        int y = properties.getMaxHeight();
        int minY = getMinY();
        BiomeProvider biomeProvider = pack.getBiomeProvider();
        var opaque = heightmap.isOpaque();
        while (y >= minY && !opaque.test(((CraftBlockData) delegate.getBlock(properties, x, y - 1, z, biomeProvider).getHandle()).getState())) {
            y--;
        }
        return y;
    }
    
    @Override
    public @NotNull NoiseColumn getBaseColumn(int x, int z, @NotNull LevelHeightAccessor world, @NotNull RandomState noiseConfig) {
        BlockState[] array = new BlockState[world.getHeight()];
        WorldProperties properties = new NMSWorldProperties(seed, world);
        BiomeProvider biomeProvider = pack.getBiomeProvider();
        for (int y = properties.getMaxHeight(); y >= properties.getMinHeight(); y--) {
            array[y - properties.getMinHeight()] = ((CraftBlockData) delegate.getBlock(properties, x, y, z, biomeProvider).getHandle()).getState();
        }
        return new NoiseColumn(getMinY(), array);
    }
    
    @Override
    public void addDebugScreenInfo(@NotNull List<String> text, @NotNull RandomState noiseConfig, @NotNull BlockPos pos, @NotNull SamplerContext samplerContext) {
    
    }
    
    /**
     * Structures of the last chunk queried by {@link #getMobsAt}: spawning asks many times in a row for the same chunk.
     * One immutable holder (instead of two fields) so a reader never pairs one chunk's key with another chunk's map.
     */
    private record StructureCache(long chunkPos, Map<Structure, LongSet> structures) {}
    
    private volatile StructureCache structureCache = null;
    
    public @NonNull WeightedList<MobSpawnSettings.SpawnerData> getMobsAt(@NonNull Level world, @NonNull StructureManager structureManager, @NonNull MobCategory category, @NonNull BlockPos pos) {
        if (!pack.vanillaRandomSpawn()) {
            return MobSpawnSettings.EMPTY_MOB_LIST;
        }
        
        if (pack.vanillaStructureMobSpawn()) {
            int blockX = pos.getX();
            int blockY = pos.getY();
            int blockZ = pos.getZ();
            long chunkPosKey = ChunkPos.pack(blockX >> 4, blockZ >> 4);
            StructureCache cache = this.structureCache;
            Map<Structure, LongSet> structures;
            
            if (cache != null && cache.chunkPos() == chunkPosKey) {
                structures = cache.structures();
            } else {
                structures = structureManager.getAllStructuresAt(pos);
                this.structureCache = new StructureCache(chunkPosKey, structures);
            }
            
            if (!structures.isEmpty()) {
                var level = (ServerLevel) structureManager.level;
                int minSectionY = level.getMinSectionY();
                
                for (Map.Entry<Structure, LongSet> entry : structures.entrySet()) {
                    Structure structure = entry.getKey();
                    
                    StructureSpawnOverride override = structure.spawnOverrides().get(category);
                    if (override == null) {
                        continue;
                    }
                    
                    final boolean pieceCheck = override.boundingBox() == StructureSpawnOverride.BoundingBoxType.PIECE;
                    LongSet structureRefs = entry.getValue();
                    boolean found = false;
                    
                    LongIterator iterator = structureRefs.longIterator();
                    while (iterator.hasNext()) {
                        long chunkLong = iterator.nextLong();
                        var chunk = level.getChunkSource().fullChunks.get(chunkLong);
                        if (chunk == null) {
                            continue;
                        }
                        
                        var startForStructure = structureManager.getStartForStructure(structure, chunk);
                        
                        if (startForStructure != null && startForStructure.isValid()) {
                            if (pieceCheck) {
                                if (structureManager.structureHasPieceAt(pos, startForStructure)) {
                                    found = true;
                                    break;
                                }
                            } else if (startForStructure.getBoundingBox().isInside(blockX, blockY, blockZ)) {
                                found = true;
                                break;
                            }
                        }
                    }
                    
                    if (found) {
                        return override.spawns();
                    }
                }
            }
        }
        
        // The attribute system, not the biome: it also applies what changes the spawns by time of day.
        return world.environmentAttributes().getValue(EnvironmentAttributes.NATURAL_MOB_SPAWNS, pos).getMobsToSpawn(category);
    }
}
