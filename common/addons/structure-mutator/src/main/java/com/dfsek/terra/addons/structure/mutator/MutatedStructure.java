package com.dfsek.terra.addons.structure.mutator;

import com.dfsek.terra.api.registry.key.*;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.api.util.Rotation;
import com.dfsek.terra.api.util.vector.Vector3Int;
import com.dfsek.terra.api.world.WritableWorld;
import com.dfsek.terra.api.world.util.*;
import org.jetbrains.annotations.NotNull;

import java.util.Random;


public class MutatedStructure implements Structure, Keyed<MutatedStructure> {
  private final RegistryKey key;
  private final Structure base;
  private final ReadInterceptor readInterceptor;
  private final WriteInterceptor writeInterceptor;
  
  public MutatedStructure(RegistryKey key, Structure base,
                          ReadInterceptor readInterceptor, WriteInterceptor writeInterceptor) {
    this.key = key;
    this.base = base;
    this.readInterceptor = readInterceptor;
    this.writeInterceptor = writeInterceptor;
  }
  
  @Override
  public RegistryKey getRegistryKey() {
    return key;
  }
  
  @Override
  public boolean generate(int posX, int posY, int posZ, @NotNull WritableWorld world, @NotNull Random random, @NotNull Rotation rotation, int chunkX, int chunkZ) {
    return base.generate(posX, posY, posZ,
      world
        .buffer()
        .read(readInterceptor)
        .write(writeInterceptor)
        .build(),
      random, rotation, chunkX, chunkZ);
  }
  
  @Override
  public boolean generate(Vector3Int pos, WritableWorld world, Random random, Rotation rotation) {
    return base.generate(pos,
      world
        .buffer()
        .read(readInterceptor)
        .write(writeInterceptor)
        .build(),
      random, rotation);
  }
}
