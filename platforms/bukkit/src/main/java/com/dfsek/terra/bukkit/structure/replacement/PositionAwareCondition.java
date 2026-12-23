package com.dfsek.terra.bukkit.structure.replacement;

import com.dfsek.terra.api.block.*;
import com.dfsek.terra.api.block.state.BlockState;

/**
 * Extension of Condition that includes position information for more powerful block matching.
 */
@FunctionalInterface
public interface PositionAwareCondition extends Condition {
  
  /**
   * Tests the condition with both block state and position information.
   *
   * @param state The block state to test
   * @return true if the condition is met, false otherwise
   */
  boolean test(BlockState state, int posX, int posY, int posZ, int originX, int originY, int originZ);
  
  /**
   * Default implementation for backward compatibility with existing Condition interface.
   */
  @Override
  default boolean test(BlockState state) {
    return test(state, 0, 0, 0, 0, 0, 0);
  }
  
  static PositionAwareCondition isAir() {
    return (state, posX, posY, posZ, originX, originY, originZ) -> state.isAir();
  }
  
  static PositionAwareCondition isSolid() {
    return (state, posX, posY, posZ, originX, originY, originZ) -> state.isSolid();
  }
  
  static PositionAwareCondition isLiquid() {
    return (state, posX, posY, posZ, originX, originY, originZ) -> state.isLiquid();
  }
  
  static PositionAwareCondition isWater() {
    return (state, posX, posY, posZ, originX, originY, originZ) -> state.isWater();
  }
  
  static PositionAwareCondition isLava() {
    return (state, posX, posY, posZ, originX, originY, originZ) -> state.isLava();
  }
  
  static PositionAwareCondition isTagged(Tag tag) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> tag.isTagged(state);
  }
  
  static PositionAwareCondition is(BlockType type) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> state.is(type);
  }
  
  static PositionAwareCondition and(PositionAwareCondition... conditions) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> {
      for (PositionAwareCondition condition : conditions) {
        if (!condition.test(state, posX, posY, posZ, originX, originY, originZ)) return false;
      }
      return true;
    };
  }
  
  static PositionAwareCondition or(PositionAwareCondition... conditions) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> {
      for (PositionAwareCondition condition : conditions) {
        if (condition.test(state, posX, posY, posZ, originX, originY, originZ)) return true;
      }
      return false;
    };
  }
  
  static PositionAwareCondition not(PositionAwareCondition condition) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> !condition.test(state, posX, posY, posZ, originX, originY, originZ);
  }
  
  static PositionAwareCondition always() {
    return (state, posX, posY, posZ, originX, originY, originZ) -> true;
  }
  
  static PositionAwareCondition never() {
    return (state, posX, posY, posZ, originX, originY, originZ) -> false;
  }
  
  static PositionAwareCondition heightEquals(int y) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> posY == y;
  }
  
  static PositionAwareCondition heightGreaterThan(int y) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> posY > y;
  }
  
  static PositionAwareCondition heightLessThan(int y) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> posY < y;
  }
  
  static PositionAwareCondition heightRange(int minY, int maxY) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> posY >= minY && posY <= maxY;
  }
  
  static PositionAwareCondition originHeightEquals(int y) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> originY == y;
  }
  
  static PositionAwareCondition originHeightGreaterThan(int y) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> originY > y;
  }
  
  static PositionAwareCondition originHeightLessThan(int y) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> originY < y;
  }
  
  static PositionAwareCondition originHeightRange(int minY, int maxY) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> originY >= minY && originY <= maxY;
  }
  
  static PositionAwareCondition every(int every) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> posX % every == 0 && posY % every == 0 && posZ % every == 0;
  }
  
  static PositionAwareCondition everyY(int every) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> originY % every == 0;
  }
  
  static PositionAwareCondition everyX(int every) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> originX % every == 0;
  }
  
  static PositionAwareCondition everyZ(int every) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> originZ % every == 0;
  }
  
  static PositionAwareCondition withinDistance(double maxDistance) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> distanceSquared(posX, posY, posZ, originX, originY, originZ) <= (maxDistance * maxDistance);
  }
  
  static PositionAwareCondition outsideDistance(double minDistance) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> distanceSquared(posX, posY, posZ, originX, originY, originZ) >= (minDistance * minDistance);
  }
  
  static PositionAwareCondition inRegion(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> {
      int x = posX - originX;
      int y = posY - originY;
      int z = posZ - originZ;
      return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    };
  }
 
  static PositionAwareCondition inLayer(int layerY) {
    return (state, posX, posY, posZ, originX, originY, originZ) -> posY - originY == layerY;
  }
  
  public static double distanceSquared(int posX, int posY, int posZ, int originX, int originY, int originZ) {
    return Math.pow(posX - originX, 2) + Math.pow(posY - originY, 2) + Math.pow(posZ - originZ, 2);
  }
}
