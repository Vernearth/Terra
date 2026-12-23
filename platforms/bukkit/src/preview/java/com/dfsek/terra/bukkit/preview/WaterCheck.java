package com.dfsek.terra.bukkit.preview;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.TreeMap;


/**
 * The rules of flowing water of the game, on a world of the preview: which water would move the first time a block next to it changes.
 * Nothing should. The layers of a river are held by RiverWater of the plugin: what counts there is that no step is higher than a block.
 */
final class WaterCheck {
    private static final int[][] SIDES = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };

    private final PreviewWorld world;
    private final Map<String, Integer> wrong = new TreeMap<>();
    private int water, falls;
    private String first = "";
    /** The first wrong place, in the order x, z, y. */
    private int[] at;

    private WaterCheck(PreviewWorld world) {
        this.world = world;
    }

    /** What moves, or null. The sea and lakes at its level are only counted when they touch other water. */
    static String check(PreviewWorld world) {
        var check = new WaterCheck(world);
        WaterCheck[] rows = new WaterCheck[world.size];
        java.util.stream.IntStream.range(1, world.size - 1).parallel().forEach(z -> {
            var row = rows[z] = new WaterCheck(world);
            for(int y = 55; y < world.maxY - 1; y++) {
                int from = ((y - world.minY) * world.size + z) * world.size;
                for(int x = 1; x < world.size - 1; x++) if((States.flags(world.blocks[from + x]) & States.WATER) != 0) row.look(x, y, z);
            }
        });
        for(var row : rows) {
            if(row == null) continue;
            row.wrong.forEach((what, count) -> check.wrong.merge(what, count, Integer::sum));
            check.water += row.water;
            check.falls += row.falls;
            if(row.at != null && (check.at == null || java.util.Arrays.compare(row.at, check.at) < 0)) check.at = row.at;
        }
        if(check.at != null) check.first = (world.minX + check.at[0]) + " " + check.at[2] + " " + (world.minZ + check.at[1]) + check.around(check.at[0], check.at[2], check.at[1]);
        String result = check.wrong.isEmpty() ? null : check.wrong + ", the first at " + check.first;
        return (result == null ? "OK " : "") + (result == null ? check.water + " blocks of water, " + check.falls + " of them falling" : result);
    }

    private boolean wet(BlockState state) {
        return state.getFluidState().is(FluidTags.WATER);
    }

    /** Water can go in: air, and what it washes away. */
    private boolean open(BlockState state) {
        return state.isAir() || !wet(state) && state.canBeReplaced();
    }

    private int level(BlockState state) {
        return state.hasProperty(LiquidBlock.LEVEL) ? state.getValue(LiquidBlock.LEVEL) : 0;
    }

    private void wrong(String what, int x, int y, int z) {
        wrong.merge(what, 1, Integer::sum);
        int[] here = { x, z, y };
        if(at == null || java.util.Arrays.compare(here, at) < 0) at = here;
    }

    /** The columns next to a place, from 3 blocks above to 5 below, for whoever has to find out why. */
    private String around(int x, int y, int z) {
        StringBuilder text = new StringBuilder();
        for(int[] side : new int[][]{ { 0, 0 }, { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
            text.append(" [");
            for(int up = 3; up >= -5; up--) {
                BlockState state = world.local(x + side[0], y + up, z + side[1]);
                text.append(wet(state) ? "w" + level(state) : state.isAir() ? "-" : "#").append(up > -5 ? " " : "]");
            }
        }
        return text + " over " + world.local(x, y - 1, z) + " and " + world.local(x, y - 2, z) + " in " + world.getBiomeProvider().getBiome(world.minX + x, y, world.minZ + z, world.getSeed()).getID();
    }

    private void look(int x, int y, int z) {
        BlockState state = world.local(x, y, z);
        if(!wet(state)) return;
        water++;
        int level = level(state);
        BlockState below = world.local(x, y - 1, z);
        if(level == 0) {
            if(open(below)) wrong("still water over air", x, y, z);
            else if(!wet(below) || level(below) == 0) sides("still water next to air", x, y, z);
            return;
        }
        falls++;
        boolean above = wet(world.local(x, y + 1, z));
        if(level >= 8 && !above) wrong("falling water with nothing above", x, y, z);
        if(level < 8 && above) wrong("flowing water under water", x, y, z);
        if(open(below)) wrong("water over air", x, y, z);
        else if(!wet(below)) sides("flowing water next to air", x, y, z);
    }

    private void sides(String what, int x, int y, int z) {
        for(int[] side : SIDES) {
            // One block lower the river goes on
            if(open(world.local(x + side[0], y, z + side[1])) && !wet(world.local(x + side[0], y - 1, z + side[1]))) {
                wrong(what, x, y, z);
                return;
            }
        }
    }
}
