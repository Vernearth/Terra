package com.dfsek.terra.bukkit.locate;

import com.dfsek.terra.bukkit.generator.BukkitChunkGeneratorWrapper;
import org.bukkit.World;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;


/** The locator of each world. A reload of the pack starts a new one, as the biomes can be in other places. */
public final class Locators {
    private static final Map<UUID, BiomeLocator> BY_WORLD = new ConcurrentHashMap<>();

    private Locators() {
    }

    /** Null when Terra does not make the world. */
    public static @Nullable BiomeLocator of(World world) {
        if(!(world.getGenerator() instanceof BukkitChunkGeneratorWrapper generator)) return null;
        var provider = generator.getPack().getBiomeProvider();
        return BY_WORLD.compute(world.getUID(), (id, before) -> before != null && before.provider() == provider ? before
            : new BiomeLocator(provider, world.getSeed(), world.getMinHeight(), world.getMaxHeight()));
    }
}
