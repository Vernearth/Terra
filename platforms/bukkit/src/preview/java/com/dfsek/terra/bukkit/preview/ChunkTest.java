package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.bukkit.generator.BukkitProtoChunk;
import com.dfsek.terra.bukkit.world.RegionColumn;
import com.dfsek.terra.bukkit.world.block.data.BukkitBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.bukkit.World;
import org.bukkit.craftbukkit.generator.CraftChunkData;
import org.bukkit.generator.ChunkGenerator;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Random;


/** Writes the same blocks in a chunk of the game as the server does and in the short way of the generator: both must end the same. */
final class ChunkTest {
    private static final int MIN = -64, HEIGHT = 384;
    
    private ChunkTest() {
    }
    
    /** What is wrong, or null. */
    static String run() {
        BlockState[] kinds = { Blocks.STONE.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState(), Blocks.AIR.defaultBlockState(),
            Blocks.CAVE_AIR.defaultBlockState(), Blocks.CHEST.defaultBlockState(), Blocks.SHORT_GRASS.defaultBlockState(), Blocks.LAVA.defaultBlockState(),
            Blocks.GLASS.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState() };
        for(int test = 0; test < 40; test++) {
            ProtoChunk one = chunk(), other = chunk();
            var fast = new BukkitProtoChunk(data(one));
            var slow = new BukkitProtoChunk(hidden(data(other))); // it does not know this one: every block goes the long way
            Random random = new Random(test);
            int blocks = test < 20 ? 30 : 60000, top = 20 + random.nextInt(HEIGHT - 20);
            for(int i = 0; i < blocks; i++) {
                int x = random.nextInt(16), y = MIN + random.nextInt(top), z = random.nextInt(16);
                var state = BukkitBlockState.newInstance(kinds[random.nextInt(kinds.length)].asBlockData());
                fast.setBlock(x, y, z, state);
                slow.setBlock(x, y, z, state);
            }
            fast.finish();
            String wrong = compare(one, other);
            if(wrong != null) return "test " + test + ": " + wrong;
        }
        return null;
    }
    
    /** Milliseconds to write a chunk of stone up to the sea from the top, and to read all of it once: first as the server does, then ours. */
    static String times() {
        double[] best = { 1e9, 1e9, 1e9, 1e9 };
        var kinds = new java.util.ArrayList<com.dfsek.terra.api.block.state.BlockState>();
        for(Block block : new Block[]{ Blocks.STONE, Blocks.ANDESITE, Blocks.DIRT, Blocks.TUFF }) kinds.add(BukkitBlockState.newInstance(block.defaultBlockState().asBlockData()));
        int found = 0;
        for(int round = 0; round < 60; round++) {
            for(int way = 0; way < 2; way++) {
                ProtoChunk chunk = chunk();
                var data = data(chunk);
                var writer = new BukkitProtoChunk(data);
                long start = System.nanoTime();
                for(int x = 0; x < 16; x++) for(int z = 0; z < 16; z++) for(int y = 80; y >= MIN; y--) {
                    if(way == 0) data.setBlock(x, y, z, (org.bukkit.block.data.BlockData) kinds.get(y >> 1 & 3).getHandle());
                    else writer.setBlock(x, y, z, kinds.get(y >> 1 & 3));
                }
                if(way == 1) writer.finish();
                best[way] = Math.min(best[way], (System.nanoTime() - start) / 1e6);
                start = System.nanoTime();
                for(int x = 0; x < 16; x++) for(int z = 0; z < 16; z++) {
                    var column = new RegionColumn(null, chunk, x, z);
                    int top = way == 0 ? MIN + HEIGHT : column.getTop();
                    for(int y = MIN; y < top; y++) {
                        var state = way == 0 ? BukkitBlockState.of(chunk.getBlockState(new BlockPos(x, y, z))) : column.getBlock(y);
                        if(state.isAir()) found++;
                    }
                }
                best[2 + way] = Math.min(best[2 + way], (System.nanoTime() - start) / 1e6);
            }
        }
        return "Writing a chunk: %.2f ms instead of %.2f; reading its columns: %.2f instead of %.2f".formatted(best[1], best[0], best[3], best[2]) + (found == 0 ? "?" : "");
    }
    
    private static String compare(ProtoChunk one, ProtoChunk other) {
        for(int x = 0; x < 16; x++) {
            for(int z = 0; z < 16; z++) {
                var column = new RegionColumn(null, one, x, z);
                for(int y = MIN; y < MIN + HEIGHT; y++) {
                    BlockState is = one.getBlockState(new BlockPos(x, y, z)), should = other.getBlockState(new BlockPos(x, y, z));
                    if(is != should) return is + " instead of " + should + " at " + x + " " + y + " " + z;
                    var read = ((org.bukkit.craftbukkit.block.data.CraftBlockData) ((BukkitBlockState) column.getBlock(y)).getHandle()).getState();
                    if(read != should) return "a column reads " + read + " instead of " + should;
                    if(y >= column.getTop() && !should.isAir()) return should + " above the top of a column";
                }
            }
        }
        for(int i = 0; i < one.getSections().length; i++) if(one.getSection(i).hasOnlyAir() != other.getSection(i).hasOnlyAir()) return "section " + i + " is empty in one";
        for(var type : ChunkStatus.BIOMES.heightmapsAfter()) {
            if(!Arrays.equals(one.getOrCreateHeightmapUnprimed(type).getRawData(), other.getOrCreateHeightmapUnprimed(type).getRawData())) return "the height map " + type + " differs";
        }
        if(!one.getBlockEntities().keySet().equals(other.getBlockEntities().keySet())) return "block entities differ: " + one.getBlockEntities().size() + " and " + other.getBlockEntities().size();
        return null;
    }
    
    private static ProtoChunk chunk() {
        var chunk = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(MIN, HEIGHT), PalettedContainerFactory.create(Game.access), null);
        chunk.setPersistedStatus(ChunkStatus.BIOMES);
        return chunk;
    }
    
    private static ChunkGenerator.ChunkData data(ProtoChunk chunk) {
        World world = (World) Proxy.newProxyInstance(ChunkTest.class.getClassLoader(), new Class[]{ World.class },
            (proxy, method, args) -> method.getName().equals("getMinHeight") ? MIN : MIN + HEIGHT);
        return new CraftChunkData(world, chunk);
    }
    
    private static ChunkGenerator.ChunkData hidden(ChunkGenerator.ChunkData data) {
        return (ChunkGenerator.ChunkData) Proxy.newProxyInstance(ChunkTest.class.getClassLoader(), new Class[]{ ChunkGenerator.ChunkData.class }, (proxy, method, args) -> {
            try {
                return method.invoke(data, args);
            } catch(InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }
}
