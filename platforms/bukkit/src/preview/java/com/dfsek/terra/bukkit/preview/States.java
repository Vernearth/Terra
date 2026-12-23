package com.dfsek.terra.bukkit.preview;

import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;


/** What the preview asks about blocks, by number: a table is much faster than the block itself when it is asked millions of times. */
final class States {
    static final int AIR = 1, OCCLUDES = 2, LEAVES = 4, WATER = 8, FLUID = 16, LOG = 32, SOME = 64;
    /** What light and sight don't go through. */
    static final int HIDES = OCCLUDES | LEAVES;

    private static final BlockState[] ALL = new BlockState[Block.BLOCK_STATE_REGISTRY.size()];
    private static final byte[] FLAGS = new byte[ALL.length];
    private static final float[] TOPS = new float[ALL.length];

    static {
        if(ALL.length > Character.MAX_VALUE) throw new IllegalStateException("too many blocks for two bytes: " + ALL.length);
        for(int i = 0; i < ALL.length; i++) {
            BlockState state = ALL[i] = Block.BLOCK_STATE_REGISTRY.byId(i);
            var fluid = state.getFluidState();
            TOPS[i] = fluid.isEmpty() ? 0 : fluid.getOwnHeight();
            FLAGS[i] = (byte) ((state.isAir() ? AIR : SOME) | (state.canOcclude() ? OCCLUDES : 0) | (state.is(BlockTags.LEAVES) ? LEAVES : 0)
                | (fluid.is(FluidTags.WATER) ? WATER : 0) | (fluid.isEmpty() ? 0 : FLUID) | (state.is(BlockTags.LOGS) ? LOG : 0));
        }
        if(FLAGS[0] != AIR) throw new IllegalStateException("the block number 0 is not air");
    }

    private States() {
    }

    static int count() {
        return ALL.length;
    }

    static BlockState of(char id) {
        return ALL[id];
    }

    static char id(BlockState state) {
        return (char) Block.BLOCK_STATE_REGISTRY.getId(state);
    }

    /** How high the water in a block stands, from 0 to 1, when there is none above it. */
    static float waterTop(char id) {
        return TOPS[id];
    }

    static int flags(char id) {
        return FLAGS[id];
    }
}
