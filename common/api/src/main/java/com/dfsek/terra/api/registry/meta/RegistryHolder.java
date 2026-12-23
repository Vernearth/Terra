/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.registry.meta;

import com.dfsek.terra.api.registry.Registry;
import com.dfsek.terra.api.util.reflection.TypeKey;

import java.lang.reflect.Type;


public interface RegistryHolder {
  default <T> Registry<T> getRegistry(Class<T> clazz) {
    return getRegistry((Type) clazz);
  }
  
  default <T> Registry<T> getRegistry(TypeKey<T> type) {
    return getRegistry(type.getType());
  }
  
  <T> Registry<T> getRegistry(Type type);
}
