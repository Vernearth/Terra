package com.dfsek.terra.api.util.collection;

import com.dfsek.terra.api.block.BlockType;
import com.dfsek.terra.api.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

import java.util.*;

/**
 * A MaterialSet that can function as either a whitelist or blacklist.
 * In whitelist mode, only contains() returns true for materials in the set.
 * In blacklist mode, contains() returns true for all materials NOT in the set.
 */
public class MaterialSetFilter extends MaterialSet {
  protected boolean isWhitelist = true; // true for whitelist, false for blacklist
  
  /**
   * Creates a new MaterialFilter in whitelist mode
   */
  public MaterialSetFilter() {
    super();
  }
  
  /**
   * Creates a new MaterialFilter with the specified whitelist/blacklist mode
   *
   * @param isWhitelist true for whitelist mode, false for blacklist mode
   */
  public MaterialSetFilter(boolean isWhitelist) {
    super();
    this.isWhitelist = isWhitelist;
  }
  
  /**
   * Creates a new MaterialFilter with the specified materials in whitelist mode
   *
   * @param materials materials to add to the filter
   */
  public static MaterialSetFilter of(BlockType... materials) {
    return whitelist(materials);
  }
  
  /**
   * Creates a new whitelist MaterialFilter with the specified materials
   *
   * @param materials materials to add to the whitelist
   */
  public static MaterialSetFilter whitelist(BlockType... materials) {
    if (materials.length == 1) {
      return new SingleElementMaterialSetFilter(true, materials[0]);
    }
    MaterialSetFilter filter = new MaterialSetFilter(true);
    filter.addAll(Arrays.asList(materials));
    return filter;
  }
  
  /**
   * Creates a new blacklist MaterialFilter with the specified materials
   *
   * @param materials materials to add to the blacklist
   */
  public static MaterialSetFilter blacklist(BlockType... materials) {
    if (materials.length == 1) {
      return new SingleElementMaterialSetFilter(false, materials[0]);
    }
    MaterialSetFilter filter = new MaterialSetFilter(false);
    filter.addAll(Arrays.asList(materials));
    return filter;
  }
  
  /**
   * Creates a new MaterialFilter with the specified block states in whitelist mode
   *
   * @param states block states to add to the filter
   */
  public static MaterialSetFilter ofStates(BlockState... states) {
    return whitelistStates(states);
  }
  
  /**
   * Creates a new whitelist MaterialFilter with the specified block states
   *
   * @param states block states to add to the whitelist
   */
  public static MaterialSetFilter whitelistStates(BlockState... states) {
    if (states.length == 1) {
      return new SingleElementMaterialSetFilter(true, states[0].getBlockType());
    }
    MaterialSetFilter filter = new MaterialSetFilter(true);
    Arrays.stream(states).map(BlockState::getBlockType).forEach(filter::add);
    return filter;
  }
  
  /**
   * Creates a new blacklist MaterialFilter with the specified block states
   *
   * @param states block states to add to the blacklist
   */
  public static MaterialSetFilter blacklistStates(BlockState... states) {
    if (states.length == 1) {
      return new SingleElementMaterialSetFilter(false, states[0].getBlockType());
    }
    MaterialSetFilter filter = new MaterialSetFilter(false);
    Arrays.stream(states).map(BlockState::getBlockType).forEach(filter::add);
    return filter;
  }
  
  /**
   * Checks if the material is allowed by this filter
   *
   * @param o the material to check
   * @return true if the material is allowed, false otherwise
   */
  @Override
  public boolean contains(Object o) {
    boolean inSet = super.contains(o);
    return isWhitelist == inSet;
  }
  
  /**
   * Checks if the material is allowed by this filter
   *
   * @param type the material to check
   * @return true if the material is allowed, false otherwise
   */
  public boolean allows(BlockType type) {
    return contains(type);
  }
  
  /**
   * Checks if the material is blocked by this filter
   *
   * @param type the material to check
   * @return true if the material is blocked, false otherwise
   */
  public boolean blocks(BlockType type) {
    return !allows(type);
  }
  
  /**
   * Sets the filter mode
   *
   * @param whitelist true for whitelist mode, false for blacklist mode
   * @return this filter for method chaining
   */
  public MaterialSetFilter setWhitelist(boolean whitelist) {
    this.isWhitelist = whitelist;
    return this;
  }
  
  /**
   * @return true if this filter is in whitelist mode, false if in blacklist mode
   */
  public boolean isWhitelist() {
    return isWhitelist;
  }
  
  /**
   * @return true if this filter is in blacklist mode, false if in whitelist mode
   */
  public boolean isBlacklist() {
    return !isWhitelist;
  }
  
  /**
   * Sets this filter to whitelist mode
   *
   * @return this filter for method chaining
   */
  public MaterialSetFilter asWhitelist() {
    this.isWhitelist = true;
    return this;
  }
  
  /**
   * Sets this filter to blacklist mode
   *
   * @return this filter for method chaining
   */
  public MaterialSetFilter asBlacklist() {
    this.isWhitelist = false;
    return this;
  }
  
  
  /**
   * Optimized version of MaterialSetFilter for single-element cases.
   * This is an internal class and should only be used by MaterialSetFilter.
   */
  public static class SingleElementMaterialSetFilter extends MaterialSetFilter {
    private final BlockType singleElement;
    
    SingleElementMaterialSetFilter(boolean isWhitelist, BlockType singleElement) {
      super(isWhitelist);
      this.singleElement = Objects.requireNonNull(singleElement);
    }
    
    @Override
    public boolean contains(Object o) {
      boolean isEqual = o instanceof BlockType && singleElement.equals(o);
      return isWhitelist == isEqual;
    }
    
    @Override
    public boolean allows(BlockType type) {
      return contains(type);
    }
    
    @Override
    public boolean blocks(BlockType type) {
      return !allows(type);
    }
    
    // Override collection methods to maintain single-element optimization
    @Override
    public boolean add(BlockType type) {
      return false; // Cannot add to single-element filter
    }
    
    @Override
    public boolean remove(Object o) {
      return false; // Cannot remove from single-element filter
    }
    
    @Override
    public void clear() {
      throw new UnsupportedOperationException("Cannot clear single-element filter");
    }
    
    @Override
    public int size() {
      return 1;
    }
    
    @Override
    public boolean isEmpty() {
      return false;
    }
    
    @Override
    public @NotNull Iterator<BlockType> iterator() {
      return new Iterator<>() {
        private boolean hasNext = true;
        
        @Override
        public boolean hasNext() {
          return hasNext;
        }
        
        @Override
        public BlockType next() {
          if (!hasNext) {
            throw new IllegalStateException("No more elements");
          }
          hasNext = false;
          return singleElement;
        }
      };
    }
  }
}
