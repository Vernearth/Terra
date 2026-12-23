/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.util;

import org.jetbrains.annotations.NotNull;

import java.util.*;


public class ConstantRange implements Range {
  private int min;
  private int max;
  
  public ConstantRange(int min, int max) {
    if (min > max) throw new IllegalArgumentException("Minimum must not be greater than maximum!");
    this.max = max;
    this.min = min;
  }
  
  @Override
  public Range multiply(int mult) {
    min *= mult;
    max *= mult;
    return this;
  }
  
  @Override
  public Range reflect(int pt) {
    return new ConstantRange(2 * pt - this.max, 2 * pt - this.min);
  }
  
  @Override
  public int get(Random r) {
    return r.nextInt(min, max);
  }
  
  @Override
  public Range intersects(Range other) {
    try {
      return new ConstantRange(Math.max(this.min, other.getMin()), Math.min(this.max, other.getMax()));
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
  
  @Override
  public Range add(int add) {
    this.min += add;
    this.max += add;
    return this;
  }
  
  @Override
  public Range sub(int sub) {
    this.min -= sub;
    this.max -= sub;
    return this;
  }
  
  @NotNull
  @Override
  public Iterator<Integer> iterator() {
    return new RangeIterator(this);
  }
  
  @Override
  public boolean isInRange(int test) {
    return test >= min && test < max;
  }
  
  @Override
  public int getMax() {
    return max;
  }
  
  @Override
  public Range setMax(int max) {
    this.max = max;
    return this;
  }
  
  @Override
  public int getMin() {
    return min;
  }
  
  @Override
  public Range setMin(int min) {
    this.min = min;
    return this;
  }
  
  @Override
  public int getRange() {
    return max - min;
  }
  
  @Override
  public int hashCode() {
    return min * 31 + max;
  }
  
  @Override
  public boolean equals(Object obj) {
    if (!(obj instanceof ConstantRange other)) return false;
    return other.min == this.min && other.max == this.max;
  }
  
  @Override
  public String toString() {
    return "Min: " + min + ", Max:" + max;
  }
  
  
  private static class RangeIterator implements Iterator<Integer> {
    private final Range m;
    private Integer current;
    
    public RangeIterator(Range m) {
      this.m = m;
      current = m.getMin();
    }
    
    @Override
    public boolean hasNext() {
      return current < m.getMax();
    }
    
    @Override
    public Integer next() {
      current++;
      return current - 1;
    }
  }
}

