package com.dfsek.terra.bukkit.preview;

import java.awt.image.BufferedImage;
import java.util.stream.IntStream;


/** Pictures of a {@link PreviewWorld}, as close to the game as rays through the blocks get: models, textures, colors, fog, shadows. */
final class Camera {
    private double[] SUN = unit(0.45, 0.8, 0.3);
    private double[] SHADE = { 0.5, 1, 0.8, 0.8, 0.62, 0.62 };

    private final PreviewWorld world;
    private final Models models;
    private final Look look;
    private final Models.Texture water, lava;
    /** Highest block that hides the sky, by column. */
    private final int[] roof;
    /** No sun: the inside of the ground, where everything is shown as with a torch in the hand. */
    private boolean bright;
    /** The least light there is. */
    private double least;

    Camera(PreviewWorld world, Models models, Look look) {
        this.world = world;
        this.models = models;
        this.look = look;
        this.water = models.texture("block/water_still");
        this.bright = world.cave;
        this.lava = models.texture("block/lava_still");
        this.roof = world.highest(States.OCCLUDES);
        this.side = (world.size + 7) / 8;
        this.cells = new byte[side * side * ((world.maxY - world.minY + 7) / 8)];
        IntStream.range(0, cells.length / (side * side)).parallel().forEach(level -> {
            for(int y = level * 8; y < Math.min(level * 8 + 8, world.maxY - world.minY); y++) for(int z = 0; z < world.size; z++) {
                int from = (y * world.size + z) * world.size, to = (level * side + (z >> 3)) * side;
                for(int x = 0; x < world.size; x++) {
                    int flags = States.flags(world.blocks[from + x]);
                    if(flags != States.AIR) cells[to + (x >> 3)] |= (byte) ((flags & States.HIDES) != 0 ? SOME | HIDING : SOME);
                }
            }
        });
        int any = world.minY - 1, hiding = world.minY - 1;
        for(int i = 0; i < cells.length; i++) {
            int top = Math.min(world.maxY - 1, world.minY + i / (side * side) * 8 + 7);
            if(cells[i] != 0) any = top;
            if((cells[i] & HIDING) != 0) hiding = top;
        }
        this.anyTop = any;
        this.hidingTop = hiding;
    }

    /** Lights what the sky does not. */
    Camera torch() {
        least = 0.62;
        return this;
    }

    /** What is in each cube of 8 blocks: rays go through the empty ones, most of the picture, without looking at their blocks. */
    private final byte[] cells;
    private static final int SOME = 1, HIDING = 2;
    private final int side, anyTop, hidingTop;

    private int cell(int x, int y, int z) {
        return cells[((y - world.minY >> 3) * side + (z >> 3)) * side + (x >> 3)];
    }

    private static double[] unit(double x, double y, double z) {
        double length = Math.sqrt(x * x + y * y + z * z);
        return new double[]{ x / length, y / length, z / length };
    }

    private double shadows = 42;
    /** Colours by column where the picture has more than one biome. */
    private Look[] looks;
    
    Camera colors(Look[] looks) {
        this.looks = looks;
        return this;
    }
    
    /** Where the sun is, as a direction. */
    Camera sun(double x, double y, double z) {
        SUN = unit(x, y, z);
        // Sides in the sun are bright and the others have only the light of the sky.
        double[][] sides = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 } };
        for(int i = 0; i < 6; i++) SHADE[i] = 0.5 + 0.72 * Math.max(0, sides[i][0] * SUN[0] + sides[i][1] * SUN[1] + sides[i][2] * SUN[2]);
        SHADE[1] += 0.06;
        shadows = 110;
        return this;
    }
    
    private Look tint(int x, int z) {
        return looks == null || x < 0 || z < 0 || x >= world.size || z >= world.size ? look : looks[x + z * world.size];
    }
    
    /** What a player would see. The fog hides where the generated square ends. */
    BufferedImage perspective(double[] eye, double[] target, double fov, int width, int height, double fogStart, double fogEnd) {
        double[] f = unit(target[0] - eye[0], target[1] - eye[1], target[2] - eye[2]);
        double[] r = unit(-f[2], 0, f[0]);
        double[] u = { r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0] };
        double zoom = Math.tan(Math.toRadians(fov) / 2);
        return image(width, height, (px, py, lights) -> {
            double a = (px * 2 / width - 1) * zoom * width / height, b = (1 - py * 2 / height) * zoom;
            double[] direction = unit(f[0] + r[0] * a + u[0] * b, f[1] + r[1] * a + u[1] * b, f[2] + r[2] * a + u[2] * b);
            return cast(eye[0], eye[1], eye[2], direction, fogStart, fogEnd, 2 * zoom / height, lights);
        });
    }

    BufferedImage top(int width, int height) {
        double step = Math.max((double) world.size / width, (double) world.size / height);
        double x0 = world.size / 2.0 - width * step / 2, z0 = world.size / 2.0 - height * step / 2;
        double[] down = { 1e-9, -1, 1e-9 };
        return image(width, height, (px, py, lights) -> {
            double x = x0 + px * step, z = z0 + py * step;
            return x < 0 || z < 0 || x >= world.size || z >= world.size ? 0x202020 : cast(x, world.maxY - 0.01, z, down, 1e9, 2e9, 0, lights);
        });
    }

    /** The world cut through the middle, seen from the side. */
    BufferedImage section(int width, int height, int bottom, int top) {
        double step = Math.max((double) world.size / width, (double) (top - bottom) / height);
        double x0 = world.size / 2.0 - width * step / 2;
        double[] south = { 1e-9, 1e-9, 1 };
        bright = true; // what is cut is inside the ground, where no light gets
        BufferedImage image = image(width, height, (px, py, lights) -> {
            double x = x0 + px * step, y = top - py * step;
            if(x < 0 || x >= world.size || y < world.minY || y >= world.maxY) return 0x202020;
            return cast(x, y, world.size / 2.0 + 1e-6, south, 10, 40, 0, lights);
        });
        bright = world.cave;
        return image;
    }

    private interface Pixel {
        int color(double x, double y, Lights lights);
    }

    /** The light of the sides seen last: pixels next to each other mostly show the same block. */
    private static final class Lights {
        private final long[] of = new long[512];
        private final double[] light = new double[512];
    }

    private static BufferedImage image(int width, int height, Pixel pixel) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        int[] pixels = ((java.awt.image.DataBufferInt) image.getRaster().getDataBuffer()).getData();
        IntStream.range(0, height).parallel().forEach(y -> {
            Lights lights = new Lights();
            for(int x = 0; x < width; x++) {
                int a = pixel.color(x + 0.25, y + 0.25, lights), b = pixel.color(x + 0.75, y + 0.75, lights);
                pixels[y * width + x] = ((a & 0xFEFEFE) >> 1) + ((b & 0xFEFEFE) >> 1);
            }
        });
        return image;
    }

    private boolean hides(int x, int y, int z) {
        if(x < 0 || z < 0 || x >= world.size || z >= world.size || y < world.minY || y > hidingTop) return false;
        return (cell(x, y, z) & HIDING) != 0 && (States.flags(world.blocks[((y - world.minY) * world.size + z) * world.size + x]) & States.HIDES) != 0;
    }

    /** How far one sees from a place, up to {@code limit}. Plants don't count, leaves do. */
    double sight(double x, double y, double z, double[] d, double limit) {
        for(double t = 0; t < limit; t += 0.5) {
            if(hides((int) Math.floor(x + d[0] * t), (int) Math.floor(y + d[1] * t), (int) Math.floor(z + d[2] * t))) return t;
        }
        return limit;
    }

    private static final class Hit {
        private double t;
        private int color, face;
        private boolean tinted;
    }

    /** The light that arrives from a direction, until nothing more gets through. */
    private static final class Ray {
        private double r, g, b, left = 1;

        private void add(double part, double red, double green, double blue) {
            r += left * part * red;
            g += left * part * green;
            b += left * part * blue;
            left -= left * part;
        }

        private void add(double part, int color) {
            add(part, color >> 16 & 255, color >> 8 & 255, color & 255);
        }

        private int color() {
            return pack(r, g, b);
        }
    }

    private int cast(double ox, double oy, double oz, double[] d, double fogStart, double fogEnd, double pixel, Lights lights) {
        Ray ray = new Ray();
        Hit hit = new Hit();
        int x = (int) Math.floor(ox), y = (int) Math.floor(oy), z = (int) Math.floor(oz);
        int sx = d[0] > 0 ? 1 : -1, sy = d[1] > 0 ? 1 : -1, sz = d[2] > 0 ? 1 : -1;
        double ix = Math.abs(1 / d[0]), iy = Math.abs(1 / d[1]), iz = Math.abs(1 / d[2]);
        double tx = (d[0] > 0 ? x + 1 - ox : ox - x) * ix, ty = (d[1] > 0 ? y + 1 - oy : oy - y) * iy, tz = (d[2] > 0 ? z + 1 - oz : oz - z) * iz;
        double t = 0;
        boolean diving = (world.flags(x, y, z) & States.WATER) != 0, wet = diving;
        int size = world.size, minY = world.minY;
        while(t <= fogEnd) {
            if(sx > 0 ? x >= world.size : x < 0) break;
            if(sz > 0 ? z >= world.size : z < 0) break;
            if(sy > 0 ? y >= world.maxY : y < world.minY) break;
            if(y > anyTop && sy > 0) break;
            char state;
            int flags;
            if(x >= 0 && z >= 0 && x < size && z < size && y >= minY && y <= anyTop && cell(x, y, z) != 0
                && ((flags = States.flags(state = world.blocks[((y - minY) * size + z) * size + x])) & States.AIR) == 0) {
                double next = Math.min(tx, Math.min(ty, tz));
                if((flags & States.FLUID) != 0) {
                    if((flags & States.WATER) == 0) {
                        ray.add(fog(t, fogStart, fogEnd), background(d));
                        ray.add(1, lava.at(frac(ox + d[0] * t), frac(oz + d[2] * t), level(t, pixel)));
                        return ray.color();
                    }
                    if(!wet) {
                        double at = t, height = oy + d[1] * t;
                        double top = y + States.waterTop(state);
                        if((world.flags(x, y + 1, z) & States.FLUID) == 0 && height > top && d[1] < 0) at = t + (height - top) / -d[1];
                        if(at < next) {
                            int color = water.at(frac(ox + d[0] * at), frac(oz + d[2] * at), level(t, pixel));
                            double light = light(x, y, z, 1, lights) / 255.0, f = fog(at, fogStart, fogEnd), part = 0.62;
                            int far = background(d);
                            ray.add(part, (color >> 16 & 255) * (look.water >> 16 & 255) * light * (1 - f) + (far >> 16 & 255) * f,
                                (color >> 8 & 255) * (look.water >> 8 & 255) * light * (1 - f) + (far >> 8 & 255) * f,
                                (color & 255) * (look.water & 255) * light * (1 - f) + (far & 255) * f);
                            wet = true;
                        }
                    }
                    if(wet) ray.add(1 - Math.exp(-(next - t) * (diving ? 0.045 : 0.16)), look.waterFog);
                    if(ray.left < 0.02) return ray.color();
                }
                hit.t = Double.MAX_VALUE;
                Models.Model model = models.of(state);
                for(Models.Part part : model.parts()) intersect(part, ox - x, oy - y, oz - z, d, t - 1e-7, level(t, pixel), hit);
                if(hit.t != Double.MAX_VALUE) {
                    double light = model.light() ? 1.05 : light(x, y, z, hit.face, lights) * SHADE[hit.face];
                    int tint = !hit.tinted ? 0xFFFFFF : switch(model.tint()) {
                        case GRASS -> tint(x, z).grass;
                        case FOLIAGE -> tint(x, z).foliage;
                        case DRY_FOLIAGE -> tint(x, z).dryFoliage;
                        case FIXED -> model.fixed();
                        case NONE -> 0xFFFFFF;
                    };
                    ray.add(fog(hit.t, fogStart, fogEnd), background(d));
                    ray.add(1, (hit.color >> 16 & 255) * (tint >> 16 & 255) / 255.0 * light, (hit.color >> 8 & 255) * (tint >> 8 & 255) / 255.0 * light,
                        (hit.color & 255) * (tint & 255) / 255.0 * light);
                    return ray.color();
                }
            }
            if(tx < ty && tx < tz) { t = tx; tx += ix; x += sx; }
            else if(ty < tz) { t = ty; ty += iy; y += sy; }
            else { t = tz; tz += iz; z += sz; }
        }
        ray.add(1, background(d));
        return ray.color();
    }

    private static double frac(double value) {
        return value - Math.floor(value);
    }

    private static int level(double t, double pixel) {
        double texels = t * pixel * 16;
        return texels < 1.2 ? 0 : texels < 2.4 ? 1 : texels < 4.8 ? 2 : texels < 9.6 ? 3 : 4;
    }

    private static double fog(double t, double start, double end) {
        double f = Math.clamp((t - start) / (end - start), 0.0, 1.0);
        return f * f * (3 - 2 * f);
    }

    private static int pack(double r, double g, double b) {
        return Math.clamp((int) r, 0, 255) << 16 | Math.clamp((int) g, 0, 255) << 8 | Math.clamp((int) b, 0, 255);
    }

    /** Fog at the horizon, sky above. */
    private int background(double[] d) {
        if(world.cave) return look.fog;
        double up = Math.clamp(d[1] * 2.4, 0.0, 1.0);
        up = up * (2 - up);
        return pack((look.fog >> 16 & 255) * (1 - up) + (look.sky >> 16 & 255) * up, (look.fog >> 8 & 255) * (1 - up) + (look.sky >> 8 & 255) * up,
            (look.fog & 255) * (1 - up) + (look.sky & 255) * up);
    }

    /** Sun, shadow and how much sky there is, in front of the side that is seen. */
    private double light(int x, int y, int z, int face, Lights lights) {
        if(bright) return 1.1;
        long of = (((long) (y - world.minY) * world.size + z) * world.size + x) * 6 + face + 1;
        int slot = (int) (of * 0x9E3779B97F4A7C15L >>> 55);
        if(lights.of[slot] == of) return lights.light[slot];
        lights.of[slot] = of;
        return lights.light[slot] = Math.max(least, light(x, y, z, face));
    }

    private double light(int x, int y, int z, int face) {
        int nx = x + (face == 4 ? -1 : face == 5 ? 1 : 0), ny = y + (face == 0 ? -1 : face == 1 ? 1 : 0), nz = z + (face == 2 ? -1 : face == 3 ? 1 : 0);
        int covered = roof[Math.clamp(nx, 0, world.size - 1) + Math.clamp(nz, 0, world.size - 1) * world.size] - ny;
        double sky = covered <= 0 ? 1 : Math.max(0.34, 0.86 - covered * 0.045);
        for(double t = 0.6; t < shadows; t += 0.8) {
            int py = (int) Math.floor(ny + 0.5 + SUN[1] * t);
            if(py > hidingTop && SUN[1] > 0) break;
            if(hides((int) Math.floor(nx + 0.5 + SUN[0] * t), py, (int) Math.floor(nz + 0.5 + SUN[2] * t))) return sky * 0.66;
        }
        return sky;
    }

    private static void intersect(Models.Part part, double ox, double oy, double oz, double[] d, double start, int level, Hit hit) {
        double[] o = { ox, oy, oz }, v = d.clone();
        // The block is turned, so the ray turns the other way.
        for(int turn = part.turnY(); turn > 0; turn -= 90) {
            double q = o[0] - 0.5;
            o[0] = o[2];
            o[2] = 0.5 - q;
            q = v[0];
            v[0] = v[2];
            v[2] = -q;
        }
        for(int turn = part.turnX(); turn > 0; turn -= 90) {
            double q = o[1];
            o[1] = 1 - o[2];
            o[2] = q;
            q = v[1];
            v[1] = -v[2];
            v[2] = q;
        }
        for(Models.Box box : part.boxes()) {
            if(box.axis() < 0 || box.angle() == 0) box(box, o, v, start, level, hit);
            else box(box, turn(box, o, true), turn(box, v, false), start, level, hit);
        }
    }

    private static double[] turn(Models.Box box, double[] v, boolean point) {
        double sin = Math.sin(-box.angle()), cos = Math.cos(-box.angle()), scale = 1 / box.scale();
        // Counterclockwise, looking from the positive side of the axis.
        int i = (box.axis() + 1) % 3, j = (box.axis() + 2) % 3;
        double[] c = point ? box.origin() : new double[3], out = v.clone();
        double a = v[i] - c[i], b = v[j] - c[j];
        out[i] = (a * cos - b * sin) * scale + c[i];
        out[j] = (a * sin + b * cos) * scale + c[j];
        return out;
    }

    private static void box(Models.Box box, double[] o, double[] d, double start, int level, Hit hit) {
        double near = Double.NEGATIVE_INFINITY, far = Double.POSITIVE_INFINITY;
        int in = -1, out = -1;
        for(int axis = 0; axis < 3; axis++) {
            double low = box.from()[axis], high = box.to()[axis];
            if(Math.abs(d[axis]) < 1e-12) {
                if(o[axis] < low || o[axis] > high) return;
                continue;
            }
            double a = (low - o[axis]) / d[axis], b = (high - o[axis]) / d[axis];
            int lowFace = axis == 0 ? 4 : axis == 1 ? 0 : 2, highFace = lowFace + 1;
            if(a > b) {
                double q = a;
                a = b;
                b = q;
                lowFace++;
                highFace--;
            }
            if(a > near) {
                near = a;
                in = lowFace;
            }
            if(b < far) {
                far = b;
                out = highFace;
            }
        }
        if(near > far + 1e-9) return;
        if(near >= start && sample(box, in, o, d, near, level, hit)) return;
        if(far >= start) sample(box, out, o, d, far, level, hit);
    }

    private static double part(double value, double from, double to) {
        return (value - from) / Math.max(1e-9, to - from);
    }

    private static boolean sample(Models.Box box, int side, double[] o, double[] d, double t, int level, Hit hit) {
        if(side < 0 || t > hit.t + 1e-9) return false;
        Models.Face face = box.faces()[side];
        if(face == null) return false;
        double x = part(o[0] + d[0] * t, box.from()[0], box.to()[0]), y = part(o[1] + d[1] * t, box.from()[1], box.to()[1]), z = part(o[2] + d[2] * t, box.from()[2], box.to()[2]);
        double u = switch(side) {
            case 2 -> 1 - x;
            case 4 -> z;
            case 5 -> 1 - z;
            default -> x;
        };
        double v = side == 0 ? 1 - z : side == 1 ? z : 1 - y;
        for(int turn = 0; turn < face.turn(); turn++) {
            double q = u;
            u = v;
            v = 1 - q;
        }
        int color = face.texture().at(face.u0() + (face.u1() - face.u0()) * u, face.v0() + (face.v1() - face.v0()) * v, level);
        if(color >>> 24 < 100) return false;
        hit.t = t;
        hit.color = color;
        hit.face = side;
        hit.tinted = face.tinted();
        return true;
    }
}
