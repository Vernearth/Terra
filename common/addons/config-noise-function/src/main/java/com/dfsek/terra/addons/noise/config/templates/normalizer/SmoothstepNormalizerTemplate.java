/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.config.templates.normalizer;

import com.dfsek.tectonic.api.config.template.annotations.Default;
import com.dfsek.tectonic.api.config.template.annotations.Value;
import com.dfsek.tectonic.api.exception.ValidationException;

import com.dfsek.terra.addons.noise.normalizer.SmoothstepNormalizer;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;


@SuppressWarnings({ "unused", "FieldMayBeFinal" })
public class SmoothstepNormalizerTemplate extends NormalizerTemplate<SmoothstepNormalizer> {
    @Value("min")
    @Default
    private @Meta double min = -1;

    @Value("max")
    @Default
    private @Meta double max = 1;

    @Override
    public boolean validate() throws ValidationException {
        if(max <= min) throw new ValidationException("SMOOTHSTEP: max (" + max + ") must be greater than min (" + min + ")");
        return super.validate();
    }

    @Override
    public NoiseSampler get() {
        return new SmoothstepNormalizer(function, min, max);
    }
}
