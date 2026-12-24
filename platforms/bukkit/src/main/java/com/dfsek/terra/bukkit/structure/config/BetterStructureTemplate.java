package com.dfsek.terra.bukkit.structure.config;

import com.dfsek.tectonic.api.config.template.annotations.Default;
import com.dfsek.tectonic.api.config.template.annotations.Final;
import com.dfsek.tectonic.api.config.template.annotations.Value;
import com.dfsek.terra.api.block.BlockType;
import com.dfsek.terra.api.config.AbstractableTemplate;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.util.collection.MaterialSetFilter;
import com.dfsek.terra.bukkit.memory.Memory;
import com.dfsek.terra.bukkit.structure.*;
import com.dfsek.terra.bukkit.structure.posprocessor.PositionProcessor;
import com.dfsek.terra.bukkit.structure.replacement.ReplacementSystem;
import com.dfsek.terra.bukkit.util.StructuresUtils;
import kotlin.ranges.IntRange;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;


/** Everything a BETTER_STRUCTURE can have. docs/better-structures.md explains each one. */
public class BetterStructureTemplate implements AbstractableTemplate {
  @Value("id")
  @Final
  private String id;

  /** One file, or several to pick from: {@code [house_1, house_2]} or {@code {house_1: 3, house_2: 1}}. */
  @Value("schematic")
  @Default
  private @Meta Schematics schematic = Schematics.NONE;

  @Value("folder")
  @Default
  private String folder = "";

  @Value("spawn.key")
  @Default
  private String spawns = "";

  @Value("spawn.radius")
  @Default
  private int spawnRadius = 16;

  @Value("ignored.load")
  @Default
  private @Meta MaterialSetFilter ignoredLoads = StructuresUtils.DEFAULT_IGNORED_LOADS;

  /** From before {@code replace}: when written, it decides alone where blocks go. */
  @Value("ignored.place")
  @Default
  private @Meta MaterialSetFilter ignoredPlaces = null;

  @Value("replace")
  @Default
  private @Meta String replace = "DEFAULT";

  /** Dig the air inside the structure (rooms, the inside of a pumpkin) when it is in a hill. */
  @Value("dig-inside")
  @Default
  private @Meta boolean digInside = true;

  @Value("loot")
  @Default
  private @Meta StructureLoot loot = StructureLoot.NONE;

  @Value("foundation")
  @Default
  private @Meta StructureFoundation foundation = StructureFoundation.NONE;

  /** Blocks below the place: a number or a range, {@code 0..2}. */
  @Value("sink")
  @Default
  private @Meta Span sink = Span.ZERO;

  @Value("place")
  @Default
  private @Meta Site site = null;

  @Value("vary")
  @Default
  private @Meta Variation variation = Variation.NONE;

  @Value("age")
  @Default
  private @Meta Aging aging = null;

  @Value("ruin")
  @Default
  private @Meta Ruin ruin = null;
  
  /** What the years did to it: whole, worn, ruined or overgrown, another one at each place. */
  @Value("history")
  @Default
  private @Meta History history = null;

  /** A tree that grows by rule, in place of a file. */
  @Value("tree")
  @Default
  private @Meta TreeRule tree = null;

  @Value("season")
  @Default
  private @Meta Seasons season = null;
  
  @Value("biome")
  @Default
  private @Meta Style style = Style.NONE;

  @Value("ground")
  @Default
  private @Meta Ground ground = null;

  @Value("markers")
  @Default
  private @Meta StructureMarkers markers = StructureMarkers.NONE;

  @Value("pieces")
  @Default
  private @Meta StructurePieces pieces = StructurePieces.NONE;

  /** What the server remembers of it: discovery, protection, loot that comes back, a boss. */
  @Value("memory")
  @Default
  private @Meta Memory memory = null;

  /** Parts in chunks that did not exist yet are placed when they do. On by default since 26.3: without it, big structures were cut. */
  @Value("postgen")
  @Default
  private boolean allowPostgen = true;

  @Value("rotation")
  @Default
  private boolean allowRotation = false;

  @Value("centralize")
  @Default
  private boolean centralize = true;

  @Value("processor.replacement")
  @Default
  private @Meta ReplacementSystem replacementSystem = null;

  @Value("processor.position")
  @Default
  private @Meta List<@Meta PositionProcessor> positionProcessors = null;

  /** The id as it is written, which is how the pack knows it. */
  public String getName() {
    return id;
  }

  public Memory getMemory() {
    return memory;
  }

  public String getID() {
    return id.toLowerCase(Locale.ROOT);
  }

  /** File paths in the pack, with their weight. */
  public Map<String, Integer> getPathsToSchematics() {
    if(schematic.getFiles().isEmpty()) return Map.of(folder + '/' + getID() + ".structure", 1);
    Map<String, Integer> paths = new Object2IntLinkedOpenHashMap<>();
    schematic.getFiles().forEach((name, weight) -> {
      String path = folder.isEmpty() || name.contains("/") ? name : folder + '/' + name;
      paths.put(path.contains(".") ? path : path + ".structure", weight);
    });
    return paths;
  }

  public String getPathToSchematic() {
    return getPathsToSchematics().keySet().iterator().next();
  }

  public MaterialSetFilter getIgnoredLoads() {
    return ignoredLoads;
  }

  public MaterialSetFilter getIgnoredPlaces() {
    return ignoredPlaces;
  }

  private Replace parsedReplace;
  
  public Replace getReplace() {
    // Read for every block: parsed once.
    Replace parsed = parsedReplace;
    if(parsed == null) parsedReplace = parsed = Replace.valueOf(replace.toUpperCase(Locale.ROOT));
    return parsed;
  }

  public String getReplaceText() {
    return replace;
  }

  public boolean digsInside(StructureFoundation foundation) {
    return digInside;
  }

  public String getSpawns() {
    return spawns;
  }

  public int getSpawnRadius() {
    return spawnRadius;
  }

  public String getLootTable() {
    return loot.getTables().getOrDefault("default", "");
  }

  public StructureLoot getLoot() {
    return loot;
  }

  public StructureFoundation getFoundation() {
    return foundation;
  }

  public IntRange getSink() {
    return sink.getRange();
  }
  
  public Site getSite() {
    return site;
  }

  public Variation getVariation() {
    return variation;
  }

  public Aging getAging() {
    return aging;
  }

  public History getHistory() {
    return history;
  }

  public TreeRule getTree() {
    return tree;
  }

  public Ruin getRuin() {
    return ruin;
  }
  
  public Seasons getSeason() {
    return season;
  }
  
  public Style getStyle() {
    return style;
  }

  public Ground getGround() {
    return ground;
  }

  public StructureMarkers getMarkers() {
    return markers;
  }

  public StructurePieces getPieces() {
    return pieces;
  }

  public boolean isAllowPostgen() {
    return allowPostgen;
  }

  public boolean isAllowRotation() {
    return allowRotation;
  }

  public boolean isCentralize() {
    return centralize;
  }

  public boolean isIgnored(BlockType block) {
    return ignoredLoads != null && ignoredLoads.contains(block);
  }

  public ReplacementSystem getReplacementSystem() {
    return replacementSystem;
  }

  public List<PositionProcessor> getPositionProcessors() {
    return positionProcessors;
  }
}
