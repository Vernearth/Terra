package com.dfsek.terra.bukkit.nms;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;


class BiomeOrderTest {
    @TempDir
    Path folder;
    
    private List<String> start(String... biomes) {
        return BiomeOrder.of(folder.resolve("layouts/biome-order.txt"), List.of(biomes));
    }
    
    @Test
    void theOrderDoesNotDependOnTheOneTheyCome() {
        assertEquals(List.of("t:a", "t:b", "t:c"), start("t:c", "t:a", "t:b"));
        assertEquals(List.of("t:a", "t:b", "t:c"), start("t:b", "t:c", "t:a"));
    }
    
    @Test
    void aNewOneGoesLastAndOneThatLeavesKeepsItsPlace() {
        start("t:b", "t:c");
        assertEquals(List.of("t:b", "t:c", "t:a"), start("t:a", "t:c"));
        assertEquals(List.of("t:b", "t:c", "t:a"), start("t:a", "t:b"));
    }
}
