package com.dfsek.terra.bukkit.nms;

import com.dfsek.terra.bukkit.nms.config.BiomeAttributes;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.registry.key.RegistryKey;
import com.dfsek.terra.bukkit.nms.config.VanillaBiomeProperties;
import com.dfsek.terra.bukkit.world.BukkitPlatformBiome;
import com.dfsek.terra.registry.master.ConfigRegistry;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.*;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.HolderSet.Named;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.level.biome.Biome;
import org.slf4j.*;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.*;
import java.util.stream.Collectors;


public class AwfulBukkitHacks {
    private static final Logger LOGGER = LoggerFactory.getLogger(AwfulBukkitHacks.class);
    
    private static final Map<Identifier, List<Identifier>> terraBiomeMap = new Object2ObjectOpenHashMap<>();
    
    public static Identifier getLocation(ConfigPack pack, RegistryKey key) {
        var namespace = pack.isNamesMinimized() ? pack.getID().toLowerCase() : "terra";
        return Identifier.fromNamespaceAndPath(namespace, NMSBiomeInjector.createBiomeID(pack, key));
    }
    
    /** A biome that is no longer in the packs: plains, with the number and the name it had. */
    private static void registerGone(MappedRegistry<Biome> registry, Identifier id) {
        Biome plains = registry.get(net.minecraft.world.level.biome.Biomes.PLAINS).orElseThrow().value();
        Biome biome = new Biome.BiomeBuilder()
            .hasPrecipitation(plains.hasPrecipitation())
            .temperature(plains.getBaseTemperature())
            .downfall(plains.climateSettings.downfall())
            .putAttributes(plains.getAttributes())
            .specialEffects(plains.getSpecialEffects())
            .generationSettings(plains.getGenerationSettings())
            .build();
        var holder = registry.register(ResourceKey.create(Registries.BIOME, id), biome, RegistrationInfo.BUILT_IN);
        Reflection.REFERENCE.invokeBindValue(holder, biome);
        Reflection.VILLAGER_TYPE.getByBiome().put(holder.key(), VillagerType.PLAINS);
    }
    
    public static void registerBiomes(ConfigRegistry configRegistry, java.nio.file.Path layouts) {
        LOGGER.info("Hacking biome registry...");
        var biomeRegistry = (MappedRegistry<Biome>) RegistryFetcher.biomeRegistry();
        
        try {
            
            
            // Unfreeze the biome registry to allow modification
            Reflection.MAPPED_REGISTRY.setFrozen(biomeRegistry, false);
            
            // Register the terra biomes to the registry
            ReservedBiomes reserved = ReservedBiomes.start(layouts.resolve("biome-reserved.txt"));
            Map<String, java.util.function.Consumer<Identifier>> biomes = new Object2ObjectOpenHashMap<>();
            configRegistry.forEach(pack -> pack.getRegistry(com.dfsek.terra.api.world.biome.Biome.class).forEach((key, biome) -> biomes.put(getLocation(pack, key).toString(), location -> {
                try {
                    var platformBiome = (BukkitPlatformBiome) biome.getPlatformBiome();
                    var vanillaBukkitKey = platformBiome.getHandle().getKey();
                    var vanillaMinecraftKey = Identifier.fromNamespaceAndPath(vanillaBukkitKey.getNamespace(), vanillaBukkitKey.getKey());
                    
                    var vanillaBiomeProperties = biome.getContext().get(VanillaBiomeProperties.class);
                    
                    var platform = NMSBiomeInjector.createBiome(biomeRegistry.get(vanillaMinecraftKey).orElseThrow().value(), vanillaBiomeProperties,
                        biome.getContext().get(BiomeAttributes.class), pack.getID(), biome.getID());
                    
                    var delegateKey = ResourceKey.create(Registries.BIOME, location);
                    
                    var holder = biomeRegistry.register(delegateKey, platform, RegistrationInfo.BUILT_IN);
                    Reflection.REFERENCE.invokeBindValue(holder, platform); // IMPORTANT: bind holder.
                    
                    if (location.equals(getLocation(pack, key))) platformBiome.getContext().put(new NMSBiomeInfo(delegateKey));
                    
                    var villagerMap = Reflection.VILLAGER_TYPE.getByBiome();
                    
                    //if (vanillaBiomeProperties.getVillagerType() != null) {
                    //villagerMap.put(delegateKey, vanillaBiomeProperties.getVillagerType());
                    //} else {
                    villagerMap.put(delegateKey, VillagerType.PLAINS);
                    //}
                    
                    terraBiomeMap.computeIfAbsent(vanillaMinecraftKey, i -> new ObjectArrayList<>()).add(delegateKey.identifier());
                    
                    LOGGER.debug("Registered biome: " + delegateKey);
                } catch (NoSuchFieldException | SecurityException | IllegalArgumentException | IllegalAccessException e) {
                    throw new RuntimeException(e);
                }
            })));
            List<String> present = new ObjectArrayList<>(biomes.keySet());
            present.addAll(reserved.ids());
            for (String id : BiomeOrder.of(layouts.resolve("biome-order.txt"), present)) {
                String taken = reserved.biomeOf(id);
                var register = biomes.get(taken != null ? taken : id);
                if (register != null) register.accept(Identifier.parse(id));
                else registerGone(biomeRegistry, Identifier.parse(id));
            }
            
            Reflection.MAPPED_REGISTRY.setFrozen(biomeRegistry, true); // freeze registry again :)
            
            LOGGER.info("Doing tag garbage....");
            Map<TagKey<Biome>, List<Holder<Biome>>> collect = biomeRegistry.getTags() // streamKeysAndEntries
                .<Map<TagKey<Biome>, List<Holder<Biome>>>>collect(() -> new Object2ObjectOpenHashMap<>(), (map, pair) -> map.put(pair.key(), new ObjectArrayList<>(Reflection.HOLDER_SET.invokeContents(pair).stream().toList())), Map::putAll);
            
            terraBiomeMap.forEach((vb, terraBiomes) ->
                NMSBiomeInjector.getEntry(biomeRegistry, vb)
                    .ifPresentOrElse(vanilla -> terraBiomes.forEach(tb ->
                        NMSBiomeInjector.getEntry(biomeRegistry, tb)
                            .ifPresentOrElse(terra -> {
                LOGGER.debug("{} (vanilla for {}): {}", vanilla.unwrapKey().orElseThrow().identifier(), terra.unwrapKey().orElseThrow().identifier(), vanilla.tags().toList());
                vanilla.tags().forEach(tag -> collect.computeIfAbsent(tag, t -> new ObjectArrayList<>()).add(terra));
            }, () -> LOGGER.error("No such biome: {}", tb))), () -> LOGGER.error("No vanilla biome: {}", vb)));
            
            resetTags(biomeRegistry);
            bindTags(biomeRegistry, collect);
            
        } catch (SecurityException | IllegalArgumentException exception) {
            throw new RuntimeException(exception);
        }
    }
    
    private static <T> void bindTags(MappedRegistry<T> registry, Map<TagKey<T>, List<Holder<T>>> tagEntries) {
        Map<Reference<T>, List<TagKey<T>>> map = new Reference2ObjectOpenHashMap<>();
        Reflection.MAPPED_REGISTRY.getByKey(registry).values().forEach(entry -> map.put(entry, new ObjectArrayList<>()));
        tagEntries.forEach((tag, entries) -> {
            for (Holder<T> holder : entries) {
                
                if (!(holder instanceof Holder.Reference<T> reference)) {
                    throw new IllegalStateException("Found direct holder " + holder + " value in tag " + tag);
                }
                
                map.get(reference).add(tag);
            }
        });
        
        Map<TagKey<T>, Named<T>> map2 = new Reference2ObjectOpenHashMap<>(registry.getTags().collect(Collectors.toMap(Named::key, (named) -> named)));
        tagEntries.forEach((tag, entries) -> Reflection.HOLDER_SET.invokeBind(map2.computeIfAbsent(tag, key -> Reflection.MAPPED_REGISTRY.invokeCreateTag(registry, key)), entries));
        map.forEach(Reflection.HOLDER_REFERENCE::invokeBindTags);
        Reflection.MAPPED_REGISTRY.setAllTags(registry, Reflection.MAPPED_REGISTRY_TAG_SET.invokeFromMap(map2));
    }
    
    private static void resetTags(MappedRegistry<?> registry) {
        registry.getTags().forEach(entryList -> Reflection.HOLDER_SET.invokeBind(entryList, List.of()));
        Reflection.MAPPED_REGISTRY.getByKey(registry).values().forEach(entry -> Reflection.HOLDER_REFERENCE.invokeBindTags(entry, Set.of()));
    }
}

