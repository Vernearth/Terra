package com.dfsek.terra.addons.chunkgenerator;

import org.junit.jupiter.api.Test;

import java.util.List;

import com.dfsek.terra.addons.chunkgenerator.generation.natural.Storeys;
import com.dfsek.terra.api.noise.NoiseSampler;

import static org.junit.jupiter.api.Assertions.*;


class StoreysTest {
    private interface Shape {
        double at(double x, double z);
    }

    private static NoiseSampler map(Shape shape) {
        return new NoiseSampler() {
            @Override
            public double noise(long seed, double x, double y) {
                return shape.at(x, y);
            }

            @Override
            public double noise(long seed, double x, double y, double z) {
                return shape.at(x, z);
            }
        };
    }

    /** Two rooms over each other for x from 4 to 11: the upper one with water at 34 where z is below 8, the lower one with lava at -52. */
    private static Storeys.Chunk rooms() {
        Shape inside = (x, z) -> x >= 4 && x < 12 ? 1 : 0;
        return new Storeys(List.of(map((x, z) -> 30), map((x, z) -> -55)),
            List.of(map((x, z) -> inside.at(x, z) > 0 ? 40 : -1000), map((x, z) -> inside.at(x, z) > 0 ? -45 : -1000)),
            List.of(map((x, z) -> z < 8 ? 34 : -1000), map((x, z) -> -52)), 1, null).chunk(0, 0, 0, -64, 320);
    }

    @Test
    void openAndClosed() {
        Storeys.Chunk rooms = rooms();
        assertEquals(Storeys.OPEN, rooms.at(6, 38, 12));
        assertEquals(Storeys.CLOSED, rooms.at(6, 41, 12));
        assertEquals(Storeys.CLOSED, rooms.at(6, 30, 12));
        assertEquals(Storeys.CLOSED, rooms.at(2, 38, 12));
        assertEquals(Storeys.CLOSED, rooms.at(6, 0, 12));
        assertEquals(Storeys.OPEN, rooms.at(6, -46, 12));
        assertEquals(Storeys.CLOSED, rooms.at(6, 300, 12));
    }

    @Test
    void fluidsNeverRun() {
        Storeys.Chunk rooms = rooms();
        assertEquals(Storeys.WATER, rooms.at(6, 34, 3));
        assertEquals(Storeys.OPEN, rooms.at(6, 35, 3));
        assertEquals(Storeys.LAVA, rooms.at(6, -52, 3));
        // The next column has no water at that height: rock holds it
        assertEquals(Storeys.CLOSED, rooms.at(6, 34, 7));
        assertEquals(Storeys.OPEN, rooms.at(6, 34, 8));
        // No other cave opens the shore
        assertFalse(rooms.caves(3, 33, 3));
        assertTrue(rooms.caves(3, 38, 3));
    }

    @Test
    void liningAroundThem() {
        Storeys.Chunk rooms = rooms();
        assertEquals(-2, rooms.lining(6, 42, 12));
        assertEquals(-1, rooms.lining(2, 38, 12));
        assertEquals(0, rooms.lining(0, 38, 12));
    }

    @Test
    void nothingToDo() {
        assertNull(new Storeys(List.of(map((x, z) -> 30)), List.of(map((x, z) -> -1000)), List.of(), -1, null).chunk(0, 0, 0, -64, 320));
        assertThrows(IllegalArgumentException.class, () -> new Storeys(List.of(map((x, z) -> 30)), List.of(), List.of(), -1, null));
    }
}
