package com.dfsek.terra.bukkit.nms;

import com.dfsek.terra.bukkit.events.*;
import com.dfsek.terra.bukkit.generator.BukkitChunkGeneratorWrapper;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.server.level.*;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.event.*;
import org.bukkit.event.world.WorldInitEvent;
import org.slf4j.*;

import java.util.*;
import java.util.concurrent.locks.ReentrantLock;


public class NMSInjectListener implements Listener {
    private static final Logger LOGGER = LoggerFactory.getLogger(NMSInjectListener.class);
    private static final Set<UUID> INJECTED = new ObjectOpenHashSet<>();
    private static final ReentrantLock INJECT_LOCK = new ReentrantLock();
    
    @EventHandler
    public void onWorldInit(WorldInitEvent event) {
        if (!INJECTED.contains(event.getWorld().getUID())) {
            try {
                inject(event.getWorld(), true, true);
            } catch (NoSuchFieldException e) {
                throw new RuntimeException(e);
            }
        }
    }
    
    /**
     * Injects Terra into a world.
     */
    public static void inject(World world, boolean lock, boolean addToInjecteds) throws NoSuchFieldException {
        if (world.getGenerator() instanceof BukkitChunkGeneratorWrapper bukkitChunkGeneratorWrapper) {
            if (lock) {
                INJECT_LOCK.lock();
            }
            
            if (addToInjecteds) {
                INJECTED.add(world.getUID());
            }
            
            LOGGER.info("Preparing to take over the world: {}", world.getName());
            var craftWorld = (CraftWorld) world;
            var serverWorld = craftWorld.getHandle();
            
            var pack = bukkitChunkGeneratorWrapper.getPack();
            com.dfsek.terra.bukkit.nms.dimension.WorldDimension.applyOnRestart(serverWorld, pack);
            ServerChunkCache source = serverWorld.getChunkSource();
            
            var vanilla = source.getGenerator();
            var provider = new NMSBiomeProvider(pack.getBiomeProvider(), craftWorld.getSeed());
            ChunkMap chunkMap = source.chunkMap;
            var worldGenContext = chunkMap.worldGenContext;
            
            var newContext = new WorldGenContext(
                worldGenContext.level(),
                new NMSChunkGeneratorDelegate(vanilla, pack, provider, serverWorld),
                worldGenContext.structureManager(),
                worldGenContext.lightEngine(),
                worldGenContext.mainThreadExecutor(),
                worldGenContext.unsavedListener()
            );
            
            var field = ChunkMap.class.getField("worldGenContext");
            field.setAccessible(true);
            try {
                field.set(chunkMap, newContext);
            } catch(IllegalAccessException e) {
                throw new IllegalStateException("Could not give the generator of Terra to " + world.getName(), e);
            }

//            Reflection.CHUNKMAP.setWorldGenContext(chunkMap, new WorldGenContext(
//                worldGenContext.level(),
//                new NMSChunkGeneratorDelegate(vanilla, pack, provider, serverWorld),
//                worldGenContext.structureManager(),
//                worldGenContext.lightEngine(),
//                worldGenContext.mainThreadExecutor(),
//                worldGenContext.unsavedListener()
//            ));
            
            if (BiomeEventRegistry.register(pack)) {
                BiomeEventScheduler.getAcceptedWorlds().add(world);
            }
            
            LOGGER.info("Successfully injected into world.");
            
            if (lock) {
                INJECT_LOCK.unlock();
            }
        }
    }
}
