/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import com.dfsek.paralithic.eval.parser.Parser;
import com.dfsek.paralithic.eval.parser.Scope;
import com.dfsek.paralithic.lang.CompiledExpression;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static com.dfsek.terra.addons.noise.world.RiverNetwork.*;
import static org.junit.jupiter.api.Assertions.*;


class RiverNetworkTest {
    private static final int SEA = 62;
    /** Hills with many hollows, between seas. */
    private static final String LAND = "95 + 45 * sin(x / 700) + 14 * sin(x / 83 + sin(z / 140) * 2) * cos(z / 71) + 9 * sin((x + z) / 47) + 60 * max(sin(x / 400) * cos(z / 350), 0)^2";
    /** A stair of cliffs: everything has to fall. */
    private static final String CLIFFS = "50 + floor(abs(x) / 260 - floor(abs(x) / 2600) * 10) * 45 + 6 * sin(z / 60)";

    private static CompiledExpression compile(String text) {
        try {
            Scope scope = new Scope();
            scope.addInvocationVariable("x");
            scope.addInvocationVariable("z");
            return new Parser().compile(text, scope);
        } catch(Exception e) {
            throw new AssertionError(e);
        }
    }

    private static RiverNetwork rivers(String land, String into) {
        return new RiverNetwork(compile(land), into == null ? null : compile(into), 170, 2, 1.3, 0.4, 0.8, SEA);
    }

    @Test
    void someRiversBeginInsideOfAMountain() {
        for(long seed = 1; seed <= 4; seed++) {
            RiverNetwork rivers = rivers(LAND, null);
            int caves = 0;
            for(int i = -30; i < 30; i++) for(int j = -30; j < 30; j++) {
                Reach reach = rivers.reach(seed, i, j);
                if(reach == null || reach.cave() == null) continue;
                caves++;
                Line cave = reach.cave(), river = reach.lines()[0];
                int last = cave.x().length - 1;
                assertEquals(river.x()[0], cave.x()[last], 1e-9, "the cave ends where the river begins");
                assertEquals(river.z()[0], cave.z()[last], 1e-9);
                assertEquals(river.level()[0], cave.level()[last], 1e-9, "at the same height");
                for(int k = 1; k <= last; k++) assertTrue(cave.level()[k] < cave.level()[k - 1], "climbs");
            }
            assertTrue(caves > 5, "only " + caves + " caves, seed " + seed);
        }
    }

    @Test
    void theRiversOutsideAreTheSameWithCaves() {
        RiverNetwork with = rivers(LAND, null), without = new RiverNetwork(compile(LAND), null, 170, 2, 1.3, 0.4, 0, SEA);
        int inside = 0;
        for(int x = -900; x < 900; x += 5) for(int z = -900; z < 900; z += 5) {
            for(int what = 0; what < RiverNetwork.CAVE; what++) assertEquals(without.at(3, x, z, what), with.at(3, x, z, what));
            assertEquals(170, without.at(3, x, z, RiverNetwork.CAVE));
            if(with.at(3, x, z, RiverNetwork.CAVE) < 0) {
                inside++;
                double spring = with.at(3, x, z, RiverNetwork.SPRING);
                assertTrue(spring >= 0 && spring <= 1);
                assertTrue(with.at(3, x, z, RiverNetwork.CAVE_LEVEL) > SEA);
            }
        }
        assertTrue(inside > 0, "no cave there");
    }

    @Test
    void everyRiverArrives() {
        for(String land : List.of(LAND, CLIFFS)) for(long seed = 1; seed <= 4; seed++) {
            RiverNetwork rivers = rivers(land, null);
            int stuck = 0, all = 0;
            for(int i = -20; i < 20; i++) for(int j = -20; j < 20; j++) {
                int ci = i, cj = j, steps = 0;
                for(int way; (way = rivers.down(seed, ci, cj)) != NONE; steps++) {
                    assertTrue(steps < 500, "goes round at " + i + " " + j);
                    ci += di(way);
                    cj += dj(way);
                }
                all++;
                if(rivers.height(seed, ci, cj) > SEA) stuck++;
            }
            assertTrue(stuck < all / 20, stuck + " of " + all + " end in a hollow, seed " + seed);
        }
    }

    @Test
    void waterOnlyGoesDown() {
        for(String land : List.of(LAND, CLIFFS)) for(long seed = 1; seed <= 4; seed++) {
            RiverNetwork rivers = rivers(land, null);
            int lines = 0, flat = 0, pieces = 0;
            for(int i = -20; i < 20; i++) for(int j = -20; j < 20; j++) {
                Reach reach = rivers.reach(seed, i, j);
                if(reach == null) continue;
                for(Line line : reach.lines()) {
                    lines++;
                    double[] level = line.level();
                    for(int k = 1; k < level.length; k++) {
                        assertTrue(level[k] <= level[k - 1] + 1e-9, "climbs at " + i + " " + j + ": " + level[k - 1] + " to " + level[k]);
                        assertTrue(level[k] >= SEA, "lower than the sea");
                        pieces++;
                        if(level[k] == level[k - 1] && level[k] > SEA) flat++;
                    }
                }
                int way = rivers.down(seed, i, j);
                if(way == NONE || reach.lines().length == 0) continue;
                // The next reach goes on at the height where this one ended
                double[] last = reach.lines()[0].level();
                boolean goesOn = false;
                for(Line line : rivers.reach(seed, i + di(way), j + dj(way)).lines()) goesOn |= Math.abs(line.level()[0] - last[last.length - 1]) < 1e-9;
                assertTrue(goesOn, "a step between two reaches at " + i + " " + j);
            }
            assertTrue(lines > 200, "only " + lines + " lines");
            assertTrue(flat < pieces / 10, flat + " of " + pieces + " pieces stand still");
        }
    }

    @Test
    void columnsNextToEachOtherAreAsHigh() {
        RiverNetwork rivers = rivers(LAND, null);
        int wet = 0, steps = 0;
        for(int x = -600; x < 1000; x++) for(int z = 0; z < 700; z += 9) {
            if(rivers.at(1, x, z, DISTANCE) >= 0 || rivers.at(1, x + 1, z, DISTANCE) >= 0) continue;
            wet++;
            double step = Math.abs(rivers.at(1, x, z, VALLEY) - rivers.at(1, x + 1, z, VALLEY));
            if(step > 1) steps++;
        }
        assertTrue(wet > 1000, "only " + wet);
        assertTrue(steps < wet / 50, steps + " steps in " + wet);
    }

    /** Chunks are made in any order and by many threads. */
    @Test
    void sameWhateverWasAskedBefore() {
        RiverNetwork forwards = rivers(LAND, null), shuffled = rivers(LAND, null);
        List<int[]> places = new ArrayList<>();
        for(int x = -800; x < 800; x += 16) for(int z = -800; z < 800; z += 16) places.add(new int[]{ x, z });
        double[][] first = new double[places.size()][];
        for(int i = 0; i < first.length; i++) first[i] = read(forwards, places.get(i));
        List<Integer> order = new ArrayList<>();
        for(int i = 0; i < first.length; i++) order.add(i);
        Collections.shuffle(order, new Random(4));
        order.parallelStream().forEach(i -> assertArrayEquals(first[i], read(shuffled, places.get(i)), 0));
    }

    private static double[] read(RiverNetwork rivers, int[] place) {
        double[] values = new double[4];
        for(int what = 0; what < 4; what++) values[what] = rivers.at(7, place[0] + 3, place[1] + 5, what);
        return values;
    }

    /** A mistake in a pack has to say so, not stop the server. */
    @Test
    void landWithoutEndIsAnError() {
        RiverNetwork rivers = rivers("70 + x * 0.05", null);
        assertThrows(IllegalStateException.class, () -> rivers.at(1, 100, 100, DISTANCE));
    }

    @Test
    void anotherSeedIsAnotherRiver() {
        RiverNetwork rivers = rivers(LAND, null);
        int same = 0;
        for(int x = 0; x < 1000; x += 10) if(rivers.at(1, x, 40, DISTANCE) == rivers.at(2, x, 40, DISTANCE)) same++;
        assertTrue(same < 40, same + " columns are the same");
    }

    /** A lake that is higher than the sea takes the rivers around it, at its own height. */
    @Test
    void riversEndInLakes() {
        String lake = "hypot(x - 3000, z) < 420 ? 140 : -1000";
        RiverNetwork rivers = rivers("138 + 60 * sin(min(hypot(x - 3000, z), 5400) / 1800) + 4 * sin(x / 40)", lake);
        int arrived = 0;
        for(int i = 8; i < 28; i++) for(int j = -10; j < 10; j++) {
            Reach reach = rivers.reach(1, i, j);
            if(reach == null || rivers.down(1, i, j) != NONE) continue;
            for(Line line : reach.lines()) {
                assertEquals(140, line.level()[line.level().length - 1], 1e-9);
                arrived++;
            }
        }
        assertTrue(arrived > 3, "only " + arrived);
    }
}
