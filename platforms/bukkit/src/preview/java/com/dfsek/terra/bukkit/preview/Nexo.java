package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.handle.WorldHandle;
import org.yaml.snakeyaml.Yaml;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;


/** The custom blocks of the Nexo configs: which block each one is in the game, and its texture. */
final class Nexo {
    private final Map<String, String> byId = new HashMap<>();       // glow_grass -> nexo:note:1006
    private final Map<String, String> textures = new HashMap<>();   // nexo:note:1006 -> blocks/glow_grass_block
    private final Map<String, Path> files = new HashMap<>();        // blocks/glow_grass_block -> file
    private final Map<net.minecraft.world.level.block.state.BlockState, String> used = new ConcurrentHashMap<>();
    final Set<String> unknown = new TreeSet<>();
    
    Nexo(Path folder) {
        if(folder == null || !Files.isDirectory(folder.resolve("items"))) return;
        try(var walk = Files.walk(folder.resolve("items"))) {
            for(Path file : walk.filter(path -> path.toString().endsWith(".yml")).toList()) read(file);
        } catch(Exception e) {
            System.err.println("Nexo configs: " + e);
        }
        try(var walk = Files.walk(folder.resolve("pack"))) {
            walk.filter(path -> path.toString().endsWith(".png")).forEach(path -> {
                String name = path.toString().replace('\\', '/');
                int at = name.indexOf("/textures/");
                if(at >= 0) files.putIfAbsent(name.substring(at + 10, name.length() - 4), path);
            });
        } catch(Exception e) {
            System.err.println("Nexo textures: " + e);
        }
    }
    
    @SuppressWarnings("unchecked")
    private void read(Path file) {
        Object root;
        try(Reader reader = Files.newBufferedReader(file)) {
            root = new Yaml().load(reader);
        } catch(Exception e) {
            return; // one file that Nexo itself would refuse
        }
        if(!(root instanceof Map<?, ?> items)) return;
        for(var item : items.entrySet()) {
            if(!(item.getValue() instanceof Map<?, ?> config) || !(config.get("Mechanics") instanceof Map<?, ?> mechanics)) continue;
            String type = null;
            Object variation = null;
            if(mechanics.get("custom_block") instanceof Map<?, ?> block) {
                variation = block.get("custom_variation");
                type = switch(String.valueOf(block.get("type")).toUpperCase(java.util.Locale.ROOT)) {
                    case "NOTEBLOCK" -> "note";
                    case "STRINGBLOCK" -> "string";
                    case "CHORUSBLOCK" -> "chorus";
                    default -> null;
                };
            }
            if(type == null || variation == null) continue;
            String name = "nexo:" + type + ":" + variation;
            byId.put(String.valueOf(item.getKey()), name);
            if(config.get("Pack") instanceof Map<?, ?> pack) {
                Object texture = pack.get("texture");
                if(texture == null) texture = pack.get("textures");
                if(texture instanceof List<?> list && !list.isEmpty()) texture = list.getFirst();
                if(texture instanceof Map<?, ?> map && !map.isEmpty()) texture = map.values().iterator().next();
                if(texture == null) texture = pack.get("model");
                if(texture != null) textures.put(name, String.valueOf(texture).replaceAll("^.*:", "").replaceAll("\\.png$", ""));
            }
        }
    }
    
    /** Structures have the block of the game that Nexo uses, without its id: every one that is known is told apart. */
    void know(WorldHandle handle) {
        for(String name : new java.util.TreeSet<>(textures.keySet())) {
            try {
                handle.createBlockState(name);
            } catch(RuntimeException e) {
                // a variation that does not exist in this version
            }
        }
    }
    
    BlockState block(String id, WorldHandle handle) {
        String name = byId.get(id);
        if(name == null) {
            unknown.add(id);
            name = "nexo:note:1";
        }
        return handle.createBlockState(name);
    }
    
    void use(BlockState state, String name) {
        used.put(PreviewWorld.game(state), name);
    }
    
    /** Null for a block of the game. */
    String name(net.minecraft.world.level.block.state.BlockState state) {
        return used.get(state);
    }
    
    Path texture(String name) {
        String texture = textures.get(name);
        return texture == null ? null : files.get(texture);
    }
}
