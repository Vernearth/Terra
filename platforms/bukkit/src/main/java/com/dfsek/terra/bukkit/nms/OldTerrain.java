package com.dfsek.terra.bukkit.nms;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.chunk.generation.util.TerrainBlend;
import com.dfsek.terra.bukkit.world.BukkitPlatformBiome;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.Map;


/**
 * The chunks around a new one, and which of them are from before the pack changed. Every chunk is saved with the version of
 * the pack that made it. A chunk without one is from before this existed, and counts as old.
 */
final class OldTerrain implements TerrainBlend.Old {
    private static final NamespacedKey VERSION = new NamespacedKey("terra", "pack_version");

    private final WorldGenRegion region;
    private final String version;
    private final Map<Identifier, Biome> biomes;
    private final Long2ObjectOpenHashMap<ChunkAccess> old = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<Boolean> known = new Long2ObjectOpenHashMap<>();

    /** @param biomes the ones of the pack, by the id they have in the game ({@link #biomes}) */
    OldTerrain(WorldGenRegion region, String version, Map<Identifier, Biome> biomes) {
        this.region = region;
        this.version = version;
        this.biomes = biomes;
    }

    static Map<Identifier, Biome> biomes(ConfigPack pack) {
        Map<Identifier, Biome> biomes = new Object2ObjectOpenHashMap<>();
        for (Biome biome : pack.getBiomeProvider().getBiomes()) {
            var context = ((BukkitPlatformBiome) biome.getPlatformBiome()).getContext();
            if (context.has(NMSBiomeInfo.class)) biomes.put(context.get(NMSBiomeInfo.class).biomeKey().identifier(), biome);
        }
        // Chunks from before the restart can have the reserved place of a biome instead of its name.
        ReservedBiomes reserved = ReservedBiomes.get();
        for (String id : reserved.ids()) {
            String taken = reserved.biomeOf(id);
            Biome biome = taken == null ? null : biomes.get(Identifier.parse(taken));
            if (biome != null) biomes.putIfAbsent(Identifier.parse(id), biome);
        }
        return biomes;
    }

    /** The version of the pack that made the terrain of a chunk, or null. */
    static String version(ChunkAccess chunk) {
        return chunk.persistentDataContainer.get(VERSION, PersistentDataType.STRING);
    }

    static void mark(ChunkAccess chunk, String version) {
        chunk.persistentDataContainer.set(VERSION, PersistentDataType.STRING, version);
    }

    @Override
    public boolean isOld(int chunkX, int chunkZ) {
        long key = ChunkPos.pack(chunkX, chunkZ);
        Boolean answer = known.get(key);
        if (answer == null) {
            ChunkAccess chunk = region.getChunk(chunkX, chunkZ);
            if (chunk instanceof ImposterProtoChunk full) chunk = full.getWrapped();
            answer = chunk.getPersistedStatus().isOrAfter(ChunkStatus.TERRAIN)
                     && !version.equals(chunk.persistentDataContainer.get(VERSION, PersistentDataType.STRING));
            known.put(key, answer);
            if (answer) old.put(key, chunk);
        }
        return answer;
    }

    private ChunkAccess chunk(int x, int z) {
        return old.get(ChunkPos.pack(x >> 4, z >> 4));
    }

    @Override
    public int ground(int x, int z) {
        ChunkAccess chunk = chunk(x, z);
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        return TerrainBlend.ground(y -> isGround(chunk.getBlockState(pos.set(x, y, z))), chunk.getMinY(), chunk.getMaxY() + 1);
    }

    /** Not what grows on it, nor what people usually build with. */
    private static boolean isGround(BlockState state) {
        return state.canOcclude() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.PLANKS) && !state.is(BlockTags.WOOL);
    }

    @Override
    public Biome biome(int x, int z) {
        ChunkAccess chunk = chunk(x, z);
        return chunk.getNoiseBiome(x >> 2, chunk.getMaxY() >> 2, z >> 2).unwrapKey().map(key -> biomes.get(key.identifier())).orElse(null);
    }
}
