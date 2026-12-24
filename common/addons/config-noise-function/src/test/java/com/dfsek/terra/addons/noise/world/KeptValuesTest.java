package com.dfsek.terra.addons.noise.world;

import com.dfsek.terra.api.util.cache.Once;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;


/** What the threads that make a world share. */
class KeptValuesTest {
    private static void together(Callable<Void> work) throws Exception {
        try(var pool = Executors.newFixedThreadPool(8)) {
            List<Callable<Void>> all = new ArrayList<>();
            for(int i = 0; i < 8; i++) all.add(work);
            for(var done : pool.invokeAll(all, 30, TimeUnit.SECONDS)) done.get();
        }
    }

    @Test
    void oneThreadMakesATile() throws Exception {
        var made = new AtomicInteger();
        // Each one needs the one before it, as a river needs the land around it
        Tiles<Integer>[] tiles = new Tiles[1];
        tiles[0] = new Tiles<>(12, (seed, x, z) -> {
            made.incrementAndGet();
            Thread.onSpinWait();
            return x == 0 ? z : tiles[0].get(seed, x - 1, z) + 1;
        });
        together(() -> {
            for(int z = 0; z < 20; z++) assertEquals(z + 40, tiles[0].get(5, 40, z));
            return null;
        });
        assertEquals(41 * 20, made.get());
    }

    @Test
    void columnsAreTheirOwn() throws Exception {
        var values = new ColumnValues() {
            @Override
            double make(long seed, int x, int z) {
                return seed * 1e9 + x * 10007.0 + z;
            }
        };
        together(() -> {
            // Far more chunks than there is room for, below 0 too, and two worlds
            for(int x = -9000; x < 9000; x += 7) for(int z = -900; z < 900; z += 4) {
                assertEquals((x & 1) * 1e9 + x * 10007.0 + z, values.at(x & 1, x, z));
            }
            return null;
        });
    }

    @Test
    void failuresAreNotKept() {
        var once = new Once<String>();
        assertThrows(IllegalArgumentException.class, () -> once.get(() -> { throw new IllegalArgumentException(); }));
        assertThrows(IllegalStateException.class, () -> once.get(() -> once.get(() -> "itself")));
        assertEquals("made", once.get(() -> "made"));
        assertEquals("made", once.get(() -> "again"));
    }
}
