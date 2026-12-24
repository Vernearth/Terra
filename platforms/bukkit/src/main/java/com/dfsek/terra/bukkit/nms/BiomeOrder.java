package com.dfsek.terra.bukkit.nms;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.List;
import java.util.Set;


/**
 * The order in which the biomes of the packs go into the game, the same on every start. The game numbers the biomes by
 * that order, and some servers save chunks with the number instead of the name: in another order, every saved chunk would
 * change its biome. A biome that leaves the packs keeps its place, and a new one goes to the end.
 */
final class BiomeOrder {
    private BiomeOrder() {
    }
    
    /**
     * @param present the biomes of the packs now
     * @return all that were ever there, {@code present} included
     */
    static List<String> of(Path file, Collection<String> present) {
        try {
            return read(file, present);
        } catch(IOException e) {
            // Without it the saved chunks would change their biomes: better not to start.
            throw new UncheckedIOException("Could not read or write " + file, e);
        }
    }
    
    private static List<String> read(Path file, Collection<String> present) throws IOException {
        Set<String> order = new ObjectLinkedOpenHashSet<>();
        if(Files.isRegularFile(file)) {
            for(String line : Files.readAllLines(file)) if(!line.isBlank() && !line.startsWith("#")) order.add(line.trim());
        }
        int before = order.size();
        present.stream().sorted().forEach(order::add);
        if(order.size() != before) {
            List<String> lines = new ObjectArrayList<>();
            lines.add("# The number that each biome has in the game, by line. Saved chunks depend on it: do not edit, sort or delete.");
            lines.addAll(order);
            Files.createDirectories(file.getParent());
            Path part = file.resolveSibling(file.getFileName() + ".part");
            Files.write(part, lines);
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
        }
        return List.copyOf(order);
    }
}
