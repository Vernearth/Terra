package com.dfsek.terra.bukkit.nms;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.bukkit.craftbukkit.CraftChunk;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.Map;


/** After the restart, gives the chunks that have a reserved biome the one that took its place. */
final class ReservedBiomeListener implements Listener {
    private final Map<Holder<Biome>, Holder<Biome>> own = new Object2ObjectOpenHashMap<>();
    
    ReservedBiomeListener() {
        var registry = RegistryFetcher.biomeRegistry();
        ReservedBiomes reserved = ReservedBiomes.get();
        for (String id : reserved.ids()) {
            String biome = reserved.biomeOf(id);
            if (biome == null) continue;
            var from = registry.get(key(id));
            var to = registry.get(key(biome));
            if (from.isPresent() && to.isPresent()) own.put(from.get(), to.get());
        }
    }
    
    private static ResourceKey<Biome> key(String id) {
        return ResourceKey.create(Registries.BIOME, Identifier.parse(id));
    }
    
    @EventHandler(priority = EventPriority.LOWEST)
    void onLoad(ChunkLoadEvent event) {
        if (own.isEmpty() || !(((CraftChunk) event.getChunk()).getHandle(ChunkStatus.FULL) instanceof LevelChunk chunk)) return;
        boolean changed = false;
        for (LevelChunkSection section : chunk.getSections()) {
            if (!section.getBiomes().maybeHas(own::containsKey)) continue;
            for (int i = 0; i < 64; i++) {
                int x = i & 3, y = i >> 2 & 3, z = i >> 4;
                Holder<Biome> biome = own.get(section.getNoiseBiome(x, y, z));
                if (biome == null) continue;
                section.setNoiseBiome(x, y, z, biome);
                changed = true;
            }
        }
        if (changed) chunk.markUnsaved();
    }
}
