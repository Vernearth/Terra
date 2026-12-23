/*
 * This file is part of Terra.
 *
 * Terra is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Terra is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Terra.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.dfsek.terra.bukkit.listeners;

import com.dfsek.terra.api.Platform;
import com.dfsek.terra.bukkit.generator.BukkitChunkGeneratorWrapper;
import com.dfsek.terra.bukkit.hooks.MultiverseGeneratorPluginHook;
import io.papermc.paper.event.world.StructuresLocateEvent;
import org.bukkit.event.*;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.generator.structure.StructureType;
import org.slf4j.*;

import java.util.Set;


/**
 * Listener to load on Spigot servers, contains Villager crash prevention and hacky ender eye redirection.
 * <p>
 * (This is currently loaded on all servers; once Paper accepts the StructureLocateEvent PR this will only be loaded on servers without
 * StructureLocateEvent).
 */
public class SpigotListener implements Listener {
    private static final Logger logger = LoggerFactory.getLogger(SpigotListener.class);
    private final Platform platform;
    
    private static final Set<StructureType> CARTOGRAPHER_STRUCTURES = Set.of(
        StructureType.DESERT_PYRAMID,
        StructureType.IGLOO,
        StructureType.JUNGLE_TEMPLE,
        StructureType.OCEAN_MONUMENT,
        StructureType.SWAMP_HUT,
        StructureType.WOODLAND_MANSION,
        StructureType.JIGSAW
    );
    
    public SpigotListener(Platform platform) {
        this.platform = platform;
    }
    
    @EventHandler
    public void onPluginEnable(PluginEnableEvent event) {
        if (event.getPlugin().getName().equals("Multiverse-Core")) {
            try {
                Class.forName("org.mvplugins.multiverse.core.MultiverseCoreApi");
                MultiverseGeneratorPluginHook.register(platform);
            } catch (ClassNotFoundException e) {
                logger.debug("Multiverse v5 is not installed.");
            } catch (IllegalStateException e) {
                logger.error("Failed to register Terra generator plugin to multiverse.", e);
            }
        }
    }
    
    @EventHandler
    public void onStructureLocate(StructuresLocateEvent event) {
        if (event.getWorld().getGenerator() instanceof BukkitChunkGeneratorWrapper) {
            var shouldCancel = false;
            for (var structure : event.getStructures()) {
                if (CARTOGRAPHER_STRUCTURES.contains(structure.getStructureType())) {
                    shouldCancel = true;
                    break;
                }
            }
            
            if (shouldCancel) {
                event.setCancelled(true);
                event.setResult(null);
            }
        }
    }

//  @EventHandler
//  public void onCartographerChange(VillagerAcquireTradeEvent e) {
//    if (!(e.getEntity() instanceof Villager))
//      return;
//    if (((Villager) e.getEntity()).getProfession() == Villager.Profession.CARTOGRAPHER) {
//      logger.error("""
//        .------------------------------------------------------------------------.
//        |     Prevented server crash by stopping Cartographer villager from      |
//        |  spawning. Please upgrade to Paper, which has a StructureLocateEvent   |
//        |   that fixes this issue at the source, and doesn't require us to do    |
//        |                           stupid band-aids.                            |
//        |------------------------------------------------------------------------|
//        """.strip());
//      e.setCancelled(true); // Cancel leveling if the villager is a Cartographer, to prevent crashing server.
//    }
//  }
//
//  @EventHandler
//  public void onCartographerLevel(VillagerCareerChangeEvent e) {
//    if (e.getProfession() == Villager.Profession.CARTOGRAPHER) {
//      logger.error("""
//        .------------------------------------------------------------------------.
//        | Prevented server crash by stopping Cartographer villager from leveling |
//        |   up. Please upgrade to Paper, which has a StructureLocateEvent that   |
//        |  fixes this issue at the source, and doesn't require us to do stupid   |
//        |                               band-aids.                               |
//        |------------------------------------------------------------------------|
//        """.strip());
//      e.getEntity().setProfession(Villager.Profession.NITWIT); // Give villager new profession to prevent server crash.
//      e.setCancelled(true);
//    }
//  }
}
