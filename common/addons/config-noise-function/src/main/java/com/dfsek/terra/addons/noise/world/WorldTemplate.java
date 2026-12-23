/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import com.dfsek.tectonic.api.config.template.ConfigTemplate;
import com.dfsek.tectonic.api.config.template.annotations.Default;
import com.dfsek.tectonic.api.config.template.annotations.Value;


/** {@code world: math/world.math} in the pack.yml. */
@SuppressWarnings("FieldMayBeFinal")
public class WorldTemplate implements ConfigTemplate {
    @Value("world")
    @Default
    private String path = null;

    /** Null when the pack has none. */
    public String path() {
        return path;
    }
}
