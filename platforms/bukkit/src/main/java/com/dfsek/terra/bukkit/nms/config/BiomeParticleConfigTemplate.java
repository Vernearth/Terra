package com.dfsek.terra.bukkit.nms.config;

import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.mojang.brigadier.StringReader;
import net.minecraft.commands.arguments.ParticleArgument;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.attribute.AmbientParticle;


public class BiomeParticleConfigTemplate implements ObjectTemplate<AmbientParticle> {
  @Value("particle")
  @Default
  private String particle = null;
  
  @Value("probability")
  @Default
  private float probability = 0.1f;
  
  @Override
  public AmbientParticle get() {
    if (particle == null) {
      return null;
    }
    
    try {
      return new AmbientParticle(ParticleArgument.readParticle(new StringReader(particle), MinecraftServer.getServer().registryAccess()), probability);
    } catch (Exception e) {
      throw new IllegalArgumentException("The particle \"" + particle + "\" is not valid: " + e.getMessage(), e);
    }
  }
}
