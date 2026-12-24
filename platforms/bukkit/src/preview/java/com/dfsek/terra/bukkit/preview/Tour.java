package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.world.biome.Biome;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;


/**
 * {@code *x,z[,chunks[,photos]]}: looks for what is wrong in the landscape around a place, and photographs the worst of each kind from all
 * sides, from above, as a player, and cut with a ruler.
 * {@code =x,z,chunks,direction,up,down,fov|NAME:stone*5,andesite*2|...}: the same view with other rock, to choose before building.
 */
final class Tour {
    private static final int W = 640, H = 360;
    private static final Set<String> SOIL = Set.of("grass_block", "dirt", "podzol", "coarse_dirt", "rooted_dirt", "moss_block", "mud", "sand", "red_sand", "gravel", "clay", "snow_block", "bedrock");

    private Tour() {
    }

    /** A square of the world, with its plants, and what is on every column. */
    record Scene(PreviewWorld world, String[] biomes, Look[] looks, String water) {
        Camera camera(Models models, int x, int z) {
            return new Camera(world, models, looks[x + z * world.size]).colors(looks);
        }
    }

    /** The last one, for the next question about the same place. */
    private static Scene last;
    private static String lastIs;

    static void forget() {
        last = null;
        lastIs = null;
    }

    /** The biome of the ground of every column. */
    static Biome[] biomes(PreviewWorld world, com.dfsek.terra.api.world.biome.generation.BiomeProvider provider, long seed) {
        Biome[] found = new Biome[world.size * world.size];
        java.util.stream.IntStream.range(0, world.size).parallel().forEach(z -> {
            for(int x = 0, i = z * world.size; x < world.size; x++, i++) found[i] = provider.getBiome(world.minX + x, world.ground[i], world.minZ + z, seed);
        });
        return found;
    }

    static Scene scene(ConfigPack pack, long seed, int minX, int minZ, int chunks, boolean plants) throws Exception {
        String is = minX + " " + minZ + " " + chunks + " " + plants;
        if(is.equals(lastIs)) return last;
        forget();
        var provider = pack.getBiomeProvider();
        var world = new PreviewWorld(pack, provider, seed, minX, minZ, chunks, -64, PreviewWorld.top(pack), null);
        world.generate(plants);
        Main.step("generated " + world.size + " blocks");
        Biome[] at = biomes(world, provider, seed);
        String[] biomes = new String[at.length];
        Look[] looks = new Look[at.length];
        Map<Biome, Look> known = new HashMap<>();
        for(int i = 0; i < at.length; i++) {
            biomes[i] = at[i].getID();
            looks[i] = known.get(at[i]);
            if(looks[i] == null) known.put(at[i], looks[i] = new Look(pack, at[i]));
        }
        last = new Scene(world, biomes, looks, WaterCheck.check(world));
        lastIs = is;
        Main.step("checked the water");
        return last;
    }

    static Map<String, Object> inspect(ConfigPack pack, Models models, long seed, String arguments, Path out) throws Exception {
        String[] a = arguments.split(",");
        int x = Integer.parseInt(a[0]), z = Integer.parseInt(a[1]), chunks = a.length > 2 ? Integer.parseInt(a[2]) : 56, photos = a.length > 3 ? Integer.parseInt(a[3]) : 6;
        Scene scene = scene(pack, seed, Math.floorDiv(x, 16) - chunks / 2, Math.floorDiv(z, 16) - chunks / 2, chunks, true);
        PreviewWorld world = scene.world;
        Camera camera = scene.camera(models, world.size / 2, world.size / 2);
        var map = camera.top(world.size, world.size);
        var inspector = new Inspector(world, scene.biomes);
        List<Inspector.Place> places = inspector.places(map);
        List<Map<String, String>> notes = new ArrayList<>();
        String moves = scene.water;
        Main.step("inspected");
        notes.add(Main.note(moves.startsWith("OK") ? "OK" : "FAIL", "water that would flow: " + (moves.startsWith("OK") ? "none" : moves)));
        notes.add(Vanilla.structures(pack));
        String run = WaterRun.check(world);
        Main.step("let the water run");
        if(run != null) notes.add(Main.note(run.startsWith("OK") ? "OK" : "FAIL", "the water of the game in the rivers: " + (run.startsWith("OK") ? run.substring(3) : run)));
        Map<String, Integer> share = new HashMap<>();
        for(String biome : scene.biomes) share.merge(biome, 1, Integer::sum);
        notes.add(Main.note("OK", "looked at: " + String.join(", ", share.entrySet().stream().sorted((p, q) -> q.getValue() - p.getValue()).map(e -> e.getKey() + " " + Math.round(e.getValue() * 100.0 / scene.biomes.length) + "%").toList())));
        int number = 0;
        for(var place : places) {
            String where = " at " + (world.minX + place.x()) + " " + place.y() + " " + (world.minZ + place.z()) + " in " + scene.biomes[place.x() + place.z() * world.size];
            String image = "";
            if(number < photos) {
                Path file = out.resolve("tour-" + x + "-" + z + "-" + ++number + ".png");
                Pictures.write(tour(scene, camera, map, place, place.rule() + ": " + place.text() + where), file);
                Main.step("photographed " + place.rule());
                image = " -> " + file.getFileName();
            }
            notes.add(Main.note(place.wrong() ? "FAIL" : "OK", place.rule() + ": " + place.text() + where + image));
        }
        if(places.stream().noneMatch(Inspector.Place::wrong)) notes.add(Main.note("OK", "nothing wrong found by the rules. They know nothing about beauty: look at the photos"));
        return Map.of("notes", notes, "image", out.toAbsolutePath().toString());
    }

    private static BufferedImage tour(Scene scene, Camera camera, BufferedImage map, Inspector.Place place, String title) {
        PreviewWorld world = scene.world;
        var sheet = new BufferedImage(W * 3, H * 3 + 30, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
        g.setColor(place.wrong() ? new Color(0xFF7A6B) : new Color(0x9BE38A));
        g.drawString(title, 10, 21);
        double tx = place.x() + 0.5, ty = place.y() + 0.5, tz = place.z() + 0.5;
        double far = Math.clamp(place.reach() * 1.25, 42, 130);
        // The front is the side with the lowest ground
        double front = 0, lowest = Double.MAX_VALUE;
        for(int i = 0; i < 16; i++) {
            double turn = i * Math.PI / 8, sum = 0;
            for(int d = 10; d <= far; d += 10) sum += ground(world, tx + Math.cos(turn) * d, tz + Math.sin(turn) * d);
            if(sum < lowest) {
                lowest = sum;
                front = turn;
            }
        }
        String[] names = { "front", "right", "behind", "left" };
        int[][] cells = { { 0, 0 }, { 1, 0 }, { 2, 0 }, { 0, 1 } };
        for(int i = 0; i < 4; i++) {
            double turn = front + i * Math.PI / 2, ex = tx + Math.cos(turn) * far, ez = tz + Math.sin(turn) * far;
            draw(g, scene, camera, eye(scene, camera, ex, ez, ty, tx, tz, far), new double[]{ tx, ty, tz }, 55, cells[i], names[i]);
        }
        draw(g, scene, camera, new double[]{ tx + Math.cos(front) * far * 0.45, ty + far * 1.15, tz + Math.sin(front) * far * 0.45 }, new double[]{ tx, ty - 6, tz }, 55, new int[]{ 1, 1 }, "from above");
        double px = tx + Math.cos(front + 0.35) * far * 0.6, pz = tz + Math.sin(front + 0.35) * far * 0.6;
        draw(g, scene, camera, new double[]{ inside(world, px), Math.max(ground(world, px, pz), 62) + 2.7, inside(world, pz) }, new double[]{ tx, ty, tz }, 70, new int[]{ 2, 1 }, "as a player");
        profile(g, scene, place, front, 0, 2, "cut across, " + "a line every 10 blocks");
        profile(g, scene, place, front + Math.PI / 2, 1, 2, "cut the other way");
        // Where it is, on the map
        int half = 90, mx = Math.clamp(place.x(), half, world.size - half), mz = Math.clamp(place.z(), half, world.size - half);
        g.drawImage(map.getSubimage(mx - half, mz - half, half * 2, half * 2), W * 2 + (W - H) / 2, H * 2 + 30, H, H, null);
        g.setColor(Color.RED);
        int cx = W * 2 + (W - H) / 2 + (place.x() - mx + half) * H / (half * 2), cy = H * 2 + 30 + (place.z() - mz + half) * H / (half * 2);
        g.drawOval(cx - 12, cy - 12, 24, 24);
        g.dispose();
        return sheet;
    }

    private static double inside(PreviewWorld world, double v) {
        return Math.clamp(v, 1.5, world.size - 1.5);
    }

    private static int ground(PreviewWorld world, double x, double z) {
        return world.ground[Math.clamp((int) x, 0, world.size - 1) + Math.clamp((int) z, 0, world.size - 1) * world.size];
    }

    /** Goes up until the place can be seen: a photo of a tree or of the inside of a mountain helps nobody. */
    private static double[] eye(Scene scene, Camera camera, double x, double z, double y, double tx, double tz, double far) {
        PreviewWorld world = scene.world;
        x = inside(world, x);
        z = inside(world, z);
        double low = Math.max(Math.max(ground(world, x, z), 62) + 4, y - far * 0.35);
        double best = low, seen = -1;
        for(double up = 0; up <= far * 1.3; up += 6) {
            double dx = tx - x, dy = y - low - up, dz = tz - z, length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double sight = camera.sight(x, low + up, z, new double[]{ dx / length, dy / length, dz / length }, length - 4) / length;
            if(sight > seen + 0.05) {
                seen = sight;
                best = low + up;
            }
            if(sight > 0.9) break;
        }
        return new double[]{ x, Math.min(best, world.maxY - 2), z };
    }

    private static void draw(Graphics2D g, Scene scene, Camera camera, double[] eye, double[] target, double fov, int[] cell, String name) {
        eye[0] = inside(scene.world, eye[0]);
        eye[2] = inside(scene.world, eye[2]);
        eye[1] = Math.min(eye[1], scene.world.maxY - 2);
        double dx = eye[0] - target[0], dz = eye[2] - target[2], length = Math.max(1, Math.hypot(dx, dz));
        // The sun comes from behind the shoulder, whatever the side
        camera.sun(dx / length * 0.6 - dz / length * 0.5, 0.75, dz / length * 0.6 + dx / length * 0.5);
        g.drawImage(camera.perspective(eye, target, fov, W, H, 300, 1600), cell[0] * W, cell[1] * H + 30, null);
        label(g, name, cell[0], cell[1]);
    }

    private static void label(Graphics2D g, String name, int column, int row) {
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRect(column * W, row * H + 30, g.getFontMetrics().stringWidth(name) + 16, 24);
        g.setColor(Color.WHITE);
        g.drawString(name, column * W + 8, row * H + 47);
    }

    /** The ground cut along a line, with heights: how large things really are. */
    private static void profile(Graphics2D g, Scene scene, Inspector.Place place, double turn, int column, int row, String name) {
        PreviewWorld world = scene.world;
        int left = column * W, top = row * H + 30, wide = 150;
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for(int d = -wide; d <= wide; d++) {
            int y = Math.max(ground(world, place.x() + Math.cos(turn) * d, place.z() + Math.sin(turn) * d), 40);
            low = Math.min(low, y);
            high = Math.max(high, y);
        }
        low -= 12;
        high += 14;
        double step = Math.max((double) wide * 2 / W, (double) (high - low) / H);
        g.setColor(new Color(0xBFD8E6));
        g.fillRect(left, top, W, H);
        for(int px = 0; px < W; px++) {
            double d = (px - W / 2.0) * step;
            int x = (int) (place.x() + Math.cos(turn) * d), z = (int) (place.z() + Math.sin(turn) * d);
            if(x < 0 || z < 0 || x >= world.size || z >= world.size) continue;
            for(int py = 0; py < H; py++) {
                BlockState state = world.local(x, (int) Math.floor(low + (H - py) * step), z);
                if(state.isAir()) continue;
                int color = !state.getFluidState().isEmpty() ? 0x3A86C8 : state.getMapColor(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).col;
                g.setColor(new Color(color));
                g.fillRect(left + px, top + py, 1, 1);
            }
        }
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        for(int y = low / 10 * 10; y < high; y += 10) {
            int py = top + H - (int) ((y - low) / step);
            if(py < top + 26 || py > top + H) continue;
            g.setColor(new Color(0, 0, 0, y % 50 == 0 ? 110 : 35));
            g.drawLine(left, py, left + W, py);
            if(y % 20 == 0) {
                g.setColor(Color.BLACK);
                g.drawString("" + y, left + W - 28, py - 2);
            }
        }
        // A player, to compare
        int stand = ground(world, place.x() + Math.cos(turn) * -wide * 0.8, place.z() + Math.sin(turn) * -wide * 0.8);
        g.setColor(Color.MAGENTA);
        g.fillRect(left + W / 2 - (int) (wide * 0.8 / step), top + H - (int) ((stand + 3 - low) / step), Math.max(2, (int) (0.6 / step)), Math.max(4, (int) (1.8 / step)));
        label(g, name, column, row);
    }

    // ---------------------------------------------------------------- other rock

    static Map<String, Object> samples(ConfigPack pack, Models models, long seed, String arguments, Path out) throws Exception {
        String[] parts = arguments.split("\\|"), a = parts[0].split(",");
        double x = Double.parseDouble(a[0]), z = Double.parseDouble(a[1]);
        int chunks = Integer.parseInt(a[2]);
        double yaw = Math.toRadians(Double.parseDouble(a[3])), up = Double.parseDouble(a[4]), pitch = Math.toRadians(Double.parseDouble(a[5])), fov = Double.parseDouble(a[6]);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), size = chunks * 16, back = 0.46 / Math.max(Math.abs(fx), Math.abs(fz));
        Scene scene = scene(pack, seed, (int) Math.floor((x + fx * size * back - size / 2) / 16), (int) Math.floor((z + fz * size * back - size / 2) / 16), chunks, true);
        PreviewWorld world = scene.world;
        Camera camera = scene.camera(models, world.size / 2, world.size / 2);
        double ex = inside(world, x - world.minX), ez = inside(world, z - world.minZ), ey = Math.max(ground(world, ex, ez), 62) + up;
        double[] target = { ex + fx * Math.cos(pitch), ey - Math.sin(pitch), ez + fz * Math.cos(pitch) };
        // By number of block, so that nobody asks the same about millions of them
        boolean[] rocky = new boolean[States.count()];
        for(int id = 1; id < rocky.length; id++) {
            BlockState state = States.of((char) id);
            rocky[id] = state.canOcclude() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !SOIL.contains(Inspector.name(state));
        }
        int from = (45 - world.minY) * world.size * world.size;
        int[] rock = java.util.stream.IntStream.range(from, world.blocks.length).parallel().filter(i -> rocky[world.blocks[i]]).toArray();
        char[] real = new char[rock.length];
        for(int i = 0; i < rock.length; i++) real[i] = world.blocks[rock[i]];
        int w = 900, h = 500, rows = (parts.length + 1) / 2;
        var sheet = new BufferedImage(w * 2, (h + 46) * rows, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        camera.sun(-fz * 0.75 - fx * 0.5, 0.62, fx * 0.75 - fz * 0.5);
        for(int n = 0; n < parts.length; n++) {
            String name = "0. as it is now", mix = "";
            if(n > 0) {
                int colon = parts[n].indexOf(':');
                name = n + ". " + parts[n].substring(0, colon);
                mix = parts[n].substring(colon + 1);
                paint(world, rock, mix);
            }
            int left = n % 2 * w, top = n / 2 * (h + 46);
            g.drawImage(camera.perspective(new double[]{ ex, ey, ez }, target, fov, w, h, 350, 2500), left, top, null);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
            g.setColor(Color.WHITE);
            g.drawString(name, left + 10, top + h + 20);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
            g.setColor(new Color(0xC8C8C8));
            g.drawString(mix.replace("*", " x").replace(",", ", "), left + 10, top + h + 39);
        }
        // The next question about this place is about the real one
        for(int i = 0; i < rock.length; i++) world.blocks[rock[i]] = real[i];
        g.dispose();
        Path file = out.resolve("samples-" + a[0] + "-" + a[1] + ".png");
        Pictures.write(sheet, file);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("image", file.toAbsolutePath().toString());
        result.put("notes", List.of(Main.note("OK", (parts.length - 1) + " kinds of rock on the same place")));
        return result;
    }

    /** The same way as the palettes: patches of neighbours in the list, that stand like streaks, and a little chance. */
    private static void paint(PreviewWorld world, int[] rock, String mix) {
        List<Character> list = new ArrayList<>();
        for(String part : mix.split(",")) {
            String[] two = part.trim().split("\\*");
            Block block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse(two[0]));
            if(block == Blocks.AIR) throw new IllegalArgumentException("There is no block called " + two[0]);
            for(int i = 0; i < (two.length > 1 ? Integer.parseInt(two[1]) : 1); i++) list.add(States.id(block.defaultBlockState()));
        }
        char[] choice = new char[list.size()];
        for(int i = 0; i < choice.length; i++) choice[i] = list.get(i);
        int layer = world.size * world.size;
        Arrays.stream(rock).parallel().forEach(i -> {
            int x = i % world.size, z = i / world.size % world.size, y = i / layer;
            double v = 0.5 + smooth(x / 38.0, y / 50.0, z / 38.0, 1) * 0.42 + smooth(x / 8.0, y / 30.0, z / 8.0, 2) * 0.22 + (hash(x, y, z, 3) - 0.5) * 0.12;
            world.blocks[i] = choice[Math.clamp((int) (v * choice.length), 0, choice.length - 1)];
        });
    }

    private static double hash(int x, int y, int z, int salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L ^ salt * 0x27D4EB2F165667C5L;
        h = (h ^ h >>> 29) * 0xBF58476D1CE4E5B9L;
        return ((h ^ h >>> 32) & 0xFFFFFFFFL) / 4294967296.0;
    }

    private static double smooth(double x, double y, double z, int salt) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        double fx = x - ix, fy = y - iy, fz = z - iz, sum = 0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        fz = fz * fz * (3 - 2 * fz);
        for(int c = 0; c < 8; c++) {
            sum += hash(ix + (c & 1), iy + (c >> 1 & 1), iz + (c >> 2), salt) * ((c & 1) == 1 ? fx : 1 - fx) * ((c >> 1 & 1) == 1 ? fy : 1 - fy) * (c >> 2 == 1 ? fz : 1 - fz);
        }
        return sum * 2 - 1;
    }
}
