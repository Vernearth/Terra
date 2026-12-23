package com.dfsek.terra.bukkit.structure.config;

import com.dfsek.tectonic.api.config.template.annotations.Default;
import com.dfsek.tectonic.api.config.template.annotations.Final;
import com.dfsek.tectonic.api.config.template.annotations.Value;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.config.AbstractableTemplate;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.bukkit.memory.Memory;
import com.dfsek.terra.bukkit.structure.AssemblyPieces;
import com.dfsek.terra.bukkit.structure.AssemblyStart;
import com.dfsek.terra.bukkit.structure.Span;


/** A village or dungeon made of pieces (BETTER_STRUCTURE) that are joined by their doors. docs/better-structures.md explains it. */
public class AssemblyTemplate implements AbstractableTemplate {
  @Value("id")
  @Final
  private String id;
  
  /** The piece it starts with: one, a list, or weights. */
  @Value("start")
  private @Meta AssemblyStart start;
  
  @Value("pieces")
  private @Meta AssemblyPieces pieces;
  
  /** How many pieces, without the ones that close a door: {@code 12..20}. */
  @Value("size")
  @Default
  private @Meta Span size = new Span(new kotlin.ranges.IntRange(8, 16));
  
  /** The furthest it goes from its start, to each side. */
  @Value("reach")
  @Default
  private @Meta int reach = 80;
  
  /** Free blocks between two pieces that are not joined. */
  @Value("apart")
  @Default
  private @Meta int apart = 0;
  
  /** Every piece stands on the land where it is, at most this much higher or lower than the one before. -1: all of it is as flat as its files. */
  @Value("follow")
  @Default
  private @Meta int follow = -1;
  
  /** Every piece but the first one has this many blocks of ground over it, so that no room looks out of a hill. -1: anywhere. */
  @Value("cover")
  @Default
  private @Meta int cover = -1;
  
  /** How many blocks below its place it starts. */
  @Value("sink")
  @Default
  private @Meta int sink = 0;
  
  /** What a door that leads nowhere is closed with. */
  @Value("seal")
  @Default
  private @Meta BlockState seal = null;
  
  /** What the years did to it: the same for all of its pieces. */
  @Value("history")
  @Default
  private com.dfsek.terra.bukkit.structure.@Meta History history = null;
  
  /** What it takes from the biome where it starts, in place of what its pieces say. */
  @Value("biome")
  @Default
  private com.dfsek.terra.bukkit.structure.@Meta Style style = null;
  
  @Value("memory")
  @Default
  private @Meta Memory memory = null;
  
  @Override
  public String getID() {
    return id;
  }
  
  public AssemblyStart getStart() {
    return start;
  }
  
  public AssemblyPieces getPieces() {
    return pieces;
  }
  
  public Span getSize() {
    return size;
  }
  
  public int getReach() {
    return reach;
  }
  
  public int getApart() {
    return apart;
  }
  
  public int getFollow() {
    return follow;
  }
  
  public int getCover() {
    return cover;
  }
  
  public int getSink() {
    return sink;
  }
  
  public BlockState getSeal() {
    return seal;
  }
  
  public com.dfsek.terra.bukkit.structure.History getHistory() {
    return history;
  }
  
  public com.dfsek.terra.bukkit.structure.Style getStyle() {
    return style;
  }
  
  public Memory getMemory() {
    return memory;
  }
}
