package com.dfsek.terra.bukkit.nms.dimension;

import com.dfsek.tectonic.api.config.template.ConfigTemplate;
import com.dfsek.tectonic.api.config.template.annotations.Default;
import com.dfsek.tectonic.api.config.template.annotations.Value;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

import com.dfsek.terra.api.properties.Properties;
import com.dfsek.terra.bukkit.nms.config.RawValue;


/** The {@code dimension} section of a pack.yml: a world of its own for the pack. See {@link TerraDimensions}. */
public class DimensionOptions implements ConfigTemplate, Properties {
    @Value("dimension")
    @Default
    private RawValue dimension = null;
    
    /** The section as written, or null when the pack has none. */
    public @Nullable Map<?, ?> section() {
        return dimension != null && dimension.value() instanceof Map<?, ?> map ? map : null;
    }
    
    public @Nullable Integer seaLevel() {
        return section() != null && section().get("sea-level") instanceof Number number ? number.intValue() : null;
    }
}
