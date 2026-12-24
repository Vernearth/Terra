/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import com.dfsek.paralithic.lang.CompiledExpression;
import com.dfsek.terra.addons.noise.paralithic.noise.SeedContext;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.dfsek.terra.addons.noise.world.Staged.Stage;
import com.dfsek.terra.api.world.landscape.Sites;


/**
 * Chooses where something can be built. The world is divided in squares; in each one some places are looked at, and the one where the
 * land is the flattest is the site, if it is flat enough and the condition of the file is true all over it. A square without a good
 * place has no site: nothing is forced into a cliff.
 */
final class SiteFinder implements Sites {
    /** What a map tells: blocks to the edge of the flat ground (below 0 is on it), its height, and a number of the site from 0 to 1. */
    static final int DISTANCE = 0, LEVEL = 1, PICK = 2;

    /** How many places of a square are looked at, and how many points to a side each one is measured in. */
    private static final int TRIES = 28, POINTS = 5;
    /** The distance is known up to here. */
    static final int FAR = 256;
    private static final Site NONE = new Site(0, 0, 0, 0, 0);

    private final CompiledExpression height, when;
    private final int cell, wide, steep, salt, far;
    private final Tiles<Site> cells = new Tiles<>(12, this::choose);

    SiteFinder(String name, CompiledExpression height, CompiledExpression when, int cell, int wide, int steep) {
        this.height = height;
        this.when = when;
        this.cell = cell;
        this.wide = wide;
        this.steep = steep;
        this.salt = name.hashCode();
        this.far = Math.min(FAR, (cell - wide) / 2);
    }

    @Override
    public int wide() {
        return wide;
    }

    @Override
    public List<Site> between(long seed, int minX, int minZ, int maxX, int maxZ) {
        // Asked for every plant next to something built, and there is almost never a site: no list until there is one
        ObjectArrayList<Site> found = null;
        int toX = Math.floorDiv(maxX, cell), fromZ = Math.floorDiv(minZ, cell), toZ = Math.floorDiv(maxZ, cell);
        for(int cx = Math.floorDiv(minX, cell); cx <= toX; cx++) {
            for(int cz = fromZ; cz <= toZ; cz++) {
                Site site = cells.get(seed, cx, cz);
                if(site != NONE && site.x() >= minX && site.x() <= maxX && site.z() >= minZ && site.z() <= maxZ) {
                    if(found == null) found = new ObjectArrayList<>(2);
                    found.add(site);
                }
            }
        }
        return found == null ? List.of() : found;
    }

    double at(long seed, double x, double z, int what) {
        double best = far;
        Site nearest = null;
        double reach = far + wide * 0.5;
        for(int cx = square(x - reach); cx <= square(x + reach); cx++) {
            for(int cz = square(z - reach); cz <= square(z + reach); cz++) {
                Site site = cells.get(seed, cx, cz);
                if(site == NONE) continue;
                double away = away(site, x, z);
                if(away < best) {
                    best = away;
                    nearest = site;
                }
            }
        }
        if(what == DISTANCE) return best;
        if(nearest == null) return what == LEVEL ? -1000 : 0;
        // Half a block more: whoever rounds it, in whatever way, gets the level
        return what == LEVEL ? nearest.level() + 0.5 : random(nearest.seed(), 9);
    }

    private int square(double at) {
        return Math.floorDiv((int) Math.floor(at), cell);
    }

    /** To a square with round corners, so that the slope around it has no edges. */
    private double away(Site site, double x, double z) {
        double round = wide * 0.15, half = wide * 0.5 - round;
        double dx = Math.abs(x - site.x()) - half, dz = Math.abs(z - site.z()) - half;
        double corner = dx > 0 && dz > 0 ? Math.sqrt(dx * dx + dz * dz) : Math.max(Math.max(dx, dz), 0);
        return corner + Math.min(Math.max(dx, dz), 0) - round;
    }

    private Site choose(long seed, int cx, int cz) {
        long own = mix(mix(seed + salt * 0x9E3779B97F4A7C15L) + cx * 0x632BE59BD9B4E019L + cz * 0xD6E8FEB86659FD93L);
        // As far from the border as half of the free ground: two sites never touch, and the land around each one can come down to it
        int margin = wide / 2 + (cell - wide) / 8, room = cell - margin * 2;
        double[] heights = new double[POINTS * POINTS];
        double least = Double.POSITIVE_INFINITY;
        Site best = NONE;
        next:
        for(int i = 0; i < TRIES; i++) {
            int x = cx * cell + margin + (int) (random(own, i * 2 + 20) * room), z = cz * cell + margin + (int) (random(own, i * 2 + 21) * room);
            if(!allowed(seed, x, z)) continue;
            double low = Double.POSITIVE_INFINITY, high = Double.NEGATIVE_INFINITY;
            for(int n = 0; n < heights.length; n++) {
                heights[n] = height(seed, x + point(n % POINTS), z + point(n / POINTS));
                low = Math.min(low, heights[n]);
                high = Math.max(high, heights[n]);
                if(!(high - low <= steep)) continue next;
            }
            // The condition of the file reads many maps, so only a place that would be the best one is asked for it
            if(high - low >= least) continue;
            Arrays.sort(heights);
            double level = heights[heights.length / 2], around = 0;
            // What the land does further out decides how steep the slope around the site gets
            for(int n = 0; n < 8; n++) {
                double turn = n * Math.PI / 4, out = wide * 0.55 + 20;
                around = Math.max(around, Math.abs(height(seed, x + Math.cos(turn) * out, z + Math.sin(turn) * out) - level));
            }
            double cost = high - low + around * 0.5;
            if(cost >= least) continue;
            for(int n = 0; n < heights.length; n++) if(!allowed(seed, x + point(n % POINTS), z + point(n / POINTS))) continue next;
            least = cost;
            best = new Site(x, z, (int) Math.floor(level), wide, mix(own + 5));
        }
        return best;
    }

    private double point(int n) {
        return Math.rint((n / (POINTS - 1.0) - 0.5) * wide);
    }

    private double height(long seed, double x, double z) {
        return height.evaluate(SeedContext.of(seed), Math.rint(x), Math.rint(z));
    }

    private boolean allowed(long seed, double x, double z) {
        return when == null || when.evaluate(SeedContext.of(seed), x, z) > 0;
    }

    private static double random(long seed, int salt) {
        return (mix(seed + salt * 0x9E3779B97F4A7C15L) >>> 11) * 0x1.0p-53;
    }

    private static long mix(long n) {
        n = (n ^ n >>> 30) * 0xBF58476D1CE4E5B9L;
        n = (n ^ n >>> 27) * 0x94D049BB133111EBL;
        return n ^ n >>> 31;
    }

    MapFunction map(String name, Stage stage, int what) {
        return new MapFunction(name, stage) {
            @Override
            double at(long seed, double x, double z) {
                return SiteFinder.this.at(seed, x, z, what);
            }
        };
    }
}
