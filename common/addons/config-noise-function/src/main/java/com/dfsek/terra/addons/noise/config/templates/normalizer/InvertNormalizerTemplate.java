/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.normalizer;

import com.dfsek.terra.addons.noise.normalizer.InvertNormalizer;
import com.dfsek.terra.api.noise.NoiseSampler;


public class InvertNormalizerTemplate extends NormalizerTemplate<InvertNormalizer> {
    @Override
    public NoiseSampler get() {
        return new InvertNormalizer(function);
    }
}
