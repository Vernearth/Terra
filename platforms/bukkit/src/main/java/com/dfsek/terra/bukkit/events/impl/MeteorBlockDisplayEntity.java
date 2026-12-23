// NMS class for a custom meteor entity using BlockDisplay
// Target: Paper 1.21.4
// Package names may require adjustment depending on mappings (Mojang/Yarn)

package com.dfsek.terra.bukkit.events.impl;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.api.util.Rotation;
import com.dfsek.terra.bukkit.generator.BukkitChunkGeneratorWrapper;
import com.dfsek.terra.bukkit.world.BukkitAdapter;
import com.mojang.math.Transformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display.BlockDisplay;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.*;

import java.lang.Math;
import java.util.Random;

/**
 * Meteor entity implemented using BlockDisplay.
 */
public class MeteorBlockDisplayEntity extends BlockDisplay {
  
  private static final float SCALE = 3.5f;
  private static final float ROTATION_SPEED = 0.3f;
  private static final double GRAVITY = -0.5;
  private static final double TERMINAL_VELOCITY = -2.0;
  
  private float rotation = 0.0f;
  
  public MeteorBlockDisplayEntity(ServerLevel level) {
    super(net.minecraft.world.entity.EntityTypes.BLOCK_DISPLAY, level);
    BlockState state = Blocks.MAGMA_BLOCK.defaultBlockState();
    this.setBlockState(state);
    this.setTransformation(this.createTransformation());
    this.noPhysics = true;
  }
  
  /**
   * Initial transform: scale + identity rotation.
   */
  private Transformation createTransformation() {
    return new Transformation(new Vector3f(0, 0, 0), new Quaternionf(), new Vector3f(SCALE, SCALE, SCALE), new Quaternionf());
  }
  
  @Override
  public void tick() {
    super.tick();
    
    if (tickCount > 600) {
      remove(RemovalReason.DISCARDED);
      return;
    }
    
    Vec3 velocity = this.getDeltaMovement();
    
    double newY = Math.max(velocity.y + GRAVITY, TERMINAL_VELOCITY);
    this.setDeltaMovement(velocity.x, newY, velocity.z);
    this.moveTowardsClosestSpace(this.getX() + velocity.x, this.getY() + newY, this.getZ() + velocity.z);
    
    applyRotation();
    
    if (tickCount % 4 == 0) {
      if (!this.getBlockStateOn().isAir()) {
        onImpact();
        this.discard();
      }
    }
  }
  
  /**
   * Applies continuous rotation so the meteor spins while falling.
   */
  private void applyRotation() {
    rotation += ROTATION_SPEED;
    Quaternionf spin = new Quaternionf(new AxisAngle4f(rotation, 1.0f, 1.0f, 0.5f));
    var old = createTransformation(entityData);
    this.setTransformation(new Transformation(old.translation(), spin, old.scale(), old.rightRotation()));
  }
  
  /**
   * Called when the meteor hits the ground.
   * This is where terrain corruption / tail structure will be generated.
   */
  private void onImpact() {
    var pack = getPack();
    if (pack == null) {
      throw new IllegalArgumentException("World does not have a config pack");
    }
    
    var registry = pack.getRegistry(Structure.class);
    if (registry == null) {
      throw new IllegalArgumentException("World does not have a structure registry");
    }
    
    var structure = registry.getByID("PILLAGER_HOUSE").orElse(null);
    if (structure == null) {
      throw new IllegalArgumentException("World does not have a pillager house structure");
    }
    
    structure.generate(getBlockX(), getBlockY(), getBlockZ(), BukkitAdapter.adapt(level().getWorld()), new Random(random.nextLong()), Rotation.NONE, getBlockX() << 4, getBlockZ() << 4);
  }
  
  /**
   * Returns the config pack for the world this meteor is in.
   */
  public ConfigPack getPack() {
    var generator = level().generator;
    if (generator instanceof BukkitChunkGeneratorWrapper wrapper) {
      return wrapper.getPack();
    }
    return null;
  }
}
