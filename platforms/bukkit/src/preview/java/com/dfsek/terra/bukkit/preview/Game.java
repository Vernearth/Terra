package com.dfsek.terra.bukkit.preview;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.level.validation.DirectoryValidator;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.block.data.CraftBlockData;
import org.bukkit.craftbukkit.tag.CraftBlockTag;
import org.bukkit.craftbukkit.util.CraftMagicNumbers;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ForkJoinPool;
import java.util.logging.Logger;
import java.util.stream.Stream;


/** The registries of the game, blocks and biomes included, and a Bukkit that knows only them. No world, no network. */
final class Game {
    static RegistryAccess.Frozen access;
    
    private Game() {
    }
    
    static void start(Path work) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var cause = io.papermc.paper.plugin.lifecycle.event.registrar.ReloadableRegistrarEvent.Cause.INITIAL;
        var packs = ServerPacksSource.createPackRepository(Files.createDirectories(work.resolve("datapacks")), new DirectoryValidator(path -> true));
        packs.reload();
        packs.setSelected(List.of("vanilla"), false);
        var resources = new MultiPackResourceManager(PackType.SERVER_DATA, packs.openAllSelected());
        var layers = RegistryLayer.createRegistryAccess();
        var tags = TagLoader.loadTagsForExistingRegistries(resources, layers.getLayer(RegistryLayer.STATIC), cause);
        var lookups = TagLoader.buildUpdatedLookups(layers.getAccessForLoading(RegistryLayer.WORLD), tags);
        var world = RegistryDataLoader.load(resources, lookups, RegistryDataLoader.WORLD_REGISTRIES, ForkJoinPool.commonPool(), cause).join();
        tags.forEach(Registry.PendingTags::apply);
        var all = layers.replaceFrom(RegistryLayer.WORLD, world);
        access = all.compositeAccess();
        
        // Some code asks the server for its registries: one that knows nothing else is enough.
        Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Object server = ((sun.misc.Unsafe) field.get(null)).allocateInstance(net.minecraft.server.dedicated.DedicatedServer.class);
        for(Field f : MinecraftServer.class.getDeclaredFields()) {
            f.setAccessible(true);
            if(f.getType() == LayeredRegistryAccess.class) f.set(server, all);
            if(f.getType() == MinecraftServer.class && Modifier.isStatic(f.getModifiers())) f.set(null, server);
        }
        CraftRegistry.setMinecraftRegistry(access);
        Bukkit.setServer(bukkit());
    }
    
    static HolderLookup.Provider lookup() {
        return access;
    }
    
    private static Server bukkit() {
        Logger logger = Logger.getLogger("preview");
        return (Server) Proxy.newProxyInstance(Game.class.getClassLoader(), new Class[]{ Server.class }, (proxy, method, args) -> switch(method.getName()) {
            case "getLogger" -> logger;
            case "getName" -> "Preview";
            case "getVersion", "getBukkitVersion", "getMinecraftVersion" -> SharedConstants.getCurrentVersion().name();
            case "getUnsafe" -> CraftMagicNumbers.INSTANCE;
            case "isPrimaryThread" -> true;
            case "createBlockData" -> block(args);
            case "getTag" -> {
                var key = (NamespacedKey) args[1];
                yield new CraftBlockTag(net.minecraft.core.registries.BuiltInRegistries.BLOCK,
                    TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(key.getNamespace(), key.getKey())));
            }
            case "hashCode" -> 1;
            case "equals" -> proxy == args[0];
            case "toString" -> "Preview";
            default -> {
                Class<?> type = method.getReturnType();
                yield type == boolean.class ? (Object) false : type == int.class ? (Object) 0 : type == long.class ? (Object) 0L : null;
            }
        });
    }
    
    private static Object block(Object[] args) {
        if(args[0] instanceof String text) return CraftBlockData.fromString(null, text);
        Material material = (Material) args[0];
        return CraftBlockData.fromString(material.asBlockType(), args.length > 1 && args[1] instanceof String text ? text : null);
    }
}
