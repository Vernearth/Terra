/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.flora.flora.gen;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.block.state.properties.enums.Direction;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.api.util.Rotation;
import com.dfsek.terra.api.util.collection.*;
import com.dfsek.terra.api.util.vector.Vector3Int;
import com.dfsek.terra.api.world.WritableWorld;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.*;


public class TerraFlora implements Structure {
    private final List<ProbabilityCollection<BlockState>> layers;
    private final boolean physics;
    private final boolean ceiling;

    private final MaterialSet testRotation;

    private final NoiseSampler distribution;

    private final String id;

    public TerraFlora(List<BlockLayer> layers, boolean physics, boolean ceiling,
                      MaterialSet testRotation,
                      NoiseSampler distribution, String id) {
        this.physics = physics;
        this.testRotation = testRotation;
        this.ceiling = ceiling;
        this.distribution = distribution;
        this.id = id;

        this.layers = new ObjectArrayList<>();
        layers.forEach(layer -> {
            for(int i = 0; i < layer.layers(); i++) {
                this.layers.add(layer.blocks());
            }
        });
    }

    private void test(EnumSet<Direction> faces, Direction f, Vector3Int b, WritableWorld world) {
        if(testRotation.contains(
            world.getBlockState(b.getX() + f.getModX(), b.getY() + f.getModY(), b.getZ() + f.getModZ()).getBlockType()))
            faces.add(f);
    }

    private ProbabilityCollection<BlockState> getStateCollection(int layer) {
        return layers.get(Math.max(Math.min(layer, layers.size() - 1), 0));
    }

    private EnumSet<Direction> getFaces(Vector3Int b, WritableWorld world) {
        EnumSet<Direction> faces = EnumSet.noneOf(Direction.class);
        test(faces, Direction.NORTH, b, world);
        test(faces, Direction.SOUTH, b, world);
        test(faces, Direction.EAST, b, world);
        test(faces, Direction.WEST, b, world);
        return faces;
    }

    @Override
    public boolean generate(Vector3Int pos, WritableWorld world, Random random, Rotation rotation) {
        boolean doRotation = testRotation.size() > 0;
        int size = layers.size();
        int c = ceiling ? -1 : 1;

        EnumSet<Direction> faces = doRotation ? getFaces(pos.mutable().add(0, c, 0).immutable(), world) : EnumSet.noneOf(
            Direction.class);
        if(doRotation && faces.size() == 0) return false; // Don't plant if no faces are valid.

        for(int i = 0; Math.abs(i) < size; i += c) { // Down if ceiling, up if floor
            int lvl = (Math.abs(i));
            BlockState data = getStateCollection((ceiling ? lvl : size - lvl - 1)).get(distribution, pos.getX(), pos.getY(),
                pos.getZ(), world.getSeed());
            if(doRotation) {
                Direction oneFace = new ObjectArrayList<>(faces).get(
                    new Random(pos.getX() ^ pos.getZ()).nextInt(faces.size())); // Get random face.
            }
            world.setBlockState(pos.mutable().add(0, i + c, 0).immutable(), data, physics);
        }
        return true;
    }
}
