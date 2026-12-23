package com.dfsek.terra.addons.chunkgenerator;

import com.dfsek.terra.addons.chunkgenerator.generation.natural.Tunnels;
import com.dfsek.terra.api.noise.NoiseSampler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;


class TunnelsTest {
    private static NoiseSampler flat(double value) {
        return new NoiseSampler() {
            @Override
            public double noise(long seed, double x, double y) {
                return value;
            }

            @Override
            public double noise(long seed, double x, double y, double z) {
                return value;
            }
        };
    }

    private static Tunnels.Column of(double floor, double roof) {
        return new Tunnels(flat(floor), flat(roof)).column(0, 0, 0);
    }

    @Test
    void opensFromTheFloorToTheRoof() {
        Tunnels.Column tunnel = of(70.6, 80.2);
        assertFalse(tunnel.open(70));
        assertTrue(tunnel.open(71));
        assertTrue(tunnel.open(80));
        assertFalse(tunnel.open(81));
    }

    @Test
    void thereIsNoneWithoutARoofOrWithoutRoom() {
        assertNull(of(70, -1000));
        assertNull(of(70, Double.NaN));
        assertNull(of(70, 70.9));
        assertNull(of(70, 60));
    }

    @Test
    void itsMouthIsWhereTheLandIsLower() {
        Tunnels.Column tunnel = of(70, 80);
        assertTrue(tunnel.covered(81));
        assertEquals(120, tunnel.surface(120));
        assertFalse(tunnel.covered(80));
        assertEquals(70, tunnel.surface(80));
        assertEquals(65, tunnel.surface(65));
    }

    @Test
    void otherCavesLeaveRockAboveIt() {
        assertFalse(of(70, 80).caves(83));
        assertTrue(of(70, 80).caves(85));
    }

    @Test
    void theRockAroundItIsItsLining() {
        // A tunnel in the columns with x below 4
        NoiseSampler roof = new NoiseSampler() {
            @Override
            public double noise(long seed, double x, double y) {
                return x < 4 ? 80 : -1000;
            }

            @Override
            public double noise(long seed, double x, double y, double z) {
                return noise(seed, x, z);
            }
        };
        Tunnels.Chunk chunk = new Tunnels(flat(70), roof).chunk(0, 0, 0);
        assertNotNull(chunk.column(3, 5));
        assertNull(chunk.column(4, 5));
        assertEquals(-2, chunk.lining(2, 82, 5), "the roof");
        assertEquals(-1, chunk.lining(5, 75, 5), "the wall");
        assertEquals(0, chunk.lining(7, 75, 5), "too far");
        assertEquals(0, chunk.lining(5, 95, 5), "too high");
        assertNull(new Tunnels(flat(70), roof).chunk(0, 32, 0));
    }
}
