package util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.dfsek.terra.api.structure.feature.BinaryColumn;

import static org.junit.jupiter.api.Assertions.assertEquals;


/**
 * Pins how locator columns are evaluated: AND checks the second condition only where the first is true, OR only where
 * the first is false, and every condition runs at most once per y (only the outermost column is materialised).
 */
class BinaryColumnLazinessTest {
    private static List<Integer> ys(BinaryColumn column) {
        List<Integer> out = new ArrayList<>();
        column.forEach(out::add);
        return out;
    }

    @Test
    void andSkipsWhereFirstIsFalse() {
        AtomicInteger airChecks = new AtomicInteger();
        AtomicInteger expensiveChecks = new AtomicInteger();
        BinaryColumn air = new BinaryColumn(-64, 320, y -> {
            airChecks.incrementAndGet();
            return y % 10 == 0; // "MATCH_AIR": true on 10% of the column
        });
        BinaryColumn expensive = new BinaryColumn(-64, 320, y -> {
            expensiveChecks.incrementAndGet();
            return y % 20 == 0;
        });
        List<Integer> result = ys(air.and(expensive));

        assertEquals(384, airChecks.get(), "first condition: once per y");
        assertEquals(38, expensiveChecks.get(), "second condition: only where the first matched");
        assertEquals(19, result.size());
    }

    @Test
    void nestedAndOrIsLazy() {
        AtomicInteger air = new AtomicInteger(), pattern = new AtomicInteger(), adjacent = new AtomicInteger();
        BinaryColumn a = new BinaryColumn(-64, 320, y -> {
            air.incrementAndGet();
            return y % 4 == 0;
        });
        BinaryColumn p = new BinaryColumn(-64, 320, y -> {
            pattern.incrementAndGet();
            return y % 8 == 0;
        });
        BinaryColumn adj = new BinaryColumn(-64, 320, y -> {
            adjacent.incrementAndGet();
            return y % 12 == 0;
        });
        // AND(MATCH_AIR, OR(PATTERN, ADJACENT_PATTERN)), the shape of CONTAIN_FLOATING_*
        List<Integer> result = ys(a.and(p.or(adj)));

        assertEquals(384, air.get());
        assertEquals(96, pattern.get(), "OR only runs where AND's first condition matched");
        assertEquals(48, adjacent.get(), "second OR branch only where the first OR branch was false");
        assertEquals(64, result.size());
    }
}
