/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import java.util.List;

import com.dfsek.terra.addons.noise.paralithic.noise.SeedContext;
import com.dfsek.terra.addons.noise.world.Staged.Stage;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.world.WritableWorld;
import com.dfsek.terra.api.world.landscape.Landscape;


/** A column of the world, for what to plant in it. It only looks at the blocks when an expression asks for them. */
final class PlantsContext extends SeedContext {
    private static final int MOST = 32, UNKNOWN = Integer.MIN_VALUE;

    static final PlaceFunction BLOCK = column("block", PlantsContext::block);
    static final PlaceFunction SPACE = column("space", PlantsContext::space);
    static final PlaceFunction TAKEN = column("taken", context -> context.free(context.ground() + 1) && !context.built() ? 0 : 1);

    private final Things things;
    private final Landscape landscape;
    private final WritableWorld world;
    private final int x, z, surface;
    private int ground = UNKNOWN, space = UNKNOWN;

    /** @param landscape what is built, or null where there is nothing near */
    PlantsContext(long seed, Things things, Landscape landscape, WritableWorld world, int x, int z, int surface) {
        super(seed);
        this.landscape = landscape;
        this.things = things;
        this.world = world;
        this.x = x;
        this.z = z;
        this.surface = surface;
    }

    private static PlaceFunction column(String name, java.util.function.ToDoubleFunction<PlantsContext> of) {
        return new PlaceFunction(name, Stage.BLOCKS, 0, List.of(), (context, args) -> of.applyAsDouble((PlantsContext) context));
    }

    /** Where the ground is now: a cave can have opened it. */
    private int ground() {
        if(ground == UNKNOWN) {
            int y = Math.min(surface, world.getMaxHeight() - 1);
            while(y > world.getMinHeight() && !world.getBlockState(x, y, z).isSolid()) y--;
            ground = y;
        }
        return ground;
    }

    /** On a site of the file, the land already belongs to what is built there. */
    private boolean built() {
        return landscape != null && landscape.isBuilt(world, x, ground() + 1, z, 1);
    }

    private boolean free(int y) {
        if(y >= world.getMaxHeight()) return true;
        BlockState state = world.getBlockState(x, y, z);
        return state.isAir() || state.isLiquid();
    }

    private double block() {
        return things.number(world.getBlockState(x, ground(), z));
    }

    private double space() {
        if(space == UNKNOWN) {
            int free = 0;
            while(free < MOST && free(ground() + 1 + free)) free++;
            space = free;
        }
        return space;
    }
}
