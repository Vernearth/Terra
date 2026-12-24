/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.util.collection;

import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.util.MathUtil;
import com.dfsek.terra.api.util.mutable.MutableInteger;
import com.dfsek.terra.api.util.vector.*;
import org.jetbrains.annotations.NotNull;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.*;
import java.util.function.Function;


public class ProbabilityCollection<E> implements Collection<E> {
  protected final Map<E, MutableInteger> cont = new Object2ObjectOpenHashMap<>();
  private Object[] array = new Object[0];
  private int size;
  /** All slots are the same item: a layer of only stone, for one. Then nothing has to be calculated to choose. */
  private boolean single = false;
  
  public ProbabilityCollection<E> add(E item, int probability) {
    if (!cont.containsKey(item)) size++;
    cont.computeIfAbsent(item, i -> new MutableInteger(0)).increment();
    int oldLength = array.length;
    Object[] newArray = new Object[array.length + probability];
    System.arraycopy(array, 0, newArray, 0, array.length); // Expand array.
    array = newArray;
    for (int i = oldLength; i < array.length; i++) array[i] = item;
    single = isSingle();
    return this;
  }
  
  private boolean isSingle() {
    for (int i = 1; i < array.length; i++) if (array[i] != array[0]) return false;
    return array.length > 0;
  }
  
  /** Every item as many times as its probability, in order. */
  public java.util.List<E> slots() {
    return (java.util.List<E>) java.util.Arrays.asList(array);
  }
  
  public E get(Random r) {
    if (array.length == 0) return null;
    return (E) array[r.nextInt(array.length)];
  }
  
  public E get(NoiseSampler n, double x, double y, double z, long seed) {
    if (array.length == 0) return null;
    if (single) return (E) array[0];
    return (E) array[MathUtil.normalizeIndex(n.noise(seed, x, y, z), array.length)];
  }
  
  public E get(NoiseSampler n, Vector3Int vector3Int, long seed) {
    if (array.length == 0) return null;
    if (single) return (E) array[0];
    return (E) array[MathUtil.normalizeIndex(n.noise(seed, vector3Int.getX(), vector3Int.getY(), vector3Int.getZ()),
      array.length)];
  }
  
  public E get(NoiseSampler n, Vector3 vector3Int, long seed) {
    if (array.length == 0) return null;
    if (single) return (E) array[0];
    return (E) array[MathUtil.normalizeIndex(n.noise(seed, vector3Int.getX(), vector3Int.getY(), vector3Int.getZ()),
      array.length)];
  }
  
  public E get(NoiseSampler n, double x, double z, long seed) {
    if (array.length == 0) return null;
    if (single) return (E) array[0];
    return (E) array[MathUtil.normalizeIndex(n.noise(seed, x, z), array.length)];
  }
  
  public <T> ProbabilityCollection<T> map(Function<E, T> mapper, boolean carryNull) {
    ProbabilityCollection<T> newCollection = new ProbabilityCollection<>();
    newCollection.array = new Object[array.length];
    
    for (int i = 0; i < array.length; i++) {
      if (carryNull && array[i] == null) continue;
      newCollection.array[i] = mapper.apply((E) array[i]);
    }
    newCollection.single = newCollection.isSingle();
    return newCollection;
  }
  
  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder("[");
    
    cont.forEach((item, prob) -> builder.append(item).append(": ").append(prob).append(", "));
    
    return builder.append("]").toString();
  }
  
  @Override
  public int size() {
    return size;
  }
  
  @Override
  public boolean isEmpty() {
    return array.length == 0;
  }
  
  @Override
  public boolean contains(Object o) {
    return cont.containsKey(o);
  }
  
  @NotNull
  @Override
  public Iterator<E> iterator() {
    return cont.keySet().iterator();
  }
  
  @NotNull
  @Override
  public Object @NotNull [] toArray() {
    return cont.keySet().toArray();
  }
  
  @NotNull
  @Override
  public <T> T @NotNull [] toArray(@NotNull T @NotNull [] a) {
    return cont.keySet().toArray(a);
  }
  
  /**
   * Adds an item with probability of 1.
   */
  @Override
  public boolean add(E e) {
    add(e, 1);
    return true; // Since this adds the item with a probability, the collection will always have changed.
  }
  
  @Override
  public boolean remove(Object o) {
    throw new UnsupportedOperationException("Cannot remove item from ProbabilityCollection!");
  }
  
  @Override
  public boolean containsAll(@NotNull Collection<?> c) {
    return cont.keySet().containsAll(c);
  }
  
  @Override
  public boolean addAll(@NotNull Collection<? extends E> c) {
    c.forEach(this::add);
    return true;
  }
  
  @Override
  public boolean removeAll(@NotNull Collection<?> c) {
    throw new UnsupportedOperationException("Cannot remove item from ProbabilityCollection!");
  }
  
  @Override
  public boolean retainAll(@NotNull Collection<?> c) {
    throw new UnsupportedOperationException("Cannot remove item from ProbabilityCollection!");
  }
  
  @Override
  public void clear() {
    cont.clear();
    array = new Object[0];
  }
  
  public int getTotalProbability() {
    return array.length;
  }
  
  public int getProbability(E item) {
    MutableInteger integer = cont.get(item);
    return integer == null ? 0 : integer.get();
  }
  
  public Set<E> getContents() {
    return new ObjectOpenHashSet<>(cont.keySet());
  }
  
  public static final class Singleton<T> extends ProbabilityCollection<T> {
    private final T single;
    
    public Singleton(T single) {
      this.single = single;
      cont.put(single, new MutableInteger(1));
    }
    
    @Override
    public T at(double value) {
      return single;
    }
    
    @Override
    public double margin(double value) {
      return Double.POSITIVE_INFINITY;
    }
    
    @Override
    public ProbabilityCollection<T> add(T item, int probability) {
      throw new UnsupportedOperationException();
    }
    
    @Override
    public T get(Random r) {
      return single;
    }
    
    @Override
    public T get(NoiseSampler n, double x, double y, double z, long seed) {
      return single;
    }
    
    @Override
    public T get(NoiseSampler n, double x, double z, long seed) {
      return single;
    }
    
    @Override
    public <T1> ProbabilityCollection<T1> map(Function<T, T1> mapper, boolean carryNull) {
      if (carryNull && single == null) return new Singleton<>(null);
      return new Singleton<>(mapper.apply(single));
    }
    
    @Override
    public int size() {
      return 1;
    }
    
    @Override
    public int getTotalProbability() {
      return 1;
    }
    
    @Override
    public Set<T> getContents() {
      return Collections.singleton(single);
    }
  }
  
  /** The item for a value of a noise. */
  public E at(double value) {
    if (array.length == 0) return null;
    return (E) array[MathUtil.normalizeIndex(value, array.length)];
  }
  
  /** How much a value of a noise can change, up or down, and still give the same item. */
  public double margin(double value) {
    if (array.length == 0) return 0;
    int at = MathUtil.normalizeIndex(value, array.length), first = at, last = at;
    while (first > 0 && array[first - 1] == array[at]) first--;
    while (last < array.length - 1 && array[last + 1] == array[at]) last++;
    double down = first == 0 ? Double.POSITIVE_INFINITY : value - (first * 2.0 / array.length - 1);
    double up = last == array.length - 1 ? Double.POSITIVE_INFINITY : (last + 1) * 2.0 / array.length - 1 - value;
    return Math.max(0, Math.min(down, up));
  }
}
