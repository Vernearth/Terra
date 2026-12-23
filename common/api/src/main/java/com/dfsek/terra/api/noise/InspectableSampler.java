package com.dfsek.terra.api.noise;

import java.util.List;
import java.util.Map;


/** A sampler with named parts, as an expression with variables, for tools that show what each one does. */
public interface InspectableSampler extends NoiseSampler {
    /** What every variable is worth at a place, in the order they are written. */
    Map<String, Double> inspect(long seed, double x, double y, double z);
    
    /** The variables and outputs with a sampler of their own. */
    List<String> parts();
    
    /** Only a part, by name, or null when there is none. */
    NoiseSampler part(String name);
    
    /** Nanoseconds for each block that every variable takes, with what it needs, over a few columns from this place on. */
    Map<String, Double> costs(long seed, double x, double z);
}
