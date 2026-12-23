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

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.dfsek.terra.api.world.landscape.Sites.Site;

import static org.junit.jupiter.api.Assertions.*;


class SiteFinderTest {
    private static final String LAND = "95 + 25 * sin(x / 200) + 14 * sin(x / 83 + sin(z / 140) * 2) * cos(z / 71) + 5 * sin((x + z) / 47)";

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

    private static double land(double x, double z) {
        return 95 + 25 * Math.sin(x / 200) + 14 * Math.sin(x / 83 + Math.sin(z / 140) * 2) * Math.cos(z / 71) + 5 * Math.sin((x + z) / 47);
    }

    private static SiteFinder sites(String when) {
        return new SiteFinder("castle", compile(LAND), when == null ? null : compile(when), 600, 60, 12);
    }

    @Test
    void theLandOfASiteIsAlmostFlatAlready() {
        List<Site> all = sites(null).between(5, -12000, -12000, 12000, 12000);
        assertTrue(all.size() > 1000, "only " + all.size() + " of 1600 squares have a site");
        for(Site site : all) {
            double low = 1000, high = -1000;
            for(int dx = -30; dx <= 30; dx += 3) for(int dz = -30; dz <= 30; dz += 3) {
                low = Math.min(low, land(site.x() + dx, site.z() + dz));
                high = Math.max(high, land(site.x() + dx, site.z() + dz));
            }
            assertTrue(high - low < 15, site + " goes from " + low + " to " + high);
            assertTrue(site.level() >= low - 1 && site.level() <= high, site.toString());
        }
    }

    @Test
    void sitesKeepAwayFromEachOther() {
        List<Site> all = sites(null).between(5, -6000, -6000, 6000, 6000);
        for(Site a : all) for(Site b : all) {
            if(a != b) assertTrue(Math.max(Math.abs(a.x() - b.x()), Math.abs(a.z() - b.z())) >= 60 + 2 * 60, a + " and " + b);
        }
    }

    @Test
    void theConditionIsTrueAllOverIt() {
        List<Site> all = sites("x > 100 && z % 1000 > 200 ? 1 : 0").between(9, -6000, 0, 6000, 6000);
        assertFalse(all.isEmpty());
        for(Site site : all) {
            assertTrue(site.x() - 30 > 100, site.toString());
            assertTrue((site.z() - 30) % 1000 > 200, site.toString());
        }
        assertTrue(sites("0").between(9, -6000, -6000, 6000, 6000).isEmpty());
    }

    @Test
    void theMapsAgreeWithTheSites() {
        SiteFinder finder = sites(null);
        for(Site site : finder.between(7, -4000, -4000, 4000, 4000)) {
            assertEquals(site.level() + 0.5, finder.at(7, site.x(), site.z(), SiteFinder.LEVEL));
            assertEquals(-30, finder.at(7, site.x(), site.z(), SiteFinder.DISTANCE), 1e-9);
            assertEquals(0, finder.at(7, site.x() + 30, site.z(), SiteFinder.DISTANCE), 1e-9);
            assertEquals(20, finder.at(7, site.x(), site.z() - 50, SiteFinder.DISTANCE), 1e-9);
            assertEquals(finder.at(7, site.x() - 20, site.z(), SiteFinder.PICK), finder.at(7, site.x() + 20, site.z() + 9, SiteFinder.PICK));
        }
    }

    @Test
    void theDistanceHasNoSteps() {
        SiteFinder finder = sites(null);
        for(int z = -900; z < 900; z += 37) {
            double before = finder.at(3, -3000, z, SiteFinder.DISTANCE);
            for(int x = -2999; x < 3000; x++) {
                double now = finder.at(3, x, z, SiteFinder.DISTANCE);
                assertEquals(before, now, 1.0001, "at " + x + " " + z);
                before = now;
            }
        }
    }

    @Test
    void everySeedHasItsOwnAndTheyNeverChange() {
        Set<Site> one = new HashSet<>(sites(null).between(1, -6000, -6000, 6000, 6000));
        // The same ones asked piece by piece, by another finder
        Set<Site> pieces = new HashSet<>();
        SiteFinder other = sites(null);
        for(int x = 5936; x >= -6000; x -= 64) for(int z = -6000; z < 6000; z += 64) pieces.addAll(other.between(1, x, z, Math.min(x + 63, 6000), z + 63));
        one.removeIf(site -> site.x() == 6000 || site.z() == 6000);
        pieces.removeIf(site -> site.x() == 6000 || site.z() == 6000);
        assertEquals(one, pieces);
        Set<Site> two = new HashSet<>(sites(null).between(2, -6000, -6000, 6000, 6000));
        two.retainAll(one);
        assertTrue(two.isEmpty());
    }
}
