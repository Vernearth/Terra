package com.dfsek.terra.bukkit.structure.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.generator.CraftLimitedRegion;

import java.util.Random;

import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.api.util.Rotation;
import com.dfsek.terra.api.util.vector.Vector3Int;
import com.dfsek.terra.api.world.WritableWorld;


/** Places a feature of the game. It checks the ground itself, so it may place nothing (a tree on stone, for example). */
public record VanillaFeature(Identifier feature, int offset) implements Structure {
    @Override
    public boolean generate(Vector3Int pos, WritableWorld world, Random random, Rotation rotation) {
        WorldGenLevel level = switch (world.getHandle()) {
            case CraftLimitedRegion region -> region.getHandle();
            case CraftWorld loaded -> loaded.getHandle();
            case null, default -> null;
        };
        if (level == null) return false;
        
        // Looked up on every use: a data pack reload replaces the registry contents.
        var holder = level.registryAccess().lookupOrThrow(Registries.FEATURE).get(feature).orElse(null);
        if (holder == null) return false;
        return holder.value().place(level, level.getLevel().getChunkSource().getGenerator(), RandomSource.create(random.nextLong()),
            new BlockPos(pos.getX(), pos.getY() + offset, pos.getZ()));
    }
}
