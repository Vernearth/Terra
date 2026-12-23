package com.dfsek.terra.bukkit.generator;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.bukkit.world.BukkitProtoWorld;
import org.bukkit.generator.*;
import org.jetbrains.annotations.NotNull;

import java.util.Random;


public class BukkitBlockPopulator extends BlockPopulator {
    private final BlockState air;
    private ConfigPack pack;
    
    public BukkitBlockPopulator(ConfigPack pack, BlockState air) {
        this.pack = pack;
        this.air = air;
    }
    
    public void setPack(ConfigPack pack) {
        this.pack = pack;
    }
    
    @Override
    public void populate(@NotNull WorldInfo worldInfo, @NotNull Random random, int chunkX, int chunkZ, @NotNull LimitedRegion limitedRegion) {
        var profiler = org.bukkit.plugin.java.JavaPlugin.getPlugin(com.dfsek.terra.bukkit.TerraBukkitPlugin.class).getPlatform().getProfiler();
        long start = profiler.chunkStart();
        var biomes = pack.getBiomeProvider();
        if (((org.bukkit.craftbukkit.generator.CraftLimitedRegion) limitedRegion).getHandle() instanceof net.minecraft.server.level.WorldGenRegion region
            && region.getMinecraftWorld().getChunkSource().getGenerator() instanceof com.dfsek.terra.bukkit.nms.NMSChunkGeneratorDelegate generator) {
            biomes = generator.featureBiomes(region, chunkX, chunkZ, pack);
        }
        var protoWorld = new BukkitProtoWorld(limitedRegion, air, biomes);
        for (var stage : pack.getStages()) {
            stage.populate(protoWorld);
        }
        profiler.chunkEnd(start, false, pack, chunkX, chunkZ, worldInfo.getSeed());
    }
}
