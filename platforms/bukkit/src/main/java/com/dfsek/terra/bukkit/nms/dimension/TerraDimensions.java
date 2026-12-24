package com.dfsek.terra.bukkit.nms.dimension;

import com.dfsek.terra.config.diagnostic.PackReports;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.registry.Registry;
import com.dfsek.terra.bukkit.nms.Reflection;


/**
 * Worlds of their own for the packs with a {@code dimension} section.
 * <p>
 * The game reads dimensions once, before any plugin runs. So Terra writes them as a data pack in the main world, and they
 * exist from the next start on. The server then loads each one as {@code <main world>_terra_<pack>}, and
 * {@link #bindGenerators} gives it the pack as generator, as a line in bukkit.yml would.
 */
public final class TerraDimensions {
    public static final String NAMESPACE = "terra";
    
    private static final Logger LOGGER = LoggerFactory.getLogger(TerraDimensions.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String FOLDER = "terra-dimensions";
    
    private TerraDimensions() {
    }
    
    public static String id(ConfigPack pack) {
        return pack.getID().toLowerCase(Locale.ROOT);
    }
    
    /** Writes what changed. Files of packs that are gone or wrong stay, or their worlds would not load on the next start. */
    public static void export(Registry<ConfigPack> packs) {
        MinecraftServer server = MinecraftServer.getServer();
        export(packs, server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(FOLDER), server);
    }
    
    private static void export(Registry<ConfigPack> packs, Path folder, MinecraftServer server) {
        Set<String> changed = new ObjectOpenHashSet<>();
        packs.forEach(pack -> {
            String id = id(pack);
            DimensionOptions options = pack.getContext().get(DimensionOptions.class);
            try {
                if (options == null || options.section() == null) {
                    if (write(folder, id, java.util.Map.of())) changed.add(id);
                    return;
                }
                if (!Identifier.isValidPath(id)) throw new IllegalArgumentException("the pack id only accepts letters, numbers, _ and -");
                var result = DimensionBuilder.build(id, options.section(), server.registryAccess());
                result.warnings().forEach(warning -> tell(pack, warning.option(), warning.text(), "This part of the dimension is ignored"));
                if (write(folder, id, result.files())) changed.add(id);
            } catch (IOException | RuntimeException e) {
                tell(pack, "dimension", "The dimension was not written: " + e.getMessage(), "The last version that worked stays in use");
            }
        });
        if (!changed.isEmpty()) LOGGER.warn("Dimensions changed: {}. Restart the server to apply them.", changed);
    }
    
    private static void tell(ConfigPack pack, String option, String title, String reason) {
        if (!PackReports.warn(pack.getID(), report -> report.refused(null, "pack.yml", option, title, reason, java.util.List.of()))) {
            LOGGER.warn("Pack {}: {}. {}.", pack.getID(), title, reason);
        }
    }
    
    /** Makes the files of one dimension exactly {@code files}. Returns whether anything changed. */
    static boolean write(Path folder, String id, java.util.Map<String, JsonObject> files) throws IOException {
        Path data = folder.resolve("data").resolve(NAMESPACE);
        boolean changed = false;
        
        Set<Path> wanted = new ObjectOpenHashSet<>();
        for (String path : files.keySet()) wanted.add(data.resolve(path));
        Set<Path> present = new ObjectOpenHashSet<>(Set.of(data.resolve("dimension/" + id + ".json"), data.resolve("dimension_type/" + id + ".json")));
        Path timelines = data.resolve("timeline").resolve(id);
        if (Files.isDirectory(timelines)) try (Stream<Path> stream = Files.list(timelines)) {
            stream.forEach(present::add);
        }
        // The type and timelines go in before the dimension that needs them, and come out after it.
        for (var file : files.entrySet()) changed |= writeFile(data.resolve(file.getKey()), file.getValue());
        if (!files.isEmpty()) changed |= writeFile(folder.resolve("pack.mcmeta"), mcmeta());
        for (Path path : present.stream().filter(path -> !wanted.contains(path)).sorted().toList()) changed |= Files.deleteIfExists(path);
        return changed;
    }
    
    private static boolean writeFile(Path path, JsonObject json) throws IOException {
        String text = GSON.toJson(json) + "\n";
        if (Files.isRegularFile(path) && Files.readString(path).equals(text)) return false;
        Files.createDirectories(path.getParent());
        // Through a temporary file: half a file would keep the server from starting.
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temporary, text);
        Files.move(temporary, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return true;
    }
    
    private static JsonObject mcmeta() {
        int format = net.minecraft.SharedConstants.getCurrentVersion().packVersion(net.minecraft.server.packs.PackType.SERVER_DATA).major();
        JsonObject pack = new JsonObject();
        pack.addProperty("description", "Dimensions of the Terra packs. Written by Terra: edit the pack.yml instead.");
        pack.addProperty("min_format", format);
        pack.addProperty("max_format", format);
        JsonObject json = new JsonObject();
        json.add("pack", pack);
        return json;
    }
    
    /** Before the worlds load. A generator set in bukkit.yml for the same world wins. */
    public static void bindGenerators(Registry<ConfigPack> packs, String plugin) {
        MinecraftServer server = MinecraftServer.getServer();
        var dimensions = server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM);
        var config = Reflection.CRAFT_SERVER.getConfiguration((CraftServer) Bukkit.getServer());
        Set<String> bound = new ObjectOpenHashSet<>();
        packs.forEach(pack -> {
            String id = id(pack);
            if (!Identifier.isValidPath(id) || !dimensions.containsKey(Identifier.fromNamespaceAndPath(NAMESPACE, id))) return;
            bound.add(id);
            String path = "worlds." + server.storageSource.getLevelId() + "_" + NAMESPACE + "_" + id + ".generator";
            if (!config.isSet(path)) config.set(path, plugin + ":" + pack.getID());
        });
        dimensions.keySet().stream().filter(key -> key.getNamespace().equals(NAMESPACE) && !bound.contains(key.getPath())).forEach(key ->
            LOGGER.error("The dimension {} has no pack: its new chunks will be vanilla. Fix the pack, or delete the dimension from the data pack {}.", key, FOLDER));
    }
    
    /** The dimension type written for {@code pack}. */
    static ResourceKey<DimensionType> type(ConfigPack pack) {
        return ResourceKey.create(Registries.DIMENSION_TYPE, Identifier.fromNamespaceAndPath(NAMESPACE, id(pack)));
    }
    
    /** Whether {@code level} has the dimension written for {@code pack}: the world of the pack, or another one that uses it. */
    public static boolean isDimensionOf(Level level, ConfigPack pack) {
        return Identifier.isValidPath(id(pack)) && level.dimensionTypeRegistration().is(type(pack));
    }
}
