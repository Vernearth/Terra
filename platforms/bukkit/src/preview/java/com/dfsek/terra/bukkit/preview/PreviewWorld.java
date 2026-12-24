package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.block.entity.BlockEntity;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.entity.Entity;
import com.dfsek.terra.api.entity.EntityType;
import com.dfsek.terra.api.entity.ItemFrame;
import com.dfsek.terra.api.inventory.ItemStack;
import com.dfsek.terra.api.postgen.PostgenCallback;
import com.dfsek.terra.api.world.ServerWorld;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;
import com.dfsek.terra.api.world.chunk.generation.ChunkGenerator;
import com.dfsek.terra.api.world.chunk.generation.ProtoChunk;
import com.dfsek.terra.api.world.chunk.generation.ProtoWorld;
import com.dfsek.terra.api.world.info.WorldProperties;
import com.dfsek.terra.bukkit.world.block.data.BukkitBlockState;
import net.minecraft.world.level.block.Blocks;
import org.bukkit.craftbukkit.block.data.CraftBlockData;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.IntStream;


/** A square of the world in memory, all of one biome. Coordinates are the ones of the world; outside of it there is air. */
final class PreviewWorld implements ProtoWorld {
    private static final net.minecraft.world.level.block.state.BlockState AIR = Blocks.AIR.defaultBlockState();
    
    final int minX, minZ, size, minY, maxY;
    /** A number of {@link States} for each block; 0 is air. */
    final char[] blocks;
    final Map<String, Integer> placed = new TreeMap<>();
    final Map<String, Integer> furniture = new TreeMap<>();
    /** Solid height before anything was planted. */
    final int[] ground;
    
    /** A biome of the underground. Its ground is the floor of the caves, and columns without one have none. */
    final boolean cave;
    /** The highest a cave of the biome is. */
    private final int cavesTop;
    
    private final int chunkX, chunkZ, chunks;
    private final ConfigPack pack;
    private final ChunkGenerator generator;
    private final BiomeProvider biomes;
    private final long seed;

    /** What a thread is planting now. */
    private static final class Plant {
        private int x, z, reach;
        private final Map<String, int[]> placed = new java.util.HashMap<>();
        private final Map<String, Integer> furniture = new TreeMap<>();
    }

    private final ThreadLocal<Plant> plant = ThreadLocal.withInitial(Plant::new);
    /** Nothing is higher in a column than this. Null until the ground is there. */
    private int[] tops;
    
    PreviewWorld(ConfigPack pack, BiomeProvider biomes, long seed, int chunkX, int chunkZ, int chunks, int minY, int maxY, Integer cavesTop) {
        this.cave = cavesTop != null;
        this.cavesTop = cave ? cavesTop : maxY;
        this.pack = pack;
        this.biomes = biomes;
        this.generator = pack.getGeneratorProvider().newInstance(pack);
        this.seed = seed;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.chunks = chunks;
        this.minX = chunkX << 4;
        this.minZ = chunkZ << 4;
        this.size = chunks << 4;
        this.minY = minY;
        this.maxY = maxY;
        this.blocks = new char[size * size * (maxY - minY)];
        this.ground = new int[size * size];
    }
    
    /** The same biome everywhere, in the caves too. */
    static BiomeProvider only(Biome biome) {
        return new BiomeProvider() {
            @Override
            public Biome getBiome(int x, int y, int z, long seed) {
                return biome;
            }
            
            @Override
            public Optional<Biome> getBaseBiome(int x, int z, long seed) {
                return Optional.of(biome);
            }
            
            @Override
            public Iterable<Biome> getBiomes() {
                return java.util.List.of(biome);
            }
        };
    }
    
    static net.minecraft.world.level.block.state.BlockState game(BlockState state) {
        return ((CraftBlockData) ((BukkitBlockState) state).getHandle()).getState();
    }
    
    void generate() {
        generate(true);
    }
    
    /** The highest place the dimension of the pack has. */
    static int top(ConfigPack pack) {
        return Integer.getInteger("preview.top", 384);
    }
    
    void generate(boolean plants) {
        generate(plants, Runtime.getRuntime().availableProcessors());
    }

    /** As many chunks to each side as a plant or a structure may touch. The game allows one. */
    private static final int REACH = 2;

    void generate(boolean plants, int most) {
        IntStream.range(0, chunks * chunks).parallel().forEach(i -> {
            int cx = chunkX + i % chunks, cz = chunkZ + i / chunks;
            generator.generateChunkData(new Part(cx << 4, cz << 4), this, biomes, cx, cz);
        });
        if(cave) {
            for(int x = 0; x < size; x++) for(int z = 0; z < size; z++) ground[x + z * size] = solidHeight(x, z);
        } else System.arraycopy(highest(States.OCCLUDES), 0, ground, 0, ground.length);
        Main.step("  terrain");
        if(!plants) return;
        tops = highest(States.SOME);
        PreviewPlatform.FEATURES.on = true;
        // Every row of chunks waits for the one before it, so far that they never touch the same blocks: the same world comes out as one
        // chunk after the other.
        int threads = Math.clamp(most, 1, chunks);
        var next = new AtomicInteger();
        var done = new AtomicIntegerArray(chunks);
        var time = new AtomicLong();
        var failed = new AtomicReference<Throwable>();
        Callable<Plant> work = () -> {
            Plant mine = plant.get();
            long start = cpu();
            try {
                for(int row; (row = next.getAndIncrement()) < chunks; ) for(int x = 0; x < chunks; x++) {
                    while(row > 0 && done.get(row - 1) < Math.min(chunks, x + 2 * REACH + 1)) {
                        if(failed.get() != null) return mine;
                        LockSupport.parkNanos(50_000);
                    }
                    mine.x = chunkX + x;
                    mine.z = chunkZ + row;
                    for(var stage : pack.getStages()) stage.populate(this);
                    done.set(row, x + 1);
                }
            } catch(Throwable e) {
                failed.compareAndSet(null, e);
            } finally {
                time.addAndGet(cpu() - start);
                plant.remove();
            }
            return mine;
        };
        int reach = 0;
        try(var pool = Executors.newFixedThreadPool(threads)) {
            for(var part : pool.invokeAll(Collections.nCopies(threads, work))) {
                Plant mine = part.get();
                mine.placed.forEach((name, count) -> placed.merge(name, count[0], Integer::sum));
                mine.furniture.forEach((name, count) -> furniture.merge(name, count, Integer::sum));
                reach = Math.max(reach, mine.reach);
            }
        } catch(InterruptedException | ExecutionException e) {
            throw new IllegalStateException(e);
        } finally {
            PreviewPlatform.FEATURES.on = false;
        }
        if(failed.get() != null) throw new IllegalStateException(failed.get());
        join();
        if(reach > REACH) System.err.println("WARNING: a plant looks at blocks " + reach + " chunks away: two previews of this area can differ in some blocks");
        plantTime = time.get() / 1e6 / (chunks * chunks);
    }

    /** Fences, walls and panes get their shape when everything stands, as the game does with the blocks the plugin marks. */
    void join() {
        // They only ask the world for the block above and for shapes that don't depend on the place.
        var level = (net.minecraft.world.level.LevelReader) java.lang.reflect.Proxy.newProxyInstance(PreviewWorld.class.getClassLoader(),
            new Class<?>[]{ net.minecraft.world.level.LevelReader.class }, (proxy, method, args) -> {
                if(method.getName().equals("getBlockState")) return joint((net.minecraft.core.BlockPos) args[0]);
                throw new UnsupportedOperationException(method.getName());
            });
        var ticks = (net.minecraft.world.level.ScheduledTickAccess) java.lang.reflect.Proxy.newProxyInstance(PreviewWorld.class.getClassLoader(),
            new Class<?>[]{ net.minecraft.world.level.ScheduledTickAccess.class }, (proxy, method, args) -> null);
        var random = net.minecraft.util.RandomSource.create(0);
        for(int i = 0; i < blocks.length; i++) {
            var state = States.of(blocks[i]);
            if(!com.dfsek.terra.bukkit.util.Joints.joins(state)) continue;
            var pos = new net.minecraft.core.BlockPos(i % size, i / (size * size) + minY, i / size % size);
            // The waterlogged ones would ask for a tick of the water, which the preview doesn't have.
            var water = net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;
            boolean wet = state.getValueOrElse(water, false);
            var shaped = com.dfsek.terra.bukkit.util.Joints.shape(wet ? state.setValue(water, false) : state, pos, level, ticks, random, this::joint);
            blocks[i] = States.id(wet ? shaped.setValue(water, true) : shaped);
        }
    }

    private net.minecraft.world.level.block.state.BlockState joint(net.minecraft.core.BlockPos pos) {
        return local(pos.getX(), pos.getY(), pos.getZ());
    }

    /** The highest block of every column that has one of these flags, or one below the world. */
    int[] highest(int flags) {
        int[] found = new int[size * size];
        IntStream.range(0, size).parallel().forEach(z -> {
            Arrays.fill(found, z * size, (z + 1) * size, minY - 1);
            int left = size;
            for(int y = maxY - 1; y >= minY && left > 0; y--) {
                int at = ((y - minY) * size + z) * size;
                for(int x = 0; x < size; x++) if((States.flags(blocks[at + x]) & flags) != 0 && found[z * size + x] < minY) {
                    found[z * size + x] = y;
                    left--;
                }
            }
        });
        return found;
    }

    /** Only the ground, one chunk after the other: milliseconds for each. */
    double time() {
        long start = cpu();
        for(int i = 0; i < chunks * chunks; i++) {
            int cx = chunkX + i % chunks, cz = chunkZ + i / chunks;
            generator.generateChunkData(new Part(cx << 4, cz << 4), this, biomes, cx, cz);
        }
        return (cpu() - start) / 1e6 / (chunks * chunks);
    }
    
    /**
     * As for a player who flies: a wide strip where the land of one row is made while the one two rows behind is planted. That is what
     * the caches of the plugin have to hold. Every block is the same however many threads there are.
     *
     * @return milliseconds of the processor for each chunk: the land, and what is planted
     */
    double[] fly(int threads) {
        var time = new double[2];
        tops = new int[size * size];
        try(var pool = Executors.newFixedThreadPool(threads)) {
            for(int row = 0; row < chunks + REACH; row++) {
                int z = chunkZ + row, behind = row - REACH;
                if(row < chunks) {
                    time[0] += all(pool, 1, x -> generator.generateChunkData(new Part(x << 4, z << 4), this, biomes, x, z));
                    for(int bz = row * 16; bz < row * 16 + 16; bz++) for(int x = 0; x < size; x++) {
                        ground[x + bz * size] = highest(x, bz, States.OCCLUDES);
                        tops[x + bz * size] = highest(x, bz, States.SOME);
                    }
                }
                if(behind >= 0) time[1] += all(pool, 2 * REACH + 1, x -> {
                    Plant mine = plant.get();
                    mine.x = x;
                    mine.z = chunkZ + behind;
                    for(var stage : pack.getStages()) stage.populate(this);
                });
            }
        } catch(InterruptedException | ExecutionException e) {
            throw new IllegalStateException(e);
        }
        return new double[]{ time[0] / 1e6 / (chunks * chunks), time[1] / 1e6 / (chunks * chunks) };
    }
    
    private int highest(int x, int z, int flags) {
        for(int y = maxY - 1; y >= minY; y--) if((States.flags(blocks[((y - minY) * size + z) * size + x]) & flags) != 0) return y;
        return minY - 1;
    }
    
    /** The chunks of a row, those that are this far apart at the same time. */
    private long all(java.util.concurrent.ExecutorService pool, int apart, java.util.function.IntConsumer work)
        throws InterruptedException, ExecutionException {
        long time = 0;
        for(int first = 0; first < apart; first++) {
            java.util.List<Callable<Long>> tasks = new java.util.ArrayList<>();
            for(int x = first; x < chunks; x += apart) {
                int at = chunkX + x;
                tasks.add(() -> {
                    long start = cpu();
                    work.accept(at);
                    return cpu() - start;
                });
            }
            for(var part : pool.invokeAll(tasks)) time += part.get();
        }
        return time;
    }
    
    /** Time of the processor for this thread: other programs weigh less on it than on the clock. */
    private static long cpu() {
        return java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
    }
    
    /** Milliseconds for the plants and structures of a chunk, after generate(). */
    double plantTime;
    
    /** Only a structure, on a flat floor or on a hillside with a pond below it. */
    long show(com.dfsek.terra.api.structure.Structure structure, boolean slope) {
        for(int x = 0; x < size; x++) for(int z = 0; z < size; z++) {
            int top = 64;
            if(slope) {
                double down = (x - size / 2) * 0.34 + (z - size / 2) * 0.16;
                top = 64 - (int) Math.round(down + Math.sin(x * 0.35) * 0.8 + Math.cos(z * 0.3) * 0.8 + (down > 5 ? Math.min(5, (down - 5) * 0.7) : 0));
                // The place itself is on the ground, as a feature would choose it.
                if(Math.abs(x - size / 2) <= 1 && Math.abs(z - size / 2) <= 1) top = 64;
            }
            for(int y = Math.max(minY, top - 12); y <= top; y++) {
                set(minX + x, y, minZ + z, (y == top ? Blocks.GRASS_BLOCK : y > top - 4 ? Blocks.DIRT : Blocks.STONE).defaultBlockState());
            }
            for(int y = top + 1; slope && y <= 56; y++) set(minX + x, y, minZ + z, Blocks.WATER.defaultBlockState());
            if(slope && top >= 56 && (x * 7 + z * 13) % 5 == 0) set(minX + x, top + 1, minZ + z, Blocks.SHORT_GRASS.defaultBlockState());
        }
        long start = System.nanoTime();
        structure.generate(minX + size / 2, 65, minZ + size / 2, this, new java.util.Random(seed), com.dfsek.terra.api.util.Rotation.NONE, minX + size / 2 >> 4, minZ + size / 2 >> 4);
        join();
        return System.nanoTime() - start;
    }
    
    private int solidHeight(int x, int z) {
        if(cave) {
            for(int y = cavesTop; y > minY + 6; y--) {
                if(local(x, y, z).canOcclude() && open(x, y + 1, z) && open(x, y + 2, z) && open(x, y + 3, z)) return y;
            }
            return minY - 1;
        }
        for(int y = maxY - 1; y >= minY; y--) if(local(x, y, z).canOcclude()) return y;
        return minY - 1;
    }
    
    private boolean open(int x, int y, int z) {
        return !local(x, y, z).canOcclude();
    }
    
    /** By position inside the square. Never null. */
    net.minecraft.world.level.block.state.BlockState local(int x, int y, int z) {
        if(x < 0 || z < 0 || x >= size || z >= size || y < minY || y >= maxY) return AIR;
        return States.of(blocks[((y - minY) * size + z) * size + x]);
    }

    /** The flags of {@link States} at a position inside the square. */
    int flags(int x, int y, int z) {
        if(x < 0 || z < 0 || x >= size || z >= size || y < minY || y >= maxY) return States.AIR;
        return States.flags(blocks[((y - minY) * size + z) * size + x]);
    }
    
    private void set(int x, int y, int z, net.minecraft.world.level.block.state.BlockState state) {
        x -= minX;
        z -= minZ;
        if(x < 0 || z < 0 || x >= size || z >= size || y < minY || y >= maxY) return;
        blocks[((y - minY) * size + z) * size + x] = States.id(state);
        if(tops != null && y > tops[x + z * size]) tops[x + z * size] = y;
    }
    
    void furniture(String id) {
        (PreviewPlatform.FEATURES.on ? plant.get().furniture : furniture).merge(id, 1, Integer::sum);
        count();
    }
    
    private void count() {
        String feature = PreviewPlatform.FEATURES.current();
        if(feature != null) plant.get().placed.computeIfAbsent(feature, name -> new int[1])[0]++;
    }
    
    private final class Part implements ProtoChunk {
        private final int x, z;
        
        private Part(int x, int z) {
            this.x = x;
            this.z = z;
        }
        
        @Override
        public void setBlock(int bx, int y, int bz, BlockState data, boolean physics) {
            set(x + bx, y, z + bz, game(data));
        }
        
        @Override
        public BlockState getBlock(int bx, int y, int bz) {
            return getBlockState(x + bx, y, z + bz);
        }
        
        @Override
        public int getMinHeight() {
            return minY;
        }
        
        @Override
        public int getMaxHeight() {
            return maxY;
        }
        
        @Override
        public void addPostgenCallback(int x, int z, PostgenCallback callback) {
        }
        
        @Override
        public Object getHandle() {
            return this;
        }
    }
    
    /** Remembers how far from its chunk a plant looks. */
    private void near(int x, int z) {
        if(!PreviewPlatform.FEATURES.on || x < minX || z < minZ || x >= minX + size || z >= minZ + size) return;
        Plant mine = plant.get();
        mine.reach = Math.max(mine.reach, Math.max(Math.abs((x >> 4) - mine.x), Math.abs((z >> 4) - mine.z)));
    }

    @Override
    public void setBlockState(int x, int y, int z, BlockState data, boolean physics) {
        near(x, z);
        set(x, y, z, game(data));
        count();
    }
    
    @Override
    public BlockState getBlockState(int x, int y, int z) {
        near(x, z);
        return BukkitBlockState.of(local(x - minX, y, z - minZ));
    }
    
    @Override
    public int getHeightAt(int x, int z) {
        near(x, z);
        int lx = x - minX, lz = z - minZ;
        if(lx < 0 || lz < 0 || lx >= size || lz >= size) return minY;
        for(int y = tops == null ? maxY - 1 : tops[lx + lz * size]; y >= minY; y--) if((flags(lx, y, lz) & States.AIR) == 0) return y;
        return minY;
    }
    
    @Override
    public int getHeightAt(int x, int z, com.dfsek.terra.api.world.HeightMap map) {
        return getHeightAt(x, z);
    }
    
    @Override
    public BlockEntity getBlockEntity(int x, int y, int z) {
        return null;
    }
    
    @Override
    public Entity spawnEntity(double x, double y, double z, EntityType type) {
        return null;
    }
    
    @Override
    public ItemFrame spawnItemFrame(double x, double y, double z, ItemStack item) {
        return null;
    }
    
    @Override
    public void lootTableVanilla(int x, int y, int z, String table) {
    }
    
    @Override
    public void addNaturalSpawn(String key, int x0, int y0, int z0, int x1, int y1, int z1) {
    }
    
    /** For the self test: which chunks exist now (null: all), and the parts left for later, by chunk. */
    java.util.function.LongPredicate reachable;
    final java.util.Map<Long, java.util.List<PostgenCallback>> later = new java.util.LinkedHashMap<>();
    
    @Override
    public boolean isAccessible(int x, int y, int z) {
        return reachable == null || reachable.test(((long) (x >> 4) << 32) ^ ((z >> 4) & 0xFFFFFFFFL));
    }
    
    @Override
    public void addPostgenCallback(int x, int z, PostgenCallback callback) {
        later.computeIfAbsent(((long) (x >> 4) << 32) ^ ((z >> 4) & 0xFFFFFFFFL), k -> new java.util.ArrayList<>()).add(callback);
    }
    
    /** The floor of show(), without a structure. */
    void floor(boolean slope) {
        for(int x = 0; x < size; x++) for(int z = 0; z < size; z++) {
            int top = 64;
            if(slope) {
                double down = (x - size / 2) * 0.34 + (z - size / 2) * 0.16;
                top = 64 - (int) Math.round(down + Math.sin(x * 0.35) * 0.8 + Math.cos(z * 0.3) * 0.8 + (down > 5 ? Math.min(5, (down - 5) * 0.7) : 0));
                if(Math.abs(x - size / 2) <= 1 && Math.abs(z - size / 2) <= 1) top = 64;
            }
            for(int y = Math.max(minY, top - 12); y <= top; y++) {
                set(minX + x, y, minZ + z, (y == top ? Blocks.GRASS_BLOCK : y > top - 4 ? Blocks.DIRT : Blocks.STONE).defaultBlockState());
            }
            for(int y = top + 1; slope && y <= 56; y++) set(minX + x, y, minZ + z, Blocks.WATER.defaultBlockState());
        }
    }
    
    
    
    @Override
    public int centerChunkX() {
        return plant.get().x;
    }
    
    @Override
    public int centerChunkZ() {
        return plant.get().z;
    }
    
    @Override
    public ServerWorld getWorld() {
        throw new UnsupportedOperationException("there is no server in the preview");
    }
    
    @Override
    public boolean isTerraWorld() {
        return true;
    }
    
    @Override
    public ChunkGenerator getGenerator() {
        return generator;
    }
    
    @Override
    public BiomeProvider getBiomeProvider() {
        return biomes;
    }
    
    @Override
    public ConfigPack getPack() {
        return pack;
    }
    
    @Override
    public long getSeed() {
        return seed;
    }
    
    @Override
    public int getMaxHeight() {
        return maxY;
    }
    
    @Override
    public int getMinHeight() {
        return minY;
    }
    
    @Override
    public Object getHandle() {
        return this;
    }
}
