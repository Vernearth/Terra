/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.paralithic;

import com.dfsek.paralithic.eval.parser.Mode;
import com.dfsek.tectonic.api.config.template.ConfigTemplate;
import com.dfsek.tectonic.api.config.template.annotations.Default;
import com.dfsek.tectonic.api.config.template.annotations.Value;

import it.unimi.dsi.fastutil.objects.Object2DoubleOpenHashMap;
import java.util.Map;


/**
 * seaLevel, minHeight and maxHeight in every expression of a pack: from its {@code dimension}, or the ones of the game.
 * {@code expressions.constants} in the pack.yml adds more, or changes these.
 */
@SuppressWarnings("FieldMayBeFinal")
public class WorldValues implements ConfigTemplate {
    @Value("id")
    @Default
    private String id = "";

    @Value("dimension.sea-level")
    @Default
    private int seaLevel = 63;

    @Value("dimension.min-y")
    @Default
    private int minHeight = -64;

    @Value("dimension.height")
    @Default
    private int height = 384;

    @Value("expressions.constants")
    @Default
    private Map<String, Double> constants = new Object2DoubleOpenHashMap<>();

    @Value("expressions.mode")
    @Default
    private String mode = "normal";

    /** The pack does not have its key yet when this is loaded. */
    String pack() {
        return id.substring(id.indexOf(':') + 1);
    }

    /** How much the expressions of the pack may change to be faster. */
    Mode mode() {
        for(Mode known : Mode.values()) if(known.name().equalsIgnoreCase(mode.trim())) return known;
        throw new IllegalArgumentException("expressions.mode in the pack.yml is \"" + mode + "\", and it can be normal, fast or ultra");
    }

    Map<String, Double> values() {
        Map<String, Double> values = new Object2DoubleOpenHashMap<>();
        values.put("seaLevel", (double) seaLevel);
        values.put("minHeight", (double) minHeight);
        values.put("maxHeight", (double) minHeight + height);
        values.putAll(constants);
        return values;
    }
}
