/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.util.collection;

import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.ObjectIterators;
import it.unimi.dsi.fastutil.objects.ObjectSpliterator;
import it.unimi.dsi.fastutil.objects.ObjectSpliterators;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import com.dfsek.terra.api.block.BlockType;
import com.dfsek.terra.api.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

import java.io.Serial;
import java.util.*;
import java.util.function.*;


public class MaterialSet extends ObjectOpenHashSet<BlockType> {
  @Serial
  private static final long serialVersionUID = 3056512763631017301L;
  
  public static MaterialSet singleton(BlockType material) {
    return new Singleton(material);
  }
  
  public static MaterialSet get(BlockType... materials) {
    MaterialSet set = new MaterialSet();
    set.addAll(Arrays.asList(materials));
    return set;
  }
  
  public static MaterialSet get(BlockState... materials) {
    MaterialSet set = new MaterialSet();
    Arrays.stream(materials).forEach(set::add);
    return set;
  }
  
  public static MaterialSet empty() {
    return new MaterialSet();
  }
  
  private void add(BlockState data) {
    add(data.getBlockType());
  }
  
  private static final class Singleton extends MaterialSet {
    private final BlockType element;
    
    Singleton(BlockType e) {
      element = e;
    }
    
    public @NotNull ObjectIterator<BlockType> iterator() {
      return ObjectIterators.singleton(element);
    }
    
    public int size() {
      return 1;
    }
    
    public boolean contains(Object o) {
      return Objects.equals(o, element);
    }
    
    // Override default methods for Collection
    @Override
    public void forEach(Consumer<? super BlockType> action) {
      action.accept(element);
    }
    
    @Override
    public @NotNull ObjectSpliterator<BlockType> spliterator() {
      return ObjectSpliterators.singleton(element);
    }
    
    @Override
    public boolean removeIf(@NotNull Predicate<? super BlockType> filter) {
      throw new UnsupportedOperationException();
    }
    
    @Override
    public int hashCode() {
      return Objects.hashCode(element);
    }
  }
}
