/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.terrascript.tokenizer;

import org.jetbrains.annotations.NotNull;

public record Char(char character, int index, int line) {
  
  public boolean is(char... tests) {
    for (char test : tests) {
      if (test == character && test != '\0') {
        return true;
      }
    }
    return false;
  }
  
  @Override
  public @NotNull String toString() {
    return Character.toString(character);
  }
  
  public boolean isWhitespace() {
    return Character.isWhitespace(character);
  }
  
  public boolean isNewLine() {
    return character == '\n';
  }
  
  public boolean isDigit() {
    return Character.isDigit(character);
  }
  
  public boolean isEOF() {
    return character == '\0';
  }
}
