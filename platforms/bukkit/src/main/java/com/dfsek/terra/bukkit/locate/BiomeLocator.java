package com.dfsek.terra.bukkit.locate;

import com.dfsek.terra.api.noise.TerrainSamplers;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.biome.generation.BiomeAreas;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import it.unimi.dsi.fastutil.objects.Object2ShortOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;


/**
 * Finds the nearest place of a biome without a chunk: only the biomes are calculated, on several threads that give way to the rest of the
 * server. Squares of the world are looked at from the nearest to the farthest, and it stops when no other can have a nearer one.
 * What was calculated is remembered, so the next search around the same place, for any biome, has almost nothing to do.
 */
public final class BiomeLocator {
    private static final int THREADS = Math.max(2, Runtime.getRuntime().availableProcessors() / 2);
    private static final int MOST_BYTES = 24 << 20;
    /** Two results are never nearer to each other than this: they would be the same patch. */
    private static final int APART = 700;

    /** Nanoseconds a search works before it lets another one go on. */
    private static final long TURN = 5_000_000;

    private static final ThreadPoolExecutor WORKERS = workers();

    private final BiomeProvider provider;
    private final BiomeAreas areas;
    private final long seed;
    private final int minY, maxY, size, step, n;
    private final Biome[] biomes;
    private final Map<Biome, Short> numbers = new Object2ShortOpenHashMap<>();
    /** Squares by their coordinates: the number of the biome of each place. */
    private final Cache<Long, short[]> known;

    /** @param ground false for a place under or over the ground, where y is part of the answer */
    public record Found(Biome biome, int x, int y, int z, double distance, boolean ground) {
    }

    /** @param areas squares it looked at, and how many of them it already knew */
    public record Result(List<Found> places, int areas, int remembered, double milliseconds, boolean complete) {
    }

    public BiomeLocator(BiomeProvider provider, long seed, int minY, int maxY) {
        this.provider = provider;
        this.areas = BiomeAreas.of(provider);
        this.seed = seed;
        this.minY = minY;
        this.maxY = maxY;
        this.size = areas.areaSize();
        this.step = areas.areaStep();
        this.n = (size + step - 1) / step;
        this.biomes = provider.stream().distinct().toArray(Biome[]::new);
        for(short i = 0; i < biomes.length; i++) numbers.put(biomes[i], i);
        this.known = Caffeine.newBuilder().maximumSize(Math.max(64, MOST_BYTES / (n * n * 2L))).build();
    }

    private static ThreadPoolExecutor workers() {
        AtomicInteger number = new AtomicInteger();
        var pool = new ThreadPoolExecutor(THREADS, THREADS, 20, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
            Thread thread = new Thread(task, "terra-locate-" + number.incrementAndGet());
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    public BiomeProvider provider() {
        return provider;
    }

    /** Never blocks. The future ends on a thread of the search: go back to the main one before touching the world. */
    public CompletableFuture<Result> locate(int x, int z, int radius, int count, long mostMilliseconds, Predicate<Biome> wanted) {
        return CompletableFuture.supplyAsync(() -> new Search(x, z, radius, count, mostMilliseconds, wanted), WORKERS).thenCompose(Search::start);
    }

    /** Height to stand on, from the noise of the terrain. */
    private int ground(Biome biome, int x, int z) {
        if(!biome.getContext().has(TerrainSamplers.class)) return 100;
        TerrainSamplers terrain = biome.getContext().get(TerrainSamplers.class);
        double elevation = terrain.elevation().noise(seed, x, z);
        for(int y = maxY - 1; y > minY; y--) if(terrain.base().noise(seed, x, y, z) + elevation > 0) return Math.max(y, 62) + 1;
        return 100;
    }

    private short[] area(int areaX, int areaZ, AtomicInteger remembered) {
        long key = (long) areaX << 32 | areaZ & 0xFFFFFFFFL;
        short[] found = known.getIfPresent(key);
        if(found != null) {
            remembered.incrementAndGet();
            return found;
        }
        Biome[] made = areas.area(areaX, areaZ, seed);
        found = new short[made.length];
        for(int i = 0; i < made.length; i++) found[i] = numbers.getOrDefault(made[i], (short) -1);
        known.put(key, found);
        return found;
    }

    private final class Search {
        private final int x, z, count;
        private final boolean[] wanted = new boolean[biomes.length];
        private final boolean columns, heights;
        private final long begin = System.nanoTime(), end;
        /** Squares, the nearest first: how near its nearest place is, and its coordinates. */
        private final double[] near;
        private final long[] order;
        private final AtomicInteger next = new AtomicInteger(), looked = new AtomicInteger(), remembered = new AtomicInteger();
        private final List<Found> candidates = new ObjectArrayList<>();
        /** Nothing farther than this can still be an answer. */
        private volatile double enough;
        private volatile boolean late;

        private Search(int x, int z, int radius, int count, long mostMilliseconds, Predicate<Biome> filter) {
            this.x = x;
            this.z = z;
            this.enough = radius;
            this.count = count;
            this.end = begin + mostMilliseconds * 1_000_000;
            boolean inColumns = false, atHeights = false;
            for(int i = 0; i < biomes.length; i++) {
                if(!filter.test(biomes[i])) continue;
                wanted[i] = true;
                if(areas.onlyAtHeight(biomes[i])) atHeights = true;
                else inColumns = true;
            }
            this.columns = inColumns;
            this.heights = atHeights;
            int lowX = Math.floorDiv(x - radius, size), highX = Math.floorDiv(x + radius, size);
            int lowZ = Math.floorDiv(z - radius, size), highZ = Math.floorDiv(z + radius, size);
            record Square(double distance, long place) {
            }
            List<Square> squares = new ObjectArrayList<>();
            for(int ax = lowX; ax <= highX; ax++) for(int az = lowZ; az <= highZ; az++) {
                double dx = Math.max(0, Math.max(ax * (double) size - x, x - (ax + 1) * (double) size));
                double dz = Math.max(0, Math.max(az * (double) size - z, z - (az + 1) * (double) size));
                double distance = Math.sqrt(dx * dx + dz * dz);
                if(distance <= radius) squares.add(new Square(distance, (long) ax << 32 | az & 0xFFFFFFFFL));
            }
            squares.sort(Comparator.comparingDouble(Square::distance));
            this.near = squares.stream().mapToDouble(Square::distance).toArray();
            this.order = squares.stream().mapToLong(Square::place).toArray();
        }

        private CompletableFuture<Result> start() {
            if(!columns && !heights) return CompletableFuture.completedFuture(result());
            CompletableFuture<?>[] parts = new CompletableFuture[Math.min(THREADS, order.length)];
            Arrays.setAll(parts, i -> {
                CompletableFuture<Void> part = new CompletableFuture<>();
                WORKERS.execute(() -> work(part));
                return part;
            });
            return CompletableFuture.allOf(parts).thenApply(done -> result());
        }

        /** Some squares, and then to the end of the queue: a long search does not make a short one wait. */
        private void work(CompletableFuture<Void> part) {
            try {
                long turn = System.nanoTime() + TURN;
                for(int i = next.getAndIncrement(); i < order.length && near[i] < enough; i = next.getAndIncrement()) {
                    looked.incrementAndGet();
                    look((int) (order[i] >> 32), (int) order[i]);
                    long now = System.nanoTime();
                    if(now > end) {
                        late = true;
                        break;
                    }
                    if(now > turn && !WORKERS.getQueue().isEmpty()) {
                        WORKERS.execute(() -> work(part));
                        return;
                    }
                }
                part.complete(null);
            } catch(Throwable error) {
                part.completeExceptionally(error);
            }
        }

        private void look(int areaX, int areaZ) {
            short[] area = area(areaX, areaZ, remembered);
            double best = enough * enough;
            int at = -1, atY = 0;
            boolean ground = true;
            if(columns) {
                for(int i = 0; i < n; i++) {
                    double dx = areaX * (double) size + i * step - x;
                    if(dx * dx >= best) continue;
                    for(int j = 0; j < n; j++) {
                        int number = area[i * n + j];
                        if(number < 0 || !wanted[number]) continue;
                        double dz = areaZ * (double) size + j * step - z, distance = dx * dx + dz * dz;
                        if(distance < best) {
                            best = distance;
                            at = i * n + j;
                        }
                    }
                }
            }
            if(heights) {
                // Every 32 blocks is enough for a cave biome, and every 8 up.
                int skip = Math.max(1, 32 / step);
                for(int i = 0; i < n; i += skip) for(int j = 0; j < n; j += skip) {
                    int number = area[i * n + j], bx = areaX * size + i * step, bz = areaZ * size + j * step;
                    double dx = (double) bx - x, dz = (double) bz - z, distance = dx * dx + dz * dz;
                    if(distance >= best || number < 0) continue;
                    for(int y = maxY - 8; y >= minY + 8; y -= 8) {
                        Short here = numbers.get(areas.atHeight(biomes[number], bx, y, bz, seed));
                        if(here == null || here == number || !wanted[here]) continue;
                        best = distance;
                        at = i * n + j;
                        atY = y;
                        ground = false;
                        break;
                    }
                }
            }
            if(at < 0) return;
            int bx = areaX * size + at / n * step, bz = areaZ * size + at % n * step;
            Biome biome = biomes[area[at]];
            add(new Found(ground ? biome : areas.atHeight(biome, bx, atY, bz, seed), bx, atY, bz, Math.sqrt(best), ground));
        }

        private synchronized void add(Found found) {
            candidates.add(found);
            candidates.sort(Comparator.comparingDouble(Found::distance));
            List<Found> apart = apart();
            if(apart.size() >= count) enough = Math.min(enough, apart.get(count - 1).distance());
        }

        private List<Found> apart() {
            List<Found> chosen = new ObjectArrayList<>();
            for(Found found : candidates) {
                if(chosen.size() >= count) break;
                boolean separate = true;
                for(Found other : chosen) separate &= Math.hypot(found.x() - other.x(), found.z() - other.z()) >= APART;
                if(separate) chosen.add(found);
            }
            return chosen;
        }

        private synchronized Result result() {
            List<Found> places = new ObjectArrayList<>();
            for(Found found : apart()) places.add(found.ground() ? settle(found) : found);
            return new Result(places, looked.get(), remembered.get(), (System.nanoTime() - begin) / 1e6, !late);
        }

        /** The border of a biome is bent by some blocks: moves the place to one that has it for sure, and to the ground. */
        private Found settle(Found found) {
            for(int away = 0; away <= 32; away += 4) {
                for(int dx = -away; dx <= away; dx += 4) for(int dz = -away; dz <= away; dz += 4) {
                    if(Math.max(Math.abs(dx), Math.abs(dz)) != away) continue;
                    int bx = found.x() + dx, bz = found.z() + dz;
                    if(provider.getBaseBiome(bx, bz, seed).orElseGet(() -> provider.getBiome(bx, 64, bz, seed)) != found.biome()) continue;
                    return new Found(found.biome(), bx, ground(found.biome(), bx, bz), bz, Math.hypot(bx - x, bz - z), true);
                }
            }
            return new Found(found.biome(), found.x(), ground(found.biome(), found.x(), found.z()), found.z(), found.distance(), true);
        }
    }
}
