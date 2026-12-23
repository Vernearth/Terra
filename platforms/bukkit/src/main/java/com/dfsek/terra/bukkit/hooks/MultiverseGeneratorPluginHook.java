package com.dfsek.terra.bukkit.hooks;

import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.registry.key.Keyed;
import org.mvplugins.multiverse.core.MultiverseCoreApi;
import org.mvplugins.multiverse.core.world.generators.GeneratorPlugin;
import org.mvplugins.multiverse.external.jetbrains.annotations.*;

import java.util.Collection;


public final class MultiverseGeneratorPluginHook implements GeneratorPlugin {
  
  private final Platform platform;
  
  public MultiverseGeneratorPluginHook(Platform platform) {
    this.platform = platform;
  }
  
  public static void register(Platform platform) {
    MultiverseCoreApi.get().getGeneratorProvider()
      .registerGeneratorPlugin(new MultiverseGeneratorPluginHook(platform));
  }
  
  @Override
  @NotNull
  public Collection<String> suggestIds(@Nullable String s) {
    return platform.getConfigRegistry().entries().stream()
      .map(Keyed::getID)
      .toList();
  }
  
  @Override
  @Nullable
  public Collection<String> getExampleUsages() {
    return platform.getConfigRegistry()
      .entries()
      .stream()
      .map(Keyed::getID)
      .map("/mv create example_world NORMAL -g Terra:%s"::formatted)
      .limit(5) // reasonable amount
      .toList();
  }
  
  @Override
  @Nullable
  public String getInfoLink() {
    return "https://terra.polydev.org/";
  }
  
  @Override
  @NotNull
  public String getPluginName() {
    return "Terra";
  }
}
