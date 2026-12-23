package com.dfsek.terra.bukkit.nms;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;


class ReservedBiomesTest {
    @TempDir
    Path folder;
    
    private ReservedBiomes start() {
        return new ReservedBiomes(folder.resolve("layouts/biome-reserved.txt"));
    }
    
    @Test
    void aBiomeKeepsItsPlaceAfterARestart() {
        String place = start().take("t:new");
        ReservedBiomes after = start();
        assertEquals("t:new", after.biomeOf(place));
        assertEquals(place, after.take("t:new"));
        assertNotEquals(place, after.take("t:other"));
    }
    
    @Test
    void thereAreAlwaysFreePlacesAfterARestart() {
        ReservedBiomes first = start();
        for(int i = 0; i < 32; i++) assertNotNull(first.take("t:" + i));
        assertNull(first.take("t:one_more"));
        assertNotNull(start().take("t:one_more"));
        assertEquals(65, start().ids().size());
    }
}
