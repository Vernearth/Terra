/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.properties;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.*;
import java.util.concurrent.atomic.*;


public class Context {
  private static final AtomicInteger size = new AtomicInteger(0);
  private static final Map<Class<? extends Properties>, PropertyKey<?>> properties = new Object2ObjectOpenHashMap<>();
  
  private final Map<Class<? extends Properties>, Properties> map = new Object2ObjectOpenHashMap<>();
  private final AtomicReference<Properties[]> list = new AtomicReference<>(new Properties[size.get()]);
  
  public static <T extends Properties> PropertyKey<T> create(Class<T> clazz) {
    return (PropertyKey<T>) properties.computeIfAbsent(clazz, c -> new PropertyKey<>(size.getAndIncrement(), clazz));
  }
  
  public <T extends Properties> T getOrNull(Class<T> clazz) {
    var value = map.get(clazz);
    return value == null ? null : (T) value;
  }
  
  public <T extends Properties> T get(Class<T> clazz) {
    return (T) map.computeIfAbsent(clazz, k -> {
      throw new IllegalArgumentException("No properties registered for class " + clazz.getCanonicalName());
    });
  }
  
  public Context put(Properties properties) {
    if (map.containsKey(properties.getClass())) {
      throw new IllegalArgumentException("Property for class " + properties.getClass().getCanonicalName() + " already registered.");
    }
    
    map.put(properties.getClass(), properties);
    return this;
  }
  
  public <T extends Properties> Context put(PropertyKey<T> key, T properties) {
    list.updateAndGet(p -> {
      if (p.length == size.get()) return p;
      Properties[] p2 = new Properties[size.get()];
      System.arraycopy(p, 0, p2, 0, p.length);
      return p2;
    })[key.key] = properties;
    return this;
  }
  
  public <T extends Properties> T get(PropertyKey<T> key) {
    return (T) list.get()[key.key];
  }
  
  public <T extends Properties> boolean has(Class<T> test) {
    return map.containsKey(test);
  }
  
  /**
   * Checks if a property exists for the given PropertyKey.
   *
   * @param key The PropertyKey to check
   * @return true if the property exists, false otherwise
   */
  public <T extends Properties> boolean has(PropertyKey<T> key) {
    return key != null && key.key < list.get().length && list.get()[key.key] != null;
  }
  
  /**
   * Removes a property from the context by its class.
   *
   * @param clazz The class of the property to remove
   * @return The removed property, or null if not found
   */
  public <T extends Properties> T remove(Class<T> clazz) {
    Properties removed = map.remove(clazz);
    if (removed != null) {
      list.updateAndGet(p -> {
        for (int i = 0; i < p.length; i++) {
          if (p[i] != null && p[i].getClass() == clazz) {
            p[i] = null;
            break;
          }
        }
        return p;
      });
    }
    return (T) removed;
  }
  
  /**
   * Removes a property from the context by its PropertyKey.
   *
   * @param key The PropertyKey of the property to remove
   * @return The removed property, or null if not found
   */
  public <T extends Properties> T remove(PropertyKey<T> key) {
    if (key == null || key.key >= list.get().length) {
      return null;
    }
    Properties removed = list.get()[key.key];
    if (removed != null) {
      map.remove(removed.getClass());
      list.updateAndGet(p -> {
        p[key.key] = null;
        return p;
      });
    }
    return (T) removed;
  }
  
  /**
   * Gets a property by its PropertyKey, or returns the default value if not found.
   *
   * @param key          The PropertyKey of the property to get
   * @param defaultValue The default value to return if the property is not found
   * @return The property value, or the default value if not found
   */
  public <T extends Properties> T getOrDefault(PropertyKey<T> key, T defaultValue) {
    T value = get(key);
    return value != null ? value : defaultValue;
  }
  
  /**
   * Gets all registered properties in this context.
   *
   * @return An unmodifiable collection of all properties
   */
  public Collection<Properties> getAll() {
    return map.values();
  }
  
  /**
   * Clears all properties from this context.
   */
  public void clear() {
    map.clear();
    Arrays.fill(list.get(), null);
  }
}
