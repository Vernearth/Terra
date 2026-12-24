package com.dfsek.terra.api.util.cache;

import java.util.function.Supplier;


/**
 * A value that takes a while to make. The first thread that asks makes it, and only those that want this very value wait for it.
 */
public class Once<T> {
    private static final Object NOTHING = new Object();

    private volatile Object value;
    private boolean making;

    /** The value, or null when it is not made yet or there is none. */
    @SuppressWarnings("unchecked")
    public final T known() {
        Object known = value;
        return known == NOTHING ? null : (T) known;
    }

    @SuppressWarnings("unchecked")
    public final T get(Supplier<T> maker) {
        Object known = value;
        if(known == null) known = make(maker);
        return known == NOTHING ? null : (T) known;
    }

    private synchronized Object make(Supplier<T> maker) {
        if(value != null) return value;
        // Only the thread that is making it gets here while it is being made
        if(making) throw new IllegalStateException("Recursive update");
        making = true;
        try {
            T made = maker.get();
            return value = made == null ? NOTHING : made;
        } finally {
            making = false;
        }
    }
}
