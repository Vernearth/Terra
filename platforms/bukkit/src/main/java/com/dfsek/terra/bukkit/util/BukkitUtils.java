package com.dfsek.terra.bukkit.util;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.entity.EntityType;
import com.dfsek.terra.bukkit.world.BukkitAdapter;
import com.dfsek.terra.bukkit.world.entity.BukkitEntityType;
import org.bukkit.*;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.*;
import org.bukkit.block.data.type.*;
import org.bukkit.craftbukkit.block.impl.CraftChorusPlant;
import org.slf4j.*;

import java.util.Locale;


public class BukkitUtils {
  private static final Logger logger = LoggerFactory.getLogger(BukkitUtils.class);
  
  public static boolean isLiquid(BlockData blockState) {
    Material material = blockState.getMaterial();
    return material == Material.WATER || material == Material.LAVA;
  }
  
  public static EntityType getEntityType(String id) {
    if (!id.contains(":")) { //TODO: remove in 7.0
      String newid = "minecraft:" + id.toLowerCase();
      logger.warn("Translating " + id + " to " + newid + ". In 1.20.3 entity parsing was reworked" + ". You are advised to perform this rename in your config backs as this translation will be removed in the next major " + "version of Terra.");
    }
    if (!id.startsWith("minecraft:")) throw new IllegalArgumentException("Invalid entity identifier " + id);
    String entityID = id.toUpperCase(Locale.ROOT).substring(10);
    
    return new BukkitEntityType(switch (entityID) {
      case "END_CRYSTAL" -> org.bukkit.entity.EntityType.END_CRYSTAL;
      case "ENDER_CRYSTAL" ->
        throw new IllegalArgumentException("Invalid entity identifier " + id); // make sure this issue can't happen the other way around.
      default -> org.bukkit.entity.EntityType.valueOf(entityID);
    });
  }
  
  /**
   * Returns true if the block should be ignored when rotating.
   *
   * Currently Tripwire and Chorus Fruit are ignored, since they are rotatable but can be custom blocks.
   *
   * @param data The block data to check.
   * @return True if the block should be ignored when rotating.
   */
  public static boolean shouldIgnoreRotation(BlockData data) {
    return data instanceof Tripwire || data instanceof CraftChorusPlant;
  }
  
  /**
   * Creates a NoteBlock BlockData based on a custom variation value.
   */
  public static NoteBlock modernNoteBlockData(int customVariation) {
    var data = (NoteBlock) Material.NOTE_BLOCK.createBlockData();
    
    Instrument instrument = Instrument.getByType((byte) Math.min(Instrument.values().length, customVariation / 50));
    if (instrument == null) {
      return null;
    }
    
    data.setInstrument(instrument);
    data.setNote(new Note(customVariation % 25));
    data.setPowered((customVariation % 50) >= 25);
    
    return data;
  }
  
  /**
   * Creates a Tripwire BlockData based on a custom variation bitmask.
   */
  public static Tripwire modernTripwireData(int customVariation) {
    var tripwire = (Tripwire) Bukkit.createBlockData(Material.TRIPWIRE);
    
    tripwire.setFace(BlockFace.NORTH, (customVariation & 0x1) != 0);
    tripwire.setFace(BlockFace.SOUTH, (customVariation & 0x2) != 0);
    tripwire.setFace(BlockFace.EAST, (customVariation & 0x4) != 0);
    tripwire.setFace(BlockFace.WEST, (customVariation & 0x8) != 0);
    
    tripwire.setAttached((customVariation & 0x10) != 0);
    tripwire.setDisarmed((customVariation & 0x20) != 0);
    tripwire.setPowered((customVariation & 0x40) != 0);
    
    return tripwire;
  }
  
  /**
   * Creates a MultipleFacing BlockData (e.g., CHORUS_PLANT) based on a bitmask.
   */
  public static MultipleFacing multipleFacingData(int customVariation) {
    var chorus = (MultipleFacing) Bukkit.createBlockData(Material.CHORUS_PLANT);
    
    chorus.setFace(BlockFace.NORTH, (customVariation & 0x1) != 0);
    chorus.setFace(BlockFace.SOUTH, (customVariation & 0x2) != 0);
    chorus.setFace(BlockFace.EAST, (customVariation & 0x4) != 0);
    chorus.setFace(BlockFace.WEST, (customVariation & 0x8) != 0);
    chorus.setFace(BlockFace.UP, (customVariation & 0x10) != 0);
    chorus.setFace(BlockFace.DOWN, (customVariation & 0x20) != 0);
    
    return chorus;
  }
  
  public static BlockState blockDataFromString(String str) {
    var split = str.split(":");
    var type = split[1].toLowerCase();
    var variation = Integer.parseInt(split[2]);
    
    var blockData = switch (type) {
      case "note" -> modernNoteBlockData(variation);
      case "string" -> modernTripwireData(variation);
      case "chorus" -> multipleFacingData(variation);
      default -> throw new IllegalArgumentException("Unknown custom block type: " + type + " || Valids are: 'note', 'string', 'chorus'");
    };
    
    return BukkitAdapter.adapt(blockData);
  }
}
