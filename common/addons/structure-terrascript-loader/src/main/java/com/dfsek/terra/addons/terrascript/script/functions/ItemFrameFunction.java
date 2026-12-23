/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.terrascript.script.functions;

import com.dfsek.terra.addons.terrascript.parser.lang.*;
import com.dfsek.terra.addons.terrascript.parser.lang.functions.Function;
import com.dfsek.terra.addons.terrascript.script.TerraImplementationArguments;
import com.dfsek.terra.addons.terrascript.tokenizer.Position;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.entity.EntityType;
import com.dfsek.terra.api.util.RotationUtil;
import com.dfsek.terra.api.util.vector.*;

public class ItemFrameFunction implements Function<Void> {
  private final Returnable<Number> x, y, z;
  private final Returnable<String> itemData;
  private final Returnable<Number> rotation;
  private final Position position;
  private final Platform platform;
  private final EntityType itemFrameType;
  
  public ItemFrameFunction(Returnable<Number> x, Returnable<Number> y, Returnable<Number> z,
                           Returnable<String> itemData, Returnable<Number> rotation,
                           Platform platform, Position position) {
    this.position = position;
    this.platform = platform;
    
    this.itemFrameType = platform.getWorldHandle().getEntity("minecraft:item_frame");
    if (itemFrameType == null) {
      throw new IllegalStateException("Could not find item frame entity type");
    }
    
    this.x = x;
    this.y = y;
    this.z = z;
    this.itemData = itemData;
    this.rotation = rotation;
  }
  
  @Override
  public Void apply(ImplementationArguments implementationArguments, Scope scope) {
    TerraImplementationArguments arguments = (TerraImplementationArguments) implementationArguments;
    Vector2 xz = RotationUtil.rotateVector(Vector2.of(x.apply(implementationArguments, scope).doubleValue(),
      z.apply(implementationArguments, scope).doubleValue()), arguments.getRotation());
    
    Vector3.Mutable set = Vector3.of(xz.getX(), y.apply(implementationArguments, scope).doubleValue(), xz.getZ())
      .mutable()
      .add(arguments.getOrigin())
      .mutable();
    
    String itemString = itemData.apply(implementationArguments, scope);
    
    var rot = rotation.apply(implementationArguments, scope).intValue() % 8;
    var item = platform.getItemHandle().createItem(itemString).newItemStack(1);
    //var entity = arguments.getWorld().spawnItemFrame()
//
//    arguments.getWorld().getHandle().getWorld().getChunkAtAsync(set.getBlockX() >> 4, set.getBlockZ() >> 4).thenAccept(chunk -> {
//      EntitySpawnEvent event = new EntitySpawnEvent(itemFrameType, set.toLocation(chunk.getWorld()));
//      platform.getEventManager().callEvent(event);
//      if (event.isCancelled()) return;
//
//      ItemFrame itemFrame = (ItemFrame) chunk.getWorld().spawnEntity(set.toLocation(chunk.getWorld()), itemFrameType);
//
//      if (itemString != null && !itemString.isEmpty()) {
//        try {
//          ItemStack item = platform.getItemHandle().createItem(itemString).newItemStack(1);
//          itemFrame.setItem(item);
//        } catch (IllegalArgumentException e) {
//          platform.logger().warn("Invalid item data for item frame at {}: {}", set, itemString);
//        }
//      }
//
//      itemFrame.setRotation(rot, true);
//    });
    
    return null;
  }
  
  @Override
  public Position position() {
    return position;
  }
  
  @Override
  public ReturnType returnType() {
    return ReturnType.VOID;
  }
}
