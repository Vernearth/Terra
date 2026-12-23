package com.dfsek.terra.bukkit.nms.config;

import com.dfsek.tectonic.api.depth.DepthTracker;
import com.dfsek.tectonic.api.exception.LoadException;
import com.dfsek.tectonic.api.loader.ConfigLoader;
import com.dfsek.tectonic.api.loader.type.TypeLoader;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.AnnotatedType;

public class ResourceLocationLoader implements TypeLoader<Identifier> {
  public static final ResourceLocationLoader INSTANCE = new ResourceLocationLoader();
  
  @Override
  public Identifier load(@NotNull AnnotatedType annotatedType, @NotNull Object o, @NotNull ConfigLoader configLoader, DepthTracker depthTracker) throws LoadException {
    return Identifier.parse((String) o);
  }
}
