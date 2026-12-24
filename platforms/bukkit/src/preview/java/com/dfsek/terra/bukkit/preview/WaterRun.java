package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.world.landscape.Landscape;
import com.dfsek.terra.api.world.landscape.Relief;
import com.dfsek.terra.bukkit.listeners.RiverRules;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;


/**
 * Lets the water of the rivers in layers run with the rules of the game and of {@link RiverRules}, as when every block of it is touched at
 * once, and counts what is different when it rests. Then it does the same with holes in the surface, that have to close.
 */
final class WaterRun {
    private static final int[][] SIDES = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };
    private static final int DRY = -1, ROCK = -2, NONE = -9, MOST = 4_000_000;

    private final PreviewWorld world;
    private final RiverRules rules;
    private final boolean guarded;
    /** What is different from the world. */
    private final Long2IntOpenHashMap changed = new Long2IntOpenHashMap();
    private final LongArrayFIFOQueue todo = new LongArrayFIFOQueue();
    private String first;

    private WaterRun(PreviewWorld world, RiverRules rules, boolean guarded) {
        this.world = world;
        this.rules = rules;
        this.guarded = guarded;
        changed.defaultReturnValue(NONE);
    }

    /** What the check found, or null when the pack has no river in layers. */
    static String check(PreviewWorld world) {
        var context = world.getPack().getContext();
        if(!context.has(Landscape.class)) return null;
        Relief relief = context.get(Landscape.class).relief();
        if(relief == null) return null;
        // The rules ask for the same columns again and again
        int wide = world.size + 4;
        int[] known = new int[wide * wide];
        IntStream.range(0, wide * wide).parallel().forEach(i -> known[i] = relief.layers(world.getSeed(), world.minX - 2 + i % wide, world.minZ - 2 + i / wide));
        long rivers = 0;
        for(int x = 0; x < world.size; x++) for(int z = 0; z < world.size; z++) if(known[(z + 2) * wide + x + 2] != Relief.DRY) rivers++;
        if(rivers == 0) return null;
        RiverRules rules = new RiverRules(new Relief() {
            @Override
            public int[] surfaces(long seed, int chunkX, int chunkZ) {
                return relief.surfaces(seed, chunkX, chunkZ);
            }

            @Override
            public int[] waters(long seed, int chunkX, int chunkZ, int[] surfaces) {
                return relief.waters(seed, chunkX, chunkZ, surfaces);
            }

            @Override
            public int layers(long seed, int x, int z) {
                int lx = x - world.minX + 2, lz = z - world.minZ + 2;
                return lx < 0 || lz < 0 || lx >= wide || lz >= wide ? relief.layers(seed, x, z) : known[lz * wide + lx];
            }
        }, world.getSeed());
        WaterRun held = new WaterRun(world, rules, true), free = new WaterRun(world, rules, false), holes = new WaterRun(world, rules, true);
        var first = CompletableFuture.supplyAsync(() -> held.run(false));
        var second = CompletableFuture.supplyAsync(() -> free.run(false));
        int open = holes.run(true), moved = first.join(), without = second.join();
        return (moved == 0 && open == 0 ? "OK " : "") + rivers + " columns; " + moved + " blocks changed when all of it ran" + (moved == 0 ? "" : ", the first at " + held.first) + "; " + open +
               " of the holes in it did not close" + (open == 0 ? "" : ", the first at " + holes.first) + "; without the plugin " + without + " would change";
    }

    private long key(int x, int y, int z) {
        return ((long) (y - world.minY) * world.size + z) * world.size + x;
    }

    /** From 0 to 15 for water, DRY where water can go in, ROCK. */
    private int at(int x, int y, int z) {
        int now = changed.get(key(x, y, z));
        if(now != NONE) return now;
        BlockState state = world.local(x, y, z);
        if(state.getFluidState().is(FluidTags.WATER)) return state.is(Blocks.WATER) ? state.getValue(LiquidBlock.LEVEL) : 0;
        return state.isAir() || state.canBeReplaced() ? DRY : ROCK;
    }

    private void set(int x, int y, int z, int level) {
        if(first == null) first = (world.minX + x) + " " + y + " " + (world.minZ + z) + " from " + at(x, y, z) + " to " + level;
        changed.put(key(x, y, z), level);
        touch(x, y, z);
        touch(x, y + 1, z);
        touch(x, y - 1, z);
        for(int[] side : SIDES) touch(x + side[0], y, z + side[1]);
    }

    private void touch(int x, int y, int z) {
        if(x > 1 && z > 1 && x < world.size - 2 && z < world.size - 2 && y > world.minY + 1 && y < world.maxY - 2) todo.enqueue(key(x, y, z));
    }

    private int run(boolean holes) {
        List<int[]> made = new ArrayList<>();
        for(int x = 3; x < world.size - 3; x++) for(int z = 3; z < world.size - 3; z++) {
            for(int y = world.maxY - 3; y > 50; y--) {
                if(rules.surface(world.minX + x, y, world.minZ + z) == RiverRules.FREE) continue;
                if(holes) {
                    if(x % 5 == 0 && z % 5 == 0 && at(x, y, z) >= 0) {
                        set(x, y, z, DRY);
                        made.add(new int[]{ x, y, z });
                    }
                } else for(int up = -2; up <= 12; up++) touch(x, y + up, z);
                break;
            }
        }
        if(holes) first = null;
        settle();
        // RiverWater fills what is still open a moment after it was broken
        for(int[] hole : made) if(at(hole[0], hole[1], hole[2]) == DRY) set(hole[0], hole[1], hole[2], rules.surface(world.minX + hole[0], hole[1], world.minZ + hole[2]));
        settle();
        int different = 0;
        for(var change : changed.long2IntEntrySet()) {
            long key = change.getLongKey();
            int x = (int) (key % world.size), z = (int) (key / world.size % world.size), y = (int) (key / world.size / world.size) + world.minY;
            BlockState state = world.local(x, y, z);
            int before = state.is(Blocks.WATER) ? state.getValue(LiquidBlock.LEVEL) : state.getFluidState().is(FluidTags.WATER) ? 0 : DRY;
            // Where a plant stood in the surface there is only water now
            if(before != change.getIntValue() && !(holes && change.getIntValue() == rules.surface(world.minX + x, y, world.minZ + z))) {
                if(different++ == 0) first = (world.minX + x) + " " + y + " " + (world.minZ + z) + " from " + before + " to " + change.getIntValue();
            }
        }
        return different;
    }

    private void settle() {
        int steps = 0;
        for(; !todo.isEmpty() && steps < MOST; steps++) {
            long key = todo.dequeueLong();
            tick((int) (key % world.size), (int) (key / world.size / world.size) + world.minY, (int) (key / world.size % world.size));
        }
    }

    private static int amount(int level) {
        return level < 0 ? 0 : level == 0 || level >= 8 ? 8 : 8 - level;
    }

    /** FlowingFluid.tick */
    private void tick(int x, int y, int z) {
        int level = at(x, y, z);
        if(level < 0) return;
        int wx = world.minX + x, wz = world.minZ + z;
        if(level != 0) {
            int next = next(x, y, z);
            if(next != level) {
                int change = guarded ? rules.change(wx, y, wz, level) : RiverRules.FREE;
                if(change == RiverRules.KEEP) next = level;
                else if(change != RiverRules.FREE) next = change;
                if(next != level) set(x, y, z, next);
                level = next;
            }
        }
        if(level < 0) return;
        int below = at(x, y - 1, z);
        if(below == DRY) {
            flow(x, y, z, x, y - 1, z, 8);
            int sources = 0;
            for(int[] side : SIDES) if(at(x + side[0], y, z + side[1]) == 0) sources++;
            if(sources < 3) return;
        } else if(level != 0 && below >= 0) return;
        int amount = level >= 8 ? 7 : amount(level) - 1;
        if(amount > 0) for(int[] side : SIDES) if(at(x + side[0], y, z + side[1]) == DRY) flow(x, y, z, x + side[0], y, z + side[1], 8 - amount);
    }

    private void flow(int fx, int fy, int fz, int x, int y, int z, int level) {
        int wx = world.minX + x, wz = world.minZ + z;
        if(guarded && !rules.flows(world.minX + fx, fy, world.minZ + fz, wx, y, wz)) {
            level = rules.surface(wx, y, wz);
            if(level == RiverRules.FREE) return;
        }
        set(x, y, z, level);
    }

    /** FlowingFluid.getNewLiquid */
    private int next(int x, int y, int z) {
        int most = 0, sources = 0;
        for(int[] side : SIDES) {
            int near = at(x + side[0], y, z + side[1]);
            if(near == 0) sources++;
            most = Math.max(most, amount(near));
        }
        int below = at(x, y - 1, z);
        if(sources >= 2 && (below == ROCK || below == 0)) return 0;
        if(at(x, y + 1, z) >= 0) return 8;
        return most - 1 <= 0 ? DRY : 8 - (most - 1);
    }
}
