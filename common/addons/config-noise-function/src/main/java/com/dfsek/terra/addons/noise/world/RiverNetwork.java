/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import com.dfsek.paralithic.lang.CompiledExpression;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Arrays;
import java.util.List;

import com.dfsek.terra.addons.noise.paralithic.noise.SeedContext;
import com.dfsek.terra.addons.noise.world.Staged.Stage;


/**
 * {@code rivers name 180 from 4 wide 1.5 forks 0.3 = height}. There is a spring in every cell of that size, and each one runs to a lower one
 * next to it until the sea, through the lowest pass when it is in a hollow. The ways between springs never cross, and they are made
 * round, so that a river that joins another one arrives along it.
 * <p>
 * Where a river goes, how much water it has and how high it is only depend on the height of the land, so every chunk finds the same one,
 * whatever was generated before. Its water never stands still nor climbs: from the spring to the sea it only gets lower, as evenly as the
 * land allows, and where the land drops the water falls.
 */
final class RiverNetwork {
    /** Math.hypot takes care of numbers near the limits, and costs twenty times more. */
    private static double far(double a, double b) {
        return Math.sqrt(a * a + b * b);
    }

    /** What a column is told: blocks to the water (below 0 is in it), its height, how many springs it has, and the height without the falls. */
    static final int DISTANCE = 0, LEVEL = 1, FLOW = 2, VALLEY = 3;
    /**
     * The part of a river inside of the mountain, before the spring where it comes out: blocks to its water, its height, and how far in it is,
     * from 0 where it comes out to 1 where the water rises. The other numbers know nothing of it.
     */
    static final int CAVE = 4, CAVE_LEVEL = 5, SPRING = 6;
    private static final int OUT = 7;

    /** Cells that a hollow looks for a way out, and blocks that the way may climb. */
    private static final int FAR = 6;
    private static final double PASS = 60;
    /** Cells that a river can be long. */
    private static final int MOST = 400;

    /** Blocks over which the water of two rivers that meet becomes equally high. */
    private static final double BESIDE = 5;

    /** What is lower than this is no water. */
    private static final double DRY = -900;

    static final int NONE = Integer.MIN_VALUE;
    private static final int UNKNOWN = Integer.MAX_VALUE;
    private static final int[] NO_WAY = {};

    /** Pieces of the way between the middles of two reaches. */
    private static final int PIECES = 8;
    /** Blocks that the water is under the ground, that a river may cut to run evenly, and that it may stand over it, between its banks. */
    private static final double UNDER = 2, CUT = 10, OVER = 2;
    /** Blocks that the water drops for each one it runs: what it always does where it can, in a stretch before a fall, and before it falls. */
    private static final double LEAST = 1.0 / 56, STRETCH = 0.1, STEEP = 0.35;

    /** Blocks that the land has to be higher than the water behind a spring, for it to come out of a cave. */
    private static final double INSIDE = 24;
    /** Blocks that its water drops for each one it runs, and the least of its half width. */
    private static final double CALM = 1.0 / 44, NARROW = 1.6;

    /** What is known of 16 x 16 cells. Every thread that calculates something gets the same, so nobody waits. */
    private static final class Cells {
        final double[] height = new double[256], flow = new double[256], lake = new double[256];
        final int[] down = new int[256];
        final int[][] out = new int[256][];
        final Reach[] reach = new Reach[256];
        final Way[] way = new Way[256];

        Cells() {
            Arrays.fill(height, Double.NaN);
            Arrays.fill(flow, Double.NaN);
            Arrays.fill(lake, Double.NaN);
            Arrays.fill(down, UNKNOWN);
        }
    }

    /** From a spring to the next one: how far the sea is from the middle of it, and how high the water is where it ends. */
    private record Way(double distance, double end) {
    }

    /**
     * What arrives at a spring and leaves it.
     *
     * @param rate how much the water drops for each block to the end of the river, in the middle of the way to the next spring
     * @param low  the lowest it can be there without cutting too deep
     * @param cave the water in the mountain behind the spring, or null
     */
    record Reach(double rate, double low, Line[] lines, Line cave) {
    }

    /** Water along some points, each with its height and half of its width. */
    record Line(double[] x, double[] z, double[] level, double[] half, double[] drop, double flow, double minX, double minZ, double maxX, double maxZ) {
    }

    private final CompiledExpression value, into;
    private final int cell, from, sea;
    private final double wide, forks, caves, bend, scale;
    private final Tiles<Cells> cells = new Tiles<>(10, (seed, x, z) -> new Cells());
    private final Tiles<double[]> columns = new Tiles<>(11, this::square);

    /**
     * @param into the height of water that is there without the rivers, below the world where there is none, or null
     * @param sea  the highest block of the water of the sea
     */
    RiverNetwork(CompiledExpression value, CompiledExpression into, int cell, int from, double wide, double forks, double caves, int sea) {
        this.value = value;
        this.into = into;
        this.cell = cell;
        this.from = from;
        this.wide = wide;
        this.forks = forks;
        this.caves = caves;
        this.sea = sea;
        this.bend = cell * 0.12;
        this.scale = cell * 0.5;
    }

    double at(long seed, double x, double z, int what) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        return columns.get(seed, bx >> 4, bz >> 4)[((bx & 15) << 4 | bz & 15) * OUT + what];
    }

    // ---- chance ----

    private static double random(long seed, int x, int z, int salt) {
        long h = seed + x * 0x9E3779B97F4A7C15L + z * 0xC2B2AE3D27D4EB4FL + salt * 0x165667B19E3779F9L;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
    }

    /** From -1 to 1, smooth. */
    private static double noise(long seed, double x, double z, int salt) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double near = random(seed, x0, z0, salt) * (1 - fz) + random(seed, x0, z0 + 1, salt) * fz;
        double far = random(seed, x0 + 1, z0, salt) * (1 - fz) + random(seed, x0 + 1, z0 + 1, salt) * fz;
        return (near * (1 - fx) + far * fx) * 2 - 1;
    }

    /** The ways are straight or round, and the land they are drawn on is bent. */
    private double bendX(long seed, double x, double z) {
        return bend * (noise(seed, x / scale, z / scale, 3) + 0.25 * noise(seed, x / scale * 3, z / scale * 3, 5));
    }

    private double bendZ(long seed, double x, double z) {
        return bend * (noise(seed, x / scale, z / scale, 4) + 0.25 * noise(seed, x / scale * 3, z / scale * 3, 6));
    }

    /** The height of the land in a place of the drawing. */
    private double ground(long seed, double x, double z) {
        return read(value, seed, x, z);
    }

    private double read(CompiledExpression value, long seed, double x, double z) {
        double rx = x, rz = z;
        for(int i = 0; i < 4; i++) {
            double nx = x - bendX(seed, rx, rz);
            rz = z - bendZ(seed, rx, rz);
            rx = nx;
        }
        return value.evaluate(SeedContext.of(seed), Math.rint(rx), Math.rint(rz));
    }

    // ---- where the water goes ----

    private double x(long seed, int i, int j) {
        return (i + 0.2 + 0.6 * random(seed, i, j, 1)) * cell;
    }

    private double z(long seed, int i, int j) {
        return (j + 0.2 + 0.6 * random(seed, i, j, 2)) * cell;
    }

    private Cells cells(long seed, int i, int j) {
        return cells.get(seed, i >> 4, j >> 4);
    }

    private static int in(int i, int j) {
        return (i & 15) << 4 | j & 15;
    }

    private static int code(int di, int dj) {
        return (di + 1) * 3 + dj + 1;
    }

    static int di(int code) {
        return code / 3 - 1;
    }

    static int dj(int code) {
        return code % 3 - 1;
    }

    double height(long seed, int i, int j) {
        Cells tile = cells(seed, i, j);
        double known = tile.height[in(i, j)];
        if(known != known) tile.height[in(i, j)] = known = ground(seed, x(seed, i, j), z(seed, i, j));
        return known;
    }

    /** The height of the water that is in the cell without the rivers, or below the world. */
    private double lake(long seed, int i, int j) {
        if(into == null) return DRY;
        Cells tile = cells(seed, i, j);
        double known = tile.lake[in(i, j)];
        if(known != known) tile.lake[in(i, j)] = known = read(into, seed, x(seed, i, j), z(seed, i, j));
        return known;
    }

    /** Where a river has arrived. */
    private boolean arrived(long seed, int i, int j) {
        return height(seed, i, j) <= sea || lake(seed, i, j) > DRY;
    }

    /** How high the water is where a river ends. */
    private double end(long seed, int i, int j) {
        double lake = lake(seed, i, j), height = height(seed, i, j);
        return lake > DRY ? lake : height > sea ? Math.floor(height - UNDER) : sea;
    }

    /** Whether water can go straight to a cell next to it. Of the two diagonals between four springs only one is a way, so none cross. */
    private boolean open(long seed, int i, int j, int di, int dj) {
        if(di == 0 || dj == 0) return true;
        int ai = Math.min(i, i + di), aj = Math.min(j, j + dj);
        double ax = x(seed, ai, aj), az = z(seed, ai, aj), bx = x(seed, ai + 1, aj), bz = z(seed, ai + 1, aj);
        double cx = x(seed, ai, aj + 1), cz = z(seed, ai, aj + 1), dx = x(seed, ai + 1, aj + 1), dz = z(seed, ai + 1, aj + 1);
        boolean ad = side(ax, az, dx, dz, bx, bz) * side(ax, az, dx, dz, cx, cz) < 0, bc = side(bx, bz, cx, cz, ax, az) * side(bx, bz, cx, cz, dx, dz) < 0;
        if(ad && bc) {
            ad = Math.abs(height(seed, ai, aj) - height(seed, ai + 1, aj + 1)) / far(ax - dx, az - dz) >=
                 Math.abs(height(seed, ai + 1, aj) - height(seed, ai, aj + 1)) / far(bx - cx, bz - cz);
        }
        return ad == (di == dj);
    }

    private static double side(double ax, double az, double bx, double bz, double x, double z) {
        return (bx - ax) * (z - az) - (bz - az) * (x - ax);
    }

    /** The steepest way down to a cell next to it, or NONE. */
    private int steepest(long seed, int i, int j) {
        double here = height(seed, i, j), hx = x(seed, i, j), hz = z(seed, i, j), best = 0;
        int found = NONE;
        for(int di = -1; di <= 1; di++) for(int dj = -1; dj <= 1; dj++) {
            if(di == 0 && dj == 0) continue;
            double fall = (here - height(seed, i + di, j + dj)) / far(x(seed, i + di, j + dj) - hx, z(seed, i + di, j + dj) - hz);
            if(fall > best && open(seed, i, j, di, dj)) {
                best = fall;
                found = code(di, dj);
            }
        }
        return found;
    }

    /** From a hollow, the steps through the lowest pass to a cell that is lower than it. Empty where there is no hollow or no way out. */
    private int[] out(long seed, int i, int j) {
        Cells tile = cells(seed, i, j);
        int[] known = tile.out[in(i, j)];
        if(known != null) return known;
        int[] best = NO_WAY;
        double here = height(seed, i, j);
        if(!arrived(seed, i, j) && steepest(seed, i, j) == NONE) {
            double least = PASS;
            int[] way = new int[FAR * 2];
            for(int qi = -FAR; qi <= FAR; qi++) for(int qj = -FAR; qj <= FAR; qj++) {
                if(height(seed, i + qi, j + qj) >= here) continue;
                int di = 0, dj = 0, steps = 0;
                double climbs = 0;
                // Straight to it, and it ends at the first lower one: everything before that is as high as the hollow or higher
                while(di != qi || dj != qj) {
                    int si = Integer.signum(qi - di), sj = Integer.signum(qj - dj);
                    if(si != 0 && sj != 0 && !open(seed, i + di, j + dj, si, sj)) {
                        if(Math.abs(qi - di) >= Math.abs(qj - dj)) sj = 0;
                        else si = 0;
                    }
                    way[steps++] = code(si, sj);
                    di += si;
                    dj += sj;
                    double height = height(seed, i + di, j + dj);
                    if(height < here) break;
                    climbs = Math.max(climbs, height - here);
                }
                double cost = climbs + steps * 1.5;
                if(cost < least) {
                    least = cost;
                    best = Arrays.copyOf(way, steps);
                }
            }
        }
        return tile.out[in(i, j)] = best;
    }

    /**
     * Which spring this one runs to, or NONE at the sea and in a hollow without a way out. The ways out of the hollows go first, the one
     * of the lowest hollow before the others. It always ends: along the ways the lowest hollow that they come from never gets higher.
     */
    int down(long seed, int i, int j) {
        Cells tile = cells(seed, i, j);
        int known = tile.down[in(i, j)];
        if(known != UNKNOWN) return known;
        int found = NONE;
        if(!arrived(seed, i, j)) {
            double lowest = Double.POSITIVE_INFINITY;
            for(int pi = i - FAR; pi <= i + FAR; pi++) for(int pj = j - FAR; pj <= j + FAR; pj++) {
                int[] way = out(seed, pi, pj);
                if(way.length == 0 || height(seed, pi, pj) >= lowest) continue;
                int wi = pi, wj = pj;
                for(int step : way) {
                    if(wi == i && wj == j) {
                        lowest = height(seed, pi, pj);
                        found = step;
                        break;
                    }
                    wi += di(step);
                    wj += dj(step);
                }
            }
            if(found == NONE) found = steepest(seed, i, j);
        }
        return tile.down[in(i, j)] = found;
    }

    /** How many springs come together in this one. */
    private double flow(long seed, int i, int j) {
        return flow(seed, i, j, 0);
    }

    private double flow(long seed, int i, int j, int steps) {
        // A land that rises for ever would have rivers without a beginning, and the server would look for it until it stops
        if(steps > MOST) throw new IllegalStateException("rivers: more than " + MOST * cell + " blocks up a river there is still no spring. The height given to it rises for ever; it needs hills and a sea.");
        Cells tile = cells(seed, i, j);
        double known = tile.flow[in(i, j)];
        if(known == known) return known;
        double flow = 1;
        for(int code = 0; code < 9; code++) if(arrives(seed, i, j, code)) flow += flow(seed, i + di(code), j + dj(code), steps + 1);
        return tile.flow[in(i, j)] = flow;
    }

    /** Whether the water of a cell next to it comes here. */
    private boolean arrives(long seed, int i, int j, int code) {
        return code != 4 && down(seed, i + di(code), j + dj(code)) == 8 - code;
    }

    // ---- the lines ----

    private double half(double flow) {
        return Math.max(1.1, wide * Math.sqrt(flow));
    }

    /** The way of a cell that has a next one, from the middle of it to the end of the river. */
    private Way way(long seed, int i, int j) {
        Cells tile = cells(seed, i, j);
        Way known = tile.way[in(i, j)];
        if(known != null) return known;
        int down = down(seed, i, j), ni = i + di(down), nj = j + dj(down);
        double[] x = new double[PIECES + 1], z = new double[PIECES + 1];
        curve(seed, i, j, ni, nj, x, z);
        double length = 0;
        for(int k = 0; k < PIECES; k++) length += far(x[k + 1] - x[k], z[k + 1] - z[k]);
        if(down(seed, ni, nj) == NONE) {
            return tile.way[in(i, j)] = new Way(length, end(seed, ni, nj));
        }
        Way next = way(seed, ni, nj);
        return tile.way[in(i, j)] = new Way(length + next.distance, next.end);
    }

    /** Round from the middle of the way to a spring to the middle of the way after it, or to the spring itself where the river ends. */
    private void curve(long seed, int i, int j, int ni, int nj, double[] x, double[] z) {
        double nx = x(seed, ni, nj), nz = z(seed, ni, nj), ax = (x(seed, i, j) + nx) / 2, az = (z(seed, i, j) + nz) / 2;
        int next = down(seed, ni, nj);
        double bx = next == NONE ? nx : (nx + x(seed, ni + di(next), nj + dj(next))) / 2, bz = next == NONE ? nz : (nz + z(seed, ni + di(next), nj + dj(next))) / 2;
        if(next == NONE) {
            nx = (ax + bx) / 2;
            nz = (az + bz) / 2;
        }
        curve(ax, az, nx, nz, bx, bz, x, z);
    }

    private static void curve(double ax, double az, double nx, double nz, double bx, double bz, double[] x, double[] z) {
        for(int k = 0; k < x.length; k++) {
            double t = (double) k / (x.length - 1), a = (1 - t) * (1 - t), n = 2 * t * (1 - t), b = t * t;
            x[k] = a * ax + n * nx + b * bx;
            z[k] = a * az + n * nz + b * bz;
        }
    }

    /** The water around a spring, or null when there is not enough of it. */
    Reach reach(long seed, int i, int j) {
        if(flow(seed, i, j) < from) return null;
        Cells tile = cells(seed, i, j);
        Reach known = tile.reach[in(i, j)];
        if(known != null) return known;

        int down = down(seed, i, j);
        double flow = flow(seed, i, j), distance = 0, end;
        if(down == NONE) {
            end = end(seed, i, j);
        } else {
            Way way = way(seed, i, j);
            distance = way.distance;
            end = way.end;
        }

        double rate = Double.POSITIVE_INFINITY, low = Double.POSITIVE_INFINITY, wide = half(flow);
        List<Line> lines = new ObjectArrayList<>();
        List<double[]> grounds = new ObjectArrayList<>();
        boolean spring = false;
        for(int code = 0; code < 9; code++) {
            if(!arrives(seed, i, j, code)) continue;
            int ui = i + di(code), uj = j + dj(code);
            Reach up = reach(seed, ui, uj);
            if(up == null) continue;
            double[] x = new double[PIECES + 1], z = new double[PIECES + 1];
            curve(seed, ui, uj, i, j, x, z);
            lines.add(line(seed, x, z, up.rate, up.low, distance, end, half(flow(seed, ui, uj)), wide, flow(seed, ui, uj), grounds));
        }
        if(lines.isEmpty()) {
            // A spring: from the place itself to the middle of the way down
            if(down == NONE) return tile.reach[in(i, j)] = new Reach(0, end, new Line[0], null);
            double x0 = x(seed, i, j), z0 = z(seed, i, j), x1 = (x0 + x(seed, i + di(down), j + dj(down))) / 2, z1 = (z0 + z(seed, i + di(down), j + dj(down))) / 2;
            double[] x = new double[PIECES + 1], z = new double[PIECES + 1];
            curve(x0, z0, (x0 + x1) / 2, (z0 + z1) / 2, x1, z1, x, z);
            lines.add(line(seed, x, z, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, distance, end, wide * 0.5, wide, flow, grounds));
            spring = true;
        }
        // They end at the same place, so at the same height: the lowest
        for(double[] last : grounds) {
            rate = Math.min(rate, last[0]);
            low = Math.min(low, last[1]);
        }
        double level = level(distance, rate, low, end);
        for(Line line : lines) line.level[PIECES] = level;
        // From the spring on they already run side by side
        for(int k = PIECES / 2; k < PIECES; k++) {
            double least = Double.POSITIVE_INFINITY;
            for(Line line : lines) least = Math.min(least, line.level[k]);
            for(Line line : lines) line.level[k] = least;
        }
        for(Line line : lines) {
            falls(seed, line);
        }
        Line cave = spring && random(seed, i, j, 20) < caves ? cave(seed, i, j, lines.getFirst()) : null;
        if(lines.size() == 1 && random(seed, i, j, 9) < forks && flow >= from * 1.5) arms(seed, i, j, down == NONE, lines);
        return tile.reach[in(i, j)] = new Reach(rate, low, lines.toArray(Line[]::new), cave);
    }

    /**
     * The way of the water inside of the mountain, to the place where the river begins. It goes to where the land is the highest behind it, and
     * there is none where the mountain does not cover it.
     */
    private Line cave(long seed, int i, int j, Line river) {
        double x0 = river.x[0], z0 = river.z[0], level = river.level[0], length = cell * (0.65 + 0.4 * random(seed, i, j, 21));
        // Not into the sea nor under the river itself
        if(level <= sea) return null;
        double dx = river.x[2] - x0, dz = river.z[2] - z0, l = far(dx, dz), best = INSIDE, bx = 0, bz = 0;
        for(int turn = 0; turn < 16; turn++) {
            double angle = (turn + random(seed, i, j, 22)) * Math.PI / 8, cos = Math.cos(angle), sin = Math.sin(angle);
            if((cos * dx + sin * dz) / l > 0.25) continue;
            double over = Double.POSITIVE_INFINITY;
            for(double t = 1; t > 0.4 && over > best; t -= 0.15) over = Math.min(over, ground(seed, x0 + cos * length * t, z0 + sin * length * t) - level - length * t * CALM);
            if(over > best) {
                best = over;
                bx = cos;
                bz = sin;
            }
        }
        if(best == INSIDE) return null;
        double sway = (random(seed, i, j, 23) - 0.5) * length * 0.35, turns = 1 + random(seed, i, j, 24);
        double[] x = new double[PIECES + 1], z = new double[PIECES + 1], levels = new double[PIECES + 1], half = new double[PIECES + 1];
        for(int k = 0; k <= PIECES; k++) {
            double t = 1 - (double) k / PIECES, side = Math.sin(Math.PI * turns * t) * Math.min(1, t * 2.5) * sway;
            x[k] = x0 + bx * length * t - bz * side;
            z[k] = z0 + bz * length * t + bx * side;
            half[k] = river.half[0] + Math.max(0, NARROW - river.half[0]) * Math.min(1, t * 5);
        }
        levels[PIECES] = level;
        for(int k = PIECES - 1; k >= 0; k--) levels[k] = levels[k + 1] + far(x[k + 1] - x[k], z[k + 1] - z[k]) * CALM;
        return line(x, z, levels, half, new double[PIECES], river.flow);
    }

    private static double level(double distance, double rate, double low, double end) {
        return Math.max(end, Math.max(end + distance * rate, low));
    }

    private Line line(long seed, double[] x, double[] z, double rate, double low, double after, double end, double first, double last, double flow, List<double[]> ends) {
        double[] distance = new double[PIECES + 1], level = new double[PIECES + 1], half = new double[PIECES + 1];
        distance[PIECES] = after;
        for(int k = PIECES - 1; k >= 0; k--) distance[k] = distance[k + 1] + far(x[k + 1] - x[k], z[k + 1] - z[k]);
        for(int k = 0; k <= PIECES; k++) {
            // The first one is the last of the way before
            if(k > 0 || rate == Double.POSITIVE_INFINITY) {
                double ground = ground(seed, x[k], z[k]);
                // In the water where it ends the river is as high as that
                if(into != null && read(into, seed, x[k], z[k]) > DRY) {
                    rate = 0;
                    low = end;
                } else if(distance[k] > 0) {
                    // Below the sea there is nothing to stand on: from there on the river is the sea
                    double over = ground < sea ? 0 : Math.min(LEAST, (ground + OVER - end) / distance[k]);
                    rate = Math.min(rate, Math.max(0, Math.max(over, (ground - UNDER - end) / distance[k])));
                }
                low = Math.min(low - (k == 0 ? 0 : (distance[k - 1] - distance[k]) * LEAST), ground - UNDER - CUT);
            }
            level[k] = level(distance[k], rate, low, end);
            double t = (double) k / PIECES;
            half[k] = first + (last - first) * t;
        }
        ends.add(new double[]{ rate, low });
        return line(x, z, level, half, new double[PIECES], flow);
    }

    private static Line line(double[] x, double[] z, double[] level, double[] half, double[] drop, double flow) {
        double most = Arrays.stream(half).max().orElse(0);
        return new Line(x, z, level, half, drop, flow, Arrays.stream(x).min().orElse(0) - most, Arrays.stream(z).min().orElse(0) - most,
            Arrays.stream(x).max().orElse(0) + most, Arrays.stream(z).max().orElse(0) + most);
    }

    /** Where the water has to go down a lot in a short way it does it at once, at the place where the ground does. */
    private void falls(long seed, Line line) {
        for(int k = 0; k < PIECES; k++) {
            double drop = line.level[k] - line.level[k + 1], length = far(line.x[k + 1] - line.x[k], line.z[k + 1] - line.z[k]);
            line.drop[k] = 0;
            if(drop < 3 || drop < length * STEEP) continue;
            double stretch = Math.min(length * STRETCH, drop * 0.3), at = 0.6;
            for(int step = 1; step < 6; step++) {
                double t = step * 0.1;
                double ground = ground(seed, line.x[k] + (line.x[k + 1] - line.x[k]) * t, line.z[k] + (line.z[k + 1] - line.z[k]) * t);
                if(ground < line.level[k] - stretch * t) {
                    at = t - 0.05;
                    break;
                }
            }
            line.drop[k] = at;
        }
    }

    /** A smaller stream that leaves the river and comes back to it further down, or at the sea spreads next to it. Its water is as high as the one of the river beside it. */
    private void arms(long seed, int i, int j, boolean mouth, List<Line> lines) {
        Line river = lines.getFirst();
        int count = mouth ? 2 : 1;
        double length = 0;
        for(int k = 0; k < PIECES; k++) length += far(river.x[k + 1] - river.x[k], river.z[k + 1] - river.z[k]);
        if(length < 60) return;
        for(int arm = 0; arm < count; arm++) {
            double side = random(seed, i, j, 10) < 0.5 == (arm == 0) ? 1 : -1, chance = random(seed, i, j, 11 + arm), size = 0.3 + 0.25 * random(seed, i, j, 13 + arm);
            double away = Math.min(length * 0.24, river.half[PIECES / 2] * 1.6 + 7 + chance * cell * 0.1);
            double[] x = new double[PIECES + 1], z = new double[PIECES + 1], half = new double[PIECES + 1];
            for(int k = 0; k <= PIECES; k++) {
                int a = Math.max(0, k - 1), b = Math.min(PIECES, k + 1);
                double dx = river.x[b] - river.x[a], dz = river.z[b] - river.z[a], l = far(dx, dz), t = (double) k / PIECES;
                double offset = side * away * (mouth ? Math.pow(t, 1.4) * 1.5 : Math.sin(Math.PI * t) * (1 + 0.25 * Math.sin(Math.PI * 4 * t + chance * 6)));
                x[k] = river.x[k] - dz / l * offset;
                z[k] = river.z[k] + dx / l * offset;
                half[k] = Math.max(1.1, river.half[k] * size);
            }
            lines.add(line(x, z, river.level, half, river.drop, river.flow * size * size));
        }
    }

    // ---- the columns ----

    private double[] square(long seed, int tx, int tz) {
        int minX = tx << 4, minZ = tz << 4;
        double middleX = minX + 8, middleZ = minZ + 8, reach = cell + bend * 1.25 + 12;
        List<Line> near = new ObjectArrayList<>(), under = new ObjectArrayList<>();
        int ci = (int) Math.floor(middleX / cell), cj = (int) Math.floor(middleZ / cell);
        for(int i = ci - 2; i <= ci + 2; i++) for(int j = cj - 2; j <= cj + 2; j++) {
            Reach found = reach(seed, i, j);
            if(found == null) continue;
            Line cave = found.cave;
            if(cave != null && middleX > cave.minX - reach && middleX < cave.maxX + reach && middleZ > cave.minZ - reach && middleZ < cave.maxZ + reach) under.add(cave);
            for(Line line : found.lines) {
                if(middleX > line.minX - reach && middleX < line.maxX + reach && middleZ > line.minZ - reach && middleZ < line.maxZ + reach) near.add(line);
            }
        }
        double[] out = new double[256 * OUT];
        double[] distance = new double[near.size()], level = new double[near.size()], valley = new double[near.size()];
        boolean[] beyond = new boolean[near.size()];
        for(int c = 0; c < 256; c++) {
            double x = minX + (c >> 4), z = minZ + (c & 15), px = x, pz = z;
            if(!near.isEmpty() || !under.isEmpty()) {
                px += bendX(seed, x, z);
                pz += bendZ(seed, x, z);
            }
            double best = cell, inside = cell;
            for(int n = 0; n < near.size(); n++) {
                find(seed, near.get(n), px, pz, x, z, n, distance, level, valley, beyond);
                best = Math.min(best, distance[n]);
                if(!beyond[n]) inside = Math.min(inside, distance[n]);
            }
            double height = 0, weights = 0, land = 0, lands = 0, flow = 0;
            for(int n = 0; n < near.size(); n++) {
                double d = distance[n];
                // Where one line follows another, the end of the first one says nothing about what is beside the second
                if(d < best + BESIDE && !(beyond[n] && inside < best + BESIDE)) {
                    double weight = best + BESIDE - d;
                    height += level[n] * weight;
                    weights += weight;
                    flow = Math.max(flow, near.get(n).flow);
                }
                double weight = 1 / Math.pow(Math.max(0, d) + 3, 3);
                land += valley[n] * weight;
                lands += weight;
            }
            boolean far = weights == 0 || best >= cell;
            out[c * OUT + DISTANCE] = best;
            out[c * OUT + LEVEL] = far ? -1000 : height / weights;
            out[c * OUT + FLOW] = far ? 0 : flow;
            out[c * OUT + VALLEY] = far ? -1000 : land / lands;
            under(under, px, pz, out, c * OUT);
        }
        return out;
    }

    /** The nearest water inside of the mountains. */
    private void under(List<Line> lines, double px, double pz, double[] out, int at) {
        double best = cell, level = -1000, spring = 0;
        for(Line line : lines) for(int k = 0; k < PIECES; k++) {
            double dx = line.x[k + 1] - line.x[k], dz = line.z[k + 1] - line.z[k], ox = px - line.x[k], oz = pz - line.z[k];
            double t = Math.clamp((ox * dx + oz * dz) / (dx * dx + dz * dz), 0.0, 1.0);
            double away = far(ox - dx * t, oz - dz * t) - (line.half[k] + (line.half[k + 1] - line.half[k]) * t);
            if(away >= best) continue;
            best = away;
            level = line.level[k] + (line.level[k + 1] - line.level[k]) * t;
            spring = 1 - (k + t) / PIECES;
        }
        out[at + CAVE] = best;
        out[at + CAVE_LEVEL] = level;
        out[at + SPRING] = spring;
    }

    private void find(long seed, Line line, double px, double pz, double x, double z, int n, double[] distance, double[] level, double[] valley, boolean[] beyond) {
        double best = Double.MAX_VALUE, along = 0;
        int piece = 0;
        for(int k = 0; k < PIECES; k++) {
            double dx = line.x[k + 1] - line.x[k], dz = line.z[k + 1] - line.z[k], ox = px - line.x[k], oz = pz - line.z[k];
            double t = (ox * dx + oz * dz) / (dx * dx + dz * dz), inside = Math.clamp(t, 0.0, 1.0);
            double away = far(ox - dx * inside, oz - dz * inside) - (line.half[k] + (line.half[k + 1] - line.half[k]) * inside);
            if(away < best) {
                best = away;
                piece = k;
                along = t;
            }
        }
        beyond[n] = piece == 0 && along < 0 || piece == PIECES - 1 && along > 1;
        double t = Math.clamp(along, 0.0, 1.0), a = line.level[piece], drop = a - line.level[piece + 1];
        distance[n] = best;
        valley[n] = a - drop * t;
        double at = line.drop[piece];
        if(at > 0) {
            double length = far(line.x[piece + 1] - line.x[piece], line.z[piece + 1] - line.z[piece]), stretch = Math.min(length * STRETCH, drop * 0.3);
            level[n] = a - stretch * t - (t + noise(seed, x / 7, z / 7, 7) * 1.6 / length > at ? drop - stretch : 0);
        } else level[n] = valley[n];
    }

    /** One of the numbers of the rivers, as a map of the file. */
    MapFunction map(String name, Stage stage, int what) {
        return new MapFunction(name, stage) {
            @Override
            double at(long seed, double x, double z) {
                return RiverNetwork.this.at(seed, x, z, what);
            }
        };
    }
}
