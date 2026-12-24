package com.dfsek.terra.bukkit.structure.config;

import com.dfsek.tectonic.api.exception.LoadException;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.config.*;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.bukkit.structure.BetterStructure;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.querz.nbt.io.NBTDeserializer;
import net.querz.nbt.tag.*;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.io.*;
import java.util.zip.GZIPInputStream;

/**
 * Reads the files of a BETTER_STRUCTURE once, when the pack loads.
 */
public class BetterStructureFactory implements ConfigFactory<BetterStructureTemplate, Structure> {
  @Override
  public Structure build(BetterStructureTemplate config, Platform platform, ConfigPack pack, String id) throws LoadException {
    try {
      config.getReplace();
    } catch(IllegalArgumentException e) {
      throw new IllegalArgumentException("replace can't be \"" + config.getReplaceText() + "\". Use one of: DEFAULT, AIR, SOFT, ALL");
    }
    var models = new ObjectArrayList<com.dfsek.terra.bukkit.structure.StructureModel>();
    var weights = new it.unimi.dsi.fastutil.ints.IntArrayList();
    // A few of a tree that grows by rule, on flat land: for what asks how it looks (saplings)
    if(config.getTree() != null) for(int i = 0; i < 4; i++) {
      models.add(config.getTree().grow(i * 7919L + 1, (dx, dz) -> 0));
      weights.add(1);
    }
    else for(var file : config.getPathsToSchematics().entrySet()) {
      try(InputStream stream = pack.getLoader().get(file.getKey())) {
        models.add(com.dfsek.terra.bukkit.structure.StructureModel.Companion.read(stream, platform.getWorldHandle(), state -> config.isIgnored(state.getBlockType())));
        weights.add((int) file.getValue());
      } catch(Exception exception) {
        throw new IllegalArgumentException("Could not read " + file.getKey() + " for " + id + ": " + exception.getMessage(), exception);
      }
    }
    var extras = new com.dfsek.terra.bukkit.structure.Extras(config.getLoot().getTables(), config.getMarkers().getMarkers(), config.getPieces().getPieces(), pack);
    var doors = new ObjectArrayList<java.util.List<com.dfsek.terra.bukkit.structure.Door>>();
    models.replaceAll(model -> {
      var clean = model.withoutJigsaws(platform.getWorldHandle());
      doors.add(clean.getSecond());
      return clean.getFirst();
    });
    return new BetterStructure(models, weights.toIntArray(), config, extras, doors);
  }
}
