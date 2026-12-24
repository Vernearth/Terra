package com.dfsek.terra.bukkit.nms.dimension;

import com.dfsek.terra.api.config.ConfigPack;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;


/**
 * Gives the {@code dimension} of a pack (height, light, attributes) to the worlds that other plugins create with it, such as
 * the ones of Multiverse. Those are always made as one of the three vanilla dimensions, but each world saves the type it
 * has, and the server reads it from there. Terra changes it there, right before the world loads.
 */
public final class WorldDimension {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorldDimension.class);
    
    private WorldDimension() {
    }
    
    /** Before a world loads, when its plugin asks for the generator. Does nothing for a world that is loaded or new. */
    public static void apply(String worldName, ConfigPack pack) {
        MinecraftServer server = MinecraftServer.getServer();
        Identifier id = Identifier.tryParse(worldName.toLowerCase(Locale.ENGLISH).replace(" ", "_"));
        if (id == null) return;
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, id);
        if (server.getLevel(key) != null || isServerDimension(server, key)) return;
        
        Path data = server.storageSource.getDimensionPath(key).resolve(LevelResource.DATA.id());
        Path file = WorldGenSettings.TYPE.id().withSuffix(".dat").resolveAgainst(data);
        if (!Files.isRegularFile(file)) return;
        try {
            WorldGenSettings settings = LevelStorageSource.readExistingSavedData(server.storageSource, key, server.registryAccess(), WorldGenSettings.TYPE)
                .result().orElse(null);
            WorldGenSettings changed = settings == null ? null : change(server, settings, pack, worldName);
            if (changed == null) return;
            Files.copy(file, file.resolveSibling(file.getFileName() + ".before-terra"), StandardCopyOption.REPLACE_EXISTING);
            try (SavedDataStorage storage = new SavedDataStorage(data, server.getFixerUpper(), server.registryAccess())) {
                storage.set(WorldGenSettings.TYPE, changed);
                storage.saveAndJoin();
            }
            LOGGER.info("World {} now has the dimension of {}.", worldName, name(changed));
        } catch (Exception e) {
            LOGGER.error("Could not give the dimension of the pack {} to the world {}. It loads with the one it had.", pack.getID(), worldName, e);
        }
    }
    
    /** For a world that was just created: the type can't change while it is loaded, so it is the one of the next start. */
    public static void applyOnRestart(ServerLevel level, ConfigPack pack) {
        MinecraftServer server = level.getServer();
        if (isServerDimension(server, level.dimension())) return;
        WorldGenSettings settings = level.getDataStorage().get(WorldGenSettings.TYPE);
        WorldGenSettings changed = settings == null ? null : change(server, settings, pack, level.dimension().identifier().toString());
        if (changed == null) return;
        level.getDataStorage().set(WorldGenSettings.TYPE, changed);
        LOGGER.warn("World {} gets the dimension of {} on the next start. Restart the server to apply it.", level.dimension().identifier(), name(changed));
    }
    
    /** Vanilla and data pack dimensions: the server makes them from its own list, not from what the world saved. */
    private static boolean isServerDimension(MinecraftServer server, ResourceKey<Level> key) {
        return server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).containsKey(key.identifier());
    }
    
    /** @return null when the world already is as it should */
    private static @Nullable WorldGenSettings change(MinecraftServer server, WorldGenSettings settings, ConfigPack pack, String world) {
        var types = server.registryAccess().lookupOrThrow(Registries.DIMENSION_TYPE);
        Holder<DimensionType> wanted = null;
        if (pack.getContext().has(DimensionOptions.class) && pack.getContext().get(DimensionOptions.class).section() != null) {
            wanted = types.get(TerraDimensions.type(pack)).orElse(null);
            if (wanted == null) return null; // written to the data pack just now: it exists from the next start on
        }
        Map<ResourceKey<LevelStem>, LevelStem> stems = new Object2ObjectOpenHashMap<>(settings.dimensions().dimensions());
        boolean changed = false;
        for (ResourceKey<LevelStem> key : java.util.List.of(LevelStem.OVERWORLD, LevelStem.NETHER, LevelStem.END)) {
            LevelStem stem = stems.get(key);
            if (stem == null) continue;
            boolean ours = stem.type().unwrapKey().filter(type -> type.identifier().getNamespace().equals(TerraDimensions.NAMESPACE)).isPresent();
            Holder<DimensionType> type = wanted;
            if (type == null) {
                if (!ours) continue;
                type = types.getOrThrow(key == LevelStem.OVERWORLD ? BuiltinDimensionTypes.OVERWORLD : key == LevelStem.NETHER ? BuiltinDimensionTypes.NETHER : BuiltinDimensionTypes.END);
            }
            if (stem.type().equals(type)) continue;
            if (!ours && cuts(stem.type().value(), type.value())) {
                // The nether and the end of a world that is neither are never used: only the one in use matters.
                if (key == LevelStem.OVERWORLD) {
                    LOGGER.warn("World {} keeps its dimension: the one of the pack {} goes from {} to {}, and would cut what is already built outside of it.",
                        world, pack.getID(), type.value().minY(), type.value().minY() + type.value().height() - 1);
                    return null;
                }
                continue;
            }
            stems.put(key, new LevelStem(type, stem.generator()));
            changed = true;
        }
        return changed ? new WorldGenSettings(settings.options(), new WorldDimensions(stems)) : null;
    }
    
    private static boolean cuts(DimensionType now, DimensionType next) {
        return next.minY() > now.minY() || next.minY() + next.height() < now.minY() + now.height();
    }
    
    private static String name(WorldGenSettings settings) {
        return settings.dimensions().get(LevelStem.OVERWORLD).flatMap(stem -> stem.type().unwrapKey()).map(key -> key.identifier().toString()).orElse("?");
    }
}
