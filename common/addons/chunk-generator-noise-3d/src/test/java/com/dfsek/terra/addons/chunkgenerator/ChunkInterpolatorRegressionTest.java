package com.dfsek.terra.addons.chunkgenerator;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;

import com.dfsek.terra.addons.chunkgenerator.config.noise.BiomeNoiseProperties;
import com.dfsek.terra.addons.chunkgenerator.config.noise.ThreadLocalNoiseHolder;
import com.dfsek.terra.addons.chunkgenerator.generation.math.interpolation.ChunkInterpolator;
import com.dfsek.terra.addons.chunkgenerator.generation.math.interpolation.LazilyEvaluatedInterpolator;
import com.dfsek.terra.addons.chunkgenerator.generation.math.samplers.Sampler3D;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.NaturalSettings;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.properties.Context;
import com.dfsek.terra.api.properties.PropertyKey;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


/**
 * The optimized ChunkInterpolator must produce exactly the same noise as the frozen legacy copy, bit for bit,
 * including at biome borders where neighbours with different blend settings alternate.
 */
class ChunkInterpolatorRegressionTest {
    private static final PropertyKey<BiomeNoiseProperties> KEY = Context.create(BiomeNoiseProperties.class);

    private static NoiseSampler sampler(double a, double b) {
        return new NoiseSampler() {
            @Override
            public double noise(long seed, double x, double y) {
                return Math.sin(x * a + seed) * Math.cos(y * b);
            }

            @Override
            public double noise(long seed, double x, double y, double z) {
                return Math.sin(x * a + seed) * Math.cos(z * b) + y * 0.013 - 0.3;
            }
        };
    }

    private static Biome biome(String id, BiomeNoiseProperties properties) {
        Context context = new Context().put(KEY, properties);
        return (Biome) Proxy.newProxyInstance(Biome.class.getClassLoader(), new Class<?>[]{ Biome.class }, (proxy, method, args) ->
            switch(method.getName()) {
                case "getContext" -> context;
                case "getID", "toString" -> id;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }

    private static BiomeNoiseProperties props(double a, double b, int distance, int step, double weight) {
        return new BiomeNoiseProperties(sampler(a, b), sampler(0, 0), sampler(0, 0), distance, step, weight, 1,
            new ThreadLocalNoiseHolder());
    }

    private static BiomeProvider provider() {
        List<Biome> biomes = List.of(
            biome("a", props(0.031, 0.017, 3, 4, 1.0)),
            biome("b", props(0.011, 0.043, 2, 2, 0.7)),
            biome("c", props(0.023, 0.029, 4, 3, 2.3)),
            biome("d", props(0.051, 0.007, 0, 1, 1.1)),
            biome("e", props(0.019, 0.013, 1, 8, 0.4)));
        return new BiomeProvider() {
            @Override
            public Biome getBiome(int x, int y, int z, long seed) {
                // Patchy layout with small cells and a y dependence, so every cell sees mixed neighbours.
                int h = Math.floorMod((x >> 3) * 73856093 ^ (z >> 2) * 19349663 ^ (y >> 5) * 83492791, 5);
                return biomes.get(h);
            }

            @Override
            public Iterable<Biome> getBiomes() {
                return biomes;
            }
        };
    }

    @Test
    void carverInterpolatorIdenticalToLegacy() {
        BiomeProvider provider = provider();
        // The cache keeps the value of whichever coordinate filled a slot first, so access order matters:
        // mirror the generator (x, z, then y downwards) and also a scrambled order.
        for(int[] res : new int[][]{ { 4, 2 }, { 1, 1 }, { 3, 5 }, { 16, 8 } }) {
            for(int order = 0; order < 2; order++) {
                LegacyLazilyEvaluatedInterpolator legacy = new LegacyLazilyEvaluatedInterpolator(provider, 3, -2, 320, KEY, -64,
                    res[0], res[1], 42);
                LazilyEvaluatedInterpolator current = new LazilyEvaluatedInterpolator(provider, 3, -2, 320, KEY, -64,
                    res[0], res[1], 42);
                for(int i = 0; i < 16 * 16 * 384; i++) {
                    int x, y, z;
                    if(order == 0) {
                        x = i / (16 * 384);
                        z = (i / 384) % 16;
                        y = 319 - i % 384;
                    } else {
                        int j = (int) ((i * 2654435761L) % (16 * 16 * 384));
                        x = j % 16;
                        z = (j / 16) % 16;
                        y = j / 256 - 64;
                    }
                    assertEquals(Double.doubleToRawLongBits(legacy.sample(x, y, z)), Double.doubleToRawLongBits(current.sample(x, y, z)),
                        "res " + res[0] + "/" + res[1] + " at " + x + "," + y + "," + z);
                }
            }
        }
    }

    @Test
    void identicalToLegacy() {
        BiomeProvider provider = provider();
        int maxBlend = 4 * 8;
        for(long seed : new long[]{ 0, 12345, -987654321L }) {
            for(int cx = -3; cx <= 3; cx += 2) {
                for(int cz = -2; cz <= 2; cz += 2) {
                    LegacyChunkInterpolator legacy = new LegacyChunkInterpolator(seed, cx, cz, provider, -64, 320, KEY, maxBlend);
                    ChunkInterpolator current = new ChunkInterpolator(seed, cx, cz, provider, -64, 320, KEY, maxBlend);
                    for(int x = 0; x < 16; x++) {
                        for(int z = 0; z < 16; z++) {
                            for(int y = -64; y < 320; y++) {
                                assertEquals(Double.doubleToRawLongBits(legacy.getNoise(x, y, z)),
                                    Double.doubleToRawLongBits(current.getNoise(x, y, z)),
                                    "seed " + seed + " chunk " + cx + "," + cz + " at " + x + "," + y + "," + z);
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void naturalOffIsVanilla() {
        BiomeProvider provider = provider();
        for(int cx = -2; cx <= 2; cx += 2) {
            LegacyChunkInterpolator legacy = new LegacyChunkInterpolator(9, cx, 1, provider, -64, 320, KEY, 32);
            ChunkInterpolator off = new ChunkInterpolator(9, cx, 1, provider, -64, 320, KEY, 32, NaturalSettings.OFF);
            Sampler3D plain = new Sampler3D(cx, 1, 9, -64, 320, provider, 4, KEY, 32);
            Sampler3D plainOff = new Sampler3D(cx, 1, 9, -64, 320, provider, 4, KEY, 32, NaturalSettings.OFF);
            for(int x = 0; x < 16; x++) for(int z = 0; z < 16; z++) for(int y = -64; y < 320; y += 3) {
                assertEquals(Double.doubleToRawLongBits(legacy.getNoise(x, y, z)), Double.doubleToRawLongBits(off.getNoise(x, y, z)));
                assertEquals(Double.doubleToRawLongBits(legacy.getNoise(x + 0.3, y + 0.7, z + 0.1)),
                    Double.doubleToRawLongBits(off.getNoise(x + 0.3, y + 0.7, z + 0.1)));
                assertEquals(Double.doubleToRawLongBits(plain.sample(x, y, z)), Double.doubleToRawLongBits(plainOff.sample(x, y, z)));
            }
        }
    }
    
    @Test
    void naturalOptionsChangeTerrainAndStayFinite() {
        BiomeProvider provider = provider();
        NaturalSettings[] options = {
            new NaturalSettings(true, false, null, 0, null, 0, null, 0, null, null, 0, null, null, 0, null, false, null, null),
            new NaturalSettings(false, true, null, 0, null, 0, null, 0, null, null, 0, null, null, 0, null, false, null, null),
            new NaturalSettings(false, false, sampler(0.05, 0.05), 6, null, 0, null, 0, null, null, 0, null, null, 0, null, false, null, null),
            new NaturalSettings(false, false, null, 0, null, 0, sampler(0.02, 0.03), 0.5, null, null, 0, null, null, 0, null, false, null, null),
        };
        Sampler3D vanilla = new Sampler3D(1, 1, 9, -64, 320, provider, 4, KEY, 32);
        for(NaturalSettings option : options) {
            Sampler3D natural = new Sampler3D(1, 1, 9, -64, 320, provider, 4, KEY, 32, option);
            int different = 0;
            for(int x = 0; x < 16; x++) for(int z = 0; z < 16; z++) for(int y = -64; y < 320; y += 5) {
                double v = natural.sample(x, y, z);
                assertTrue(Double.isFinite(v), option + " gave " + v);
                if(v != vanilla.sample(x, y, z)) different++;
            }
            assertNotEquals(0, different, "option had no effect: " + option);
        }
    }
}
