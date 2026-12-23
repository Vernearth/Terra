/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.handle;

import com.dfsek.terra.api.block.Tag;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.entity.EntityType;
import org.jetbrains.annotations.*;


/**
 * Interface to be implemented for world manipulation.
 */
public interface WorldHandle {
    @NotNull
    @Contract("_ -> new")
    BlockState createBlockState(@NotNull String data);
    
    @NotNull
    @Contract("_ -> new")
    Tag createTag(@NotNull String data);

    @NotNull
    @Contract(pure = true)
    BlockState air();

    @NotNull
    EntityType getEntity(@NotNull String id);

    /** The block written like this, or null when there is none, without a word about it. */
    default BlockState findBlockState(@NotNull String data) {
        BlockState state = createBlockState(data);
        return state.isAir() && !data.contains("air") ? null : state;
    }

    /** The names of all the blocks, without the namespace of the game. */
    default java.util.Collection<String> blockNames() {
        return java.util.List.of();
    }
}
