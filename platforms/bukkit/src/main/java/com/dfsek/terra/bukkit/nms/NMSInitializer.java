package com.dfsek.terra.bukkit.nms;

import com.dfsek.terra.config.diagnostic.PackReports;
import com.dfsek.terra.bukkit.nms.dimension.TerraDimensions;
import com.dfsek.terra.bukkit.*;
import com.dfsek.terra.bukkit.events.BiomeEventScheduler;
import org.bukkit.Bukkit;


public class NMSInitializer implements Initializer {
  @Override
  public void initialize(PlatformImpl platform) {
    AwfulBukkitHacks.registerBiomes(platform.getRawConfigRegistry(), platform.getDataFolder().toPath().resolve("layouts"));
    TerraDimensions.export(platform.getConfigRegistry());
    PackReports.flush();
    TerraDimensions.bindGenerators(platform.getConfigRegistry(), platform.getPlugin().getName());
    com.dfsek.terra.bukkit.mythic.MythicSpawns.rebuild(platform.getConfigRegistry());
    Bukkit.getPluginManager().registerEvents(new NMSInjectListener(), platform.getPlugin());
    Bukkit.getPluginManager().registerEvents(new ReservedBiomeListener(), platform.getPlugin());
    BiomeEventScheduler.start(platform.getPlugin());
  }
  
  @Override
  public BukkitAddon getNMSAddon(PlatformImpl plugin) {
    Reflection.ENTITY_TYPE.setCategory(net.minecraft.world.entity.EntityTypes.VILLAGER, net.minecraft.world.entity.MobCategory.CREATURE); // makes villagers spawnable
    Reflection.ENTITY_TYPE.setCategory(net.minecraft.world.entity.EntityTypes.IRON_GOLEM, net.minecraft.world.entity.MobCategory.CREATURE); // makes iron golems spawnable
    return new NMSAddon(plugin);
  }
}
