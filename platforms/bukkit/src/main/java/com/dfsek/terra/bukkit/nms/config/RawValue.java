package com.dfsek.terra.bukkit.nms.config;

import com.dfsek.tectonic.api.loader.type.TypeLoader;


/** A YAML value kept as it is, for the options that the game itself parses (see {@link BiomeAttributes}). */
public record RawValue(Object value) {
    public static final TypeLoader<RawValue> LOADER = (type, object, loader, depthTracker) -> new RawValue(object);
}
