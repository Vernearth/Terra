package com.dfsek.terra.bukkit.nms;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;


/**
 * Places in the game's biome registry for the biomes that a reload adds. The game only takes biomes while it starts, so some
 * are registered empty, and a new biome borrows one until the next start. From then on it has its own name, and the one it
 * borrowed stays as a copy of it, for the chunks that were saved with it.
 */
public final class ReservedBiomes {
    private static final String PREFIX = "terra:reserved/";
    private static final int FREE = 32;
    
    /** Reserved id to the biome that took it, or to an empty string. */
    private final Map<String, String> places = Collections.synchronizedMap(new Object2ObjectLinkedOpenHashMap<>());
    private final Map<String, String> byBiome = new ConcurrentHashMap<>();
    private final Path file;
    
    private static volatile ReservedBiomes instance = null;
    
    ReservedBiomes(Path file) {
        this.file = file;
        try {
            if(Files.isRegularFile(file)) for(String line : Files.readAllLines(file)) {
                int split = line.indexOf('=');
                if(line.startsWith(PREFIX) && split > 0) put(line.substring(0, split), line.substring(split + 1));
            }
        } catch(IOException e) {
            throw new UncheckedIOException("Could not read " + file, e);
        }
        long free = places.values().stream().filter(String::isEmpty).count();
        for(int i = places.size(); free < FREE; i++, free++) put(PREFIX + i, "");
        save();
    }
    
    /** On start, before the biomes are registered. */
    static ReservedBiomes start(Path file) {
        return instance = new ReservedBiomes(file);
    }
    
    public static ReservedBiomes get() {
        return instance;
    }
    
    Collection<String> ids() {
        return List.copyOf(places.keySet());
    }
    
    /** The biome that took a place, or null. */
    public String biomeOf(String reserved) {
        String biome = places.get(reserved);
        return biome == null || biome.isEmpty() ? null : biome;
    }
    
    /** The place that a biome took, or null. */
    public String placeOf(String biome) {
        return byBiome.get(biome);
    }
    
    /** @return the place of the biome, a free one when it has none, or null when all are taken */
    public synchronized String take(String biome) {
        String place = byBiome.get(biome);
        if(place != null) return place;
        for(var entry : new ObjectArrayList<>(places.entrySet())) {
            if(!entry.getValue().isEmpty()) continue;
            put(entry.getKey(), biome);
            save();
            return entry.getKey();
        }
        return null;
    }
    
    private void put(String place, String biome) {
        places.put(place, biome);
        if(!biome.isEmpty()) byBiome.put(biome, place);
    }
    
    private void save() {
        List<String> lines = new ObjectArrayList<>();
        lines.add("# Biomes that a reload added, and the place each one took until the restart. Saved chunks depend on it: do not edit or delete.");
        places.forEach((place, biome) -> lines.add(place + "=" + biome));
        try {
            if(Files.isRegularFile(file) && Files.readAllLines(file).equals(lines)) return;
            Files.createDirectories(file.getParent());
            Path part = file.resolveSibling(file.getFileName() + ".part");
            Files.write(part, lines);
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
        } catch(IOException e) {
            throw new UncheckedIOException("Could not write " + file, e);
        }
    }
}
