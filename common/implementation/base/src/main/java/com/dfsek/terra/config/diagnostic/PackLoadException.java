package com.dfsek.terra.config.diagnostic;

import java.io.Serial;
import java.util.List;


/** Everything that failed in one step of loading a pack, instead of only the first failure. */
public class PackLoadException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;
    
    /**
     * @param type   type of the config ({@code BIOME}), or null
     * @param config its id or file, or null
     */
    public record Failure(String type, String config, Throwable cause) {}
    
    private final transient List<Failure> failures;
    
    public PackLoadException(List<Failure> failures) {
        super(failures.size() + " configs failed to load", failures.getFirst().cause());
        this.failures = List.copyOf(failures);
    }
    
    public List<Failure> getFailures() {
        return failures;
    }
}
