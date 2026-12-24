package com.dfsek.terra.api.world.chunk.generation.util;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;
import com.dfsek.terra.api.world.chunk.generation.ChunkGenerator;
import com.dfsek.terra.api.world.info.WorldProperties;


/**
 * Joins a new chunk to the ones generated before the pack changed, which would otherwise meet it in a straight cut.
 * <p>
 * Along the edge of the old chunks, the ground that is there is compared with the ground this pack would make in the same
 * place. The new terrain is moved up or down by that difference at the edge, and by less and less until {@link #RANGE}
 * blocks away. Where the pack still makes the same terrain the difference is zero, and nothing is touched. Next to the
 * edge the biome is the old one, up to an irregular line, so that the surface has no straight cut either.
 * <p>
 * The result only depends on the old chunks, never on new ones: the order in which chunks generate does not matter.
 */
public final class TerrainBlend {
    /** Blocks that it takes to go from the old terrain to the new one. */
    public static final int RANGE = 96;
    /** Chunks around the new one that have to be readable: the old ones in range, and one more to know their edges. */
    public static final int CHUNKS = RANGE / 16 + 2;
    /** A surface has at least this much ground below it. Less than that is a roof, a floating rock or a bridge. */
    public static final int THICKNESS = 8;
    /** No ground in the column, or unknown. */
    public static final int NONE = Integer.MIN_VALUE;

    /** Width of the strip that keeps the old biome. */
    private static final double BIOME_MIN = 5, BIOME_MAX = 22;

    /** Width of the strip where new caves don't open to the sky, and how deep the closed ground is at the edge. */
    private static final double ROOF_RANGE = 16, ROOF = 12;

    /** The chunks that already exist. */
    public interface Old {
        /** Whether the chunk has terrain from before the pack changed. */
        boolean isOld(int chunkX, int chunkZ);

        /** Highest ground block (see {@link #ground}), or {@link #NONE}. */
        int ground(int x, int z);

        /** Biome at the surface, or null when the pack no longer has it. */
        Biome biome(int x, int z);
    }

    /** Whether the terrain is solid at a height. */
    public interface Solid {
        boolean at(int y);
    }

    /**
     * One block at the edge of an old chunk.
     *
     * @param open the old chunk has a hole there: the mouth of a cave, a well
     */
    public record Edge(int x, int z, double difference, Biome old, boolean otherBiome, boolean open) {
    }

    private final int minY, originX, originZ;
    private final double[] offset = new double[256];
    private final double[] ground = new double[256];
    private final Biome[] biome = new Biome[256];
    private final double[] roof = new double[256];
    private final boolean moved;
    private final boolean closed;
    private final boolean otherBiome;

    private TerrainBlend(List<Edge> edges, ChunkGenerator generator, WorldProperties world, BiomeProvider provider, int chunkX, int chunkZ) {
        this.minY = world.getMinHeight();
        this.originX = chunkX << 4;
        this.originZ = chunkZ << 4;
        Arrays.fill(roof, Double.MAX_VALUE);
        boolean moved = false, otherBiome = false, closed = false;
        for (int i = 0; i < 256; i++) {
            int x = originX + (i & 15), z = originZ + (i >> 4);
            double total = 0, weighted = 0, closest = Double.MAX_VALUE;
            Edge nearest = null;
            for (Edge edge : edges) {
                double dx = x - edge.x, dz = z - edge.z;
                double squared = dx * dx + dz * dz;
                if (squared < closest) {
                    closest = squared;
                    nearest = edge;
                }
                if (squared >= RANGE * RANGE) continue;
                double weight = 1 / (squared * squared);
                total += weight;
                weighted += weight * edge.difference;
            }
            if (nearest == null || closest >= RANGE * RANGE) continue;
            double distance = Math.sqrt(closest);
            double near = 1 - (distance - 1) / (RANGE - 1);
            double move = weighted / total * near * near * (3 - 2 * near);
            boolean close = distance < ROOF_RANGE && !nearest.open && (nearest.otherBiome || Math.abs(nearest.difference) >= 0.5);
            boolean moves = Math.abs(move) >= 0.5;
            if (moves || close) {
                int here = generator.groundHeight(world, x, z, provider);
                if (here != NONE && moves) {
                    ground[i] = here;
                    // Never so far that there is no ground left, or no sky.
                    offset[i] = Math.clamp(here + move, minY + 2 * THICKNESS, world.getMaxHeight() - THICKNESS) - here;
                    moved |= offset[i] != 0;
                }
                if (here != NONE && close) {
                    roof[i] = here + offset[i] - ROOF * (1 - (distance - 1) / ROOF_RANGE);
                    closed = true;
                }
            }
            if (nearest.otherBiome && nearest.old != null && distance < BIOME_MIN + (BIOME_MAX - BIOME_MIN) * wobble(x, z)) {
                biome[i] = nearest.old;
                otherBiome = true;
            }
        }
        this.moved = moved;
        this.otherBiome = otherBiome;
        this.closed = closed;
    }

    /**
     * @param cache edges of the old chunks, kept between calls. They don't change while the pack is the same.
     * @return null when there is nothing to join, which is the usual case
     */
    public static TerrainBlend of(int chunkX, int chunkZ, Old old, ChunkGenerator generator, WorldProperties world, BiomeProvider provider,
                                  Map<Long, List<Edge>> cache) {
        List<Edge> edges = null;
        for (int cx = chunkX - CHUNKS + 1; cx < chunkX + CHUNKS; cx++) {
            for (int cz = chunkZ - CHUNKS + 1; cz < chunkZ + CHUNKS; cz++) {
                if (!old.isOld(cx, cz)) continue;
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dz == 0 || old.isOld(cx + dx, cz + dz)) continue;
                        // A corner only counts when it is all that touches the new chunk: otherwise the sides have it.
                        if (dx != 0 && dz != 0 && !(old.isOld(cx + dx, cz) && old.isOld(cx, cz + dz))) continue;
                        long key = ((long) cx << 36) ^ ((cz & 0xFFFFFFFFL) << 4) ^ ((dx + 1) * 3 + dz + 1);
                        List<Edge> side = cache.get(key);
                        if (side == null) {
                            side = side(cx, cz, dx, dz, old, generator, world, provider);
                            cache.put(key, side);
                        }
                        if (side.isEmpty()) continue;
                        if (edges == null) edges = new ObjectArrayList<>();
                        edges.addAll(side);
                    }
                }
            }
        }
        if (edges == null) return null;
        TerrainBlend blend = new TerrainBlend(edges, generator, world, provider, chunkX, chunkZ);
        return blend.moved || blend.otherBiome || blend.closed ? blend : null;
    }

    private static List<Edge> side(int cx, int cz, int dx, int dz, Old old, ChunkGenerator generator, WorldProperties world, BiomeProvider provider) {
        int length = dx != 0 && dz != 0 ? 1 : 16;
        int[] xs = new int[length], zs = new int[length];
        double[] difference = new double[length];
        for (int i = 0; i < length; i++) {
            int x = xs[i] = (cx << 4) + (dx < 0 ? 0 : dx > 0 ? 15 : i);
            int z = zs[i] = (cz << 4) + (dz < 0 ? 0 : dz > 0 ? 15 : i);
            int before = old.ground(x, z), now = generator.groundHeight(world, x, z, provider);
            difference[i] = before == NONE || now == NONE ? Double.NaN : before - now;
        }
        List<Edge> edges = new ObjectArrayList<>(length);
        for (int i = 0; i < length; i++) {
            // One odd column (the mouth of a cave, a well) is not the height of the terrain.
            double[] around = Arrays.stream(difference, Math.max(0, i - 3), Math.min(length, i + 4)).filter(value -> !Double.isNaN(value)).sorted().toArray();
            if (around.length == 0) continue;
            double usual = around[around.length / 2];
            boolean odd = Double.isNaN(difference[i]) || Math.abs(difference[i] - usual) > 10;
            double value = odd ? usual : difference[i];
            Biome before = old.biome(xs[i], zs[i]);
            boolean other = before != null && !before.getID().equals(provider.getBiome(xs[i], world.getMaxHeight() - 1, zs[i], world.getSeed()).getID());
            edges.add(new Edge(xs[i], zs[i], value, before, other, odd));
        }
        return edges;
    }

    /** Highest solid block with solid ground below it, or {@link #NONE}. */
    public static int ground(Solid solid, int minY, int maxY) {
        int run = 0;
        for (int y = maxY - 1; y >= minY; y--) {
            run = solid.at(y) ? run + 1 : 0;
            if (run == THICKNESS) return y + THICKNESS - 1;
        }
        return NONE;
    }

    private static int index(int x, int z) {
        return Math.clamp(x, 0, 15) | Math.clamp(z, 0, 15) << 4;
    }

    public boolean isMoved(int x, int z) {
        return offset[index(x, z)] != 0;
    }

    /**
     * The height to take the terrain from, for a block of the chunk: what is above the ground moves with it, what is below is
     * stretched down to the bottom of the world, which stays.
     */
    public double source(int x, double y, int z) {
        int i = index(x, z);
        double move = offset[i];
        if (move == 0) return y;
        double top = ground[i] + move;
        if (y >= top) return y - move;
        return minY + (y - minY) * (ground[i] - minY) / (top - minY);
    }

    /**
     * Whether a cave must not go through a block of the chunk. The caves of the new pack don't continue the old ones: one that
     * opens right at the edge of an old chunk is a hole with a straight wall.
     */
    public boolean isClosed(int x, int y, int z) {
        return y > roof[index(x, z)];
    }

    /** The old biome, in the columns next to the old chunks that keep it. Null in the others. */
    public Biome biome(int x, int z) {
        return biome[index(x - originX, z - originZ)];
    }

    public boolean hasOtherBiome() {
        return otherBiome;
    }

    /** The biomes of the chunk, with the old ones where they stay. Caves keep the biome they have. */
    public BiomeProvider biomes(BiomeProvider provider) {
        if (!otherBiome) return provider;
        return new BiomeProvider() {
            @Override
            public Biome getBiome(int x, int y, int z, long seed) {
                Biome kept = inside(x, z) ? biome(x, z) : null;
                Biome now = provider.getBiome(x, y, z, seed);
                if (kept == null) return now;
                return provider.getBaseBiome(x, z, seed).filter(base -> base != now).isPresent() ? now : kept;
            }

            @Override
            public Optional<Biome> getBaseBiome(int x, int z, long seed) {
                Biome kept = inside(x, z) ? biome(x, z) : null;
                return kept == null ? provider.getBaseBiome(x, z, seed) : Optional.of(kept);
            }

            @Override
            public Iterable<Biome> getBiomes() {
                return provider.getBiomes();
            }
        };
    }

    private boolean inside(int x, int z) {
        return x >> 4 == originX >> 4 && z >> 4 == originZ >> 4;
    }

    /** Smooth noise from 0 to 1, for a line that does not look drawn. */
    private static double wobble(int x, int z) {
        return (smooth(x, z, 11) * 2 + smooth(x, z, 4)) / 3;
    }

    private static double smooth(int x, int z, int size) {
        int gx = Math.floorDiv(x, size), gz = Math.floorDiv(z, size);
        double fx = Math.floorMod(x, size) / (double) size, fz = Math.floorMod(z, size) / (double) size;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = random(gx, gz, size), b = random(gx + 1, gz, size), c = random(gx, gz + 1, size), d = random(gx + 1, gz + 1, size);
        return (a + (b - a) * fx) * (1 - fz) + (c + (d - c) * fx) * fz;
    }

    private static double random(int x, int z, int salt) {
        long hash = (x * 341873128712L + z * 132897987541L + salt) * 0x9E3779B97F4A7C15L;
        hash = (hash ^ hash >>> 32) * 0xD6E8FEB86659FD93L;
        return (hash >>> 40) / (double) (1 << 24);
    }
}
