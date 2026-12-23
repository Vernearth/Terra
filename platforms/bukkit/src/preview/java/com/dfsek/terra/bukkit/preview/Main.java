package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.bukkit.nms.dimension.DimensionOptions;
import com.google.gson.GsonBuilder;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;


/**
 * Makes biomes of a pack without a server: generates a piece of each one, takes pictures and measures it.
 * Run it with {@code tools/terra-preview/preview.mjs}.
 */
public final class Main {
    private static final int CHUNKS = 13;
    /** Far from each other, so that a lucky place does not hide a bad one. */
    private static final int[][] PLACES = { { 300, -210 }, { -1900, 740 }, { 4200, 3100 } };
    private static final int W = 640, H = 400;

    private Path out;
    private final Nexo nexo;
    private final Models models;
    private final ConfigPack pack;
    private final long seed;
    private final int minY, maxY;
    private final Map<String, Look> looks = new TreeMap<>();
    private Map<String, Double> share;
    /** The highest place where each biome is found below another. */
    private final Map<String, Integer> depth = new ConcurrentHashMap<>();

    Main(Nexo nexo, Models models, ConfigPack pack, long seed) {
        this.nexo = nexo;
        this.models = models;
        this.pack = pack;
        this.seed = seed;
        int bottom = -64, height = 384;
        if(pack.getContext().has(DimensionOptions.class) && pack.getContext().get(DimensionOptions.class).section() instanceof Map<?, ?> section) {
            if(section.get("min-y") instanceof Number number) bottom = number.intValue();
            if(section.get("height") instanceof Number number) height = number.intValue();
        }
        this.minY = bottom;
        this.maxY = bottom + height;
        for(Biome biome : pack.getRegistry(Biome.class).entries()) {
            try {
                looks.put(biome.getID(), new Look(pack, biome));
            } catch(Exception e) {
                // it has its own problem in the report
            }
        }
        step("made the colors of " + looks.size() + " biomes");
    }

    /** Arguments: work folder, client jar or -, Nexo folder or -, password. preview.mjs asks for the rest. */
    public static void main(String[] args) {
        int code = 1;
        try {
            Service.run(Path.of(args[0]), args[1], args[2], args[3]);
            code = 0;
        } catch(Throwable e) {
            e.printStackTrace();
        }
        System.err.flush();
        System.exit(code);
    }

    private static volatile long began;

    static void begin() {
        began = System.nanoTime();
    }

    static void step(String text) {
        System.err.printf(Locale.ROOT, "[%5.1fs] %s%n", (System.nanoTime() - began) / 1e9, text);
    }

    /** Does what was asked for and writes report.json. The main of a pack that did not load is null. */
    static void report(Main main, List<String> problems, Path out, String[] names) throws Exception {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("loaded", main != null);
        result.put("problems", problems);
        Map<String, Object> biomes = new LinkedHashMap<>();
        result.put("biomes", biomes);
        if(main != null) {
            main.out = out;
            for(String name : names) biomes.put(name.toUpperCase(Locale.ROOT), main.look(name));
            if(names.length == 0) result.put("share", main.share());
            result.put("unknownNexo", main.nexo.unknown);
            Pictures.finish();
            step("done");
        }
        Files.writeString(out.resolve("report.json"), new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(result));
    }

    private Map<String, Object> look(String name) throws Exception {
        String id = name.toUpperCase(Locale.ROOT), rest = name.substring(1);
        switch(id.charAt(0)) {
            // Self test: !PREFIX, or !~PREFIX on a hillside.
            case '!' -> {
                boolean slope = id.startsWith("!~");
                return SelfTest.run(pack, seed, id.substring(slope ? 2 : 1), slope);
            }
            case '#' -> {
                return Fingerprint.run(pack, seed, id.substring(1), out);
            }
            case '*' -> {
                return Tour.inspect(pack, models, seed, rest, out);
            }
            case '=' -> {
                return Tour.samples(pack, models, seed, rest, out);
            }
            case '&' -> {
                return LocateTest.run(pack, seed);
            }
            case '^' -> {
                return Panorama.draw(pack, models, seed, rest, out);
            }
            case '$' -> {
                return Saplings.grow(pack, models, seed, rest, out);
            }
            case '~' -> {
                return Buildings.look(pack, seed, rest);
            }
            case '+' -> {
                return Places.look(pack, seed, rest, out);
            }
            // The variables of the terrain: %BIOME, or %BIOME:first,second.
            case '%' -> {
                String[] parts = rest.split(":", 2);
                String wanted = parts[0].toUpperCase(Locale.ROOT);
                // The values of the world file: %world, or %world:first,second.
                if(wanted.equals("WORLD")) return WorldMaps.draw(pack, seed, parts.length > 1 ? parts[1] : "", out, PLACES[0]);
                var shown = pack.getRegistry(Biome.class).getByID(wanted);
                return shown.isEmpty() ? nothing(wanted) : HeatMap.draw(shown.get(), seed, parts.length > 1 ? parts[1] : "", out, PLACES[0]);
            }
            case '@' -> {
                return structures(id.substring(1));
            }
            default -> {
                var biome = pack.getRegistry(Biome.class).getByID(id);
                return biome.isEmpty() ? nothing(id) : biome(biome.get());
            }
        }
    }

    private Map<String, Object> nothing(String id) {
        return Map.of("notes", List.of(note("FAIL", "The pack has no biome with this id" + similar(id))));
    }

    /** Close pictures of every structure whose id starts with a text, each one alone on a floor. */
    private Map<String, Object> structures(String start) throws Exception {
        // @=PREFIX: every picture of the sheet at the same scale, to compare sizes. @~PREFIX: on a hillside.
        boolean same = start.startsWith("=");
        if(same) start = start.substring(1);
        boolean slope = start.startsWith("~");
        if(slope) start = start.substring(1);
        String prefix = start;
        Map<String, com.dfsek.terra.api.structure.Structure> found = new TreeMap<>();
        var registry = pack.getRegistry(com.dfsek.terra.api.structure.Structure.class);
        registry.forEach((key, structure) -> {
            if(key.getID().toUpperCase(Locale.ROOT).startsWith(prefix)) found.put(key.getID(), structure);
        });
        if(found.isEmpty()) return Map.of("notes", List.of(note("FAIL", "The pack has no structure that starts with " + start)));
        List<String> names = List.copyOf(found.keySet());
        int count = Math.min(found.size(), 24), columns = Math.min(4, count), rows = (count + columns - 1) / columns, side = 480;
        Look look = looks.getOrDefault("PLAINS", looks.values().iterator().next());
        BufferedImage sheet = new BufferedImage(columns * side, rows * side, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int[] tops = new int[count], reaches = new int[count];
        PreviewWorld[] worlds = new PreviewWorld[count];
        for(int i = 0; i < count; i++) {
            PreviewWorld world = new PreviewWorld(pack, PreviewWorld.only(pack.getRegistry(Biome.class).entries().iterator().next()), seed, 0, 0, 6, 48, 160, null);
            world.show(found.get(names.get(i)), slope);
            int top = 66, reach = 3;
            for(int x = 0; x < world.size; x++) for(int z = 0; z < world.size; z++) for(int y = 65; y < 160; y++) if(!world.local(x, y, z).isAir() && (!slope || y > 66 + Math.max(0, (48 - x) * 0.34 + (48 - z) * 0.16) + 2)) {
                top = Math.max(top, y);
                reach = Math.max(reach, Math.max(Math.abs(x - 48), Math.abs(z - 48)));
            }
            tops[i] = top;
            reaches[i] = reach;
            worlds[i] = world;
        }
        int maxTop = Arrays.stream(tops).max().orElse(66), maxReach = Arrays.stream(reaches).max().orElse(3);
        for(int i = 0; i < count; i++) {
            PreviewWorld world = worlds[i];
            worlds[i] = null;
            int top = same ? maxTop : tops[i], reach = same ? maxReach : reaches[i];
            double middle = (65 + top) / 2.0, far = Math.max(reach * 1.9, (top - 64) * 0.95) + 5;
            BufferedImage image = new Camera(world, models, look).perspective(new double[]{ 48.5 - far * 0.55, middle + far * 0.32, 48.5 - far * 0.9 }, new double[]{ 48.5, middle - 0.5, 48.5 }, 58, side, side, 400, 800);
            int x = i % columns * side, y = i / columns * side;
            g.drawImage(image, x, y, null);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
            g.setColor(Color.BLACK);
            g.drawString(names.get(i), x + 9, y + 23);
            g.setColor(Color.WHITE);
            g.drawString(names.get(i), x + 8, y + 22);
        }
        g.dispose();
        Path image = out.resolve("structures-" + (same ? "same-" : "") + (slope ? "slope-" : "") + start.toLowerCase(Locale.ROOT) + ".png");
        Pictures.write(sheet, image);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("image", image.toAbsolutePath().toString());
        result.put("microseconds", time(found));
        result.put("notes", List.of(note("OK", count + " of " + found.size() + " structures. They are seen from the north west.")));
        return result;
    }
    
    /** Time to place each structure, once the first calls are over. */
    private Map<String, Long> time(Map<String, com.dfsek.terra.api.structure.Structure> structures) {
        Map<String, Long> times = new LinkedHashMap<>();
        PreviewWorld world = new PreviewWorld(pack, PreviewWorld.only(pack.getRegistry(Biome.class).entries().iterator().next()), seed, 0, 0, 6, 48, 160, null);
        structures.forEach((name, structure) -> {
            long total = 0;
            for(int i = 0; i < 60; i++) {
                java.util.Arrays.fill(world.blocks, (char) 0);
                long took = world.show(structure, false);
                if(i >= 20) total += took;
            }
            times.put(name, total / 40000);
        });
        return times;
    }
    
    private String similar(String id) {
        String word = id.split("_")[0];
        List<String> found = looks.keySet().stream().filter(other -> other.contains(word)).limit(6).toList();
        return found.isEmpty() ? "" : ". Close ones: " + String.join(", ", found);
    }

    /** How much of the surface each biome takes, with the distribution of the pack. */
    private Map<String, Double> share() {
        if(share == null) {
            share = count();
            step("looked where the biomes are");
        }
        return share;
    }

    private Map<String, Double> count() {
        var areas = com.dfsek.terra.api.world.biome.generation.BiomeAreas.of(pack.getBiomeProvider());
        int size = areas.areaSize(), step = areas.areaStep(), n = (size + step - 1) / step, side = Math.max(4, 25600 / size);
        Map<String, AtomicInteger> count = new ConcurrentHashMap<>();
        IntStream.range(0, side * side).parallel().forEach(number -> {
            int ax = number % side - side / 2, az = number / side - side / 2;
            Biome[] found = areas.area(ax, az, seed);
            for(int i = 0; i < found.length; i++) {
                int x = ax * size + i / n * step, z = az * size + i % n * step;
                // The surface, not a cave below it
                String id = areas.atHeight(found[i], x, maxY - 1, z, seed).getID();
                count.computeIfAbsent(id, key -> new AtomicInteger()).incrementAndGet();
                if(i % 37 == 0) for(int y = minY; y < 60; y += 12) {
                    String cave = areas.atHeight(found[i], x, y, z, seed).getID();
                    if(cave.equals(id)) continue;
                    count.computeIfAbsent(cave, key -> new AtomicInteger());
                    depth.merge(cave, y, Math::max);
                }
            }
        });
        double all = Math.max(1, count.values().stream().mapToLong(AtomicInteger::get).sum());
        Map<String, Double> share = new TreeMap<>();
        count.forEach((id, value) -> share.put(id, value.get() * 100.0 / all));
        return share;
    }

    static Map<String, String> note(String level, String text) {
        Map<String, String> note = new LinkedHashMap<>();
        note.put("level", level);
        note.put("text", text);
        return note;
    }

    private Map<String, Object> biome(Biome biome) throws Exception {
        String id = biome.getID();
        Look look = looks.get(id);
        boolean cave = share().getOrDefault(id, 1.0) == 0;
        long start = System.nanoTime();
        List<Measures> measures = new ArrayList<>();
        Map<String, Integer> placed = new TreeMap<>(), furniture = new TreeMap<>();
        List<double[]> views = new ArrayList<>();
        BufferedImage sheet = new BufferedImage(W * 3, H * 3 + 60, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        for(int p = 0; p < PLACES.length; p++) {
            PreviewWorld world = new PreviewWorld(pack, PreviewWorld.only(biome), seed, PLACES[p][0], PLACES[p][1], CHUNKS, minY, cave ? Math.min(maxY, 96) : maxY, cave ? (Integer) Math.min(56, depth.getOrDefault(id, 44) + 6) : null);
            world.generate();
            step(id + " generated place " + (p + 1));
            world.placed.forEach((name, count) -> placed.merge(name, count, Integer::sum));
            world.furniture.forEach((name, count) -> furniture.merge(name, count, Integer::sum));
            Measures measure = new Measures(world, nexo);
            measures.add(measure);
            step("  measured");
            Camera camera = new Camera(world, models, look);
            List<double[]> places = Measures.places(world, camera, p == 0);
            step("  found where to stand: " + places.size());
            views.add(places.isEmpty() ? new double[]{ 0, 0, 0, 0, 0 } : places.get(places.size() / 2));
            double center = world.size / 2.0;

            if(cave) {
                ground(g, camera, places, 0, p, 0, world, "In a cave, place " + (p + 1));
                ground(g, camera, places, places.size() / 5, p, 2, world, "Another cave, place " + (p + 1));
                if(p == 0) tile(g, 0, 1, camera.section(W, H, minY, 60), "Cut through the middle, y " + minY + " to 60");
                if(p == 1) tile(g, 1, 1, camera.section(W, H, minY, 60), "Cut through the middle, place 2");
            } else if(p < 2) {
                double[] eye = { center - world.size * 0.44, measure.high + 34, center - world.size * 0.44 };
                double[] down = { 0.66, -0.36, 0.66 };
                while(eye[1] < maxY + 60 && camera.sight(eye[0], eye[1], eye[2], down, 60) < 45) eye[1] += 8;
                tile(g, 0, p == 0 ? 0 : 2, camera.perspective(eye, new double[]{ center, measure.middle - 4, center }, 62, W, H, world.size * 1.1, world.size * 1.7), "From above, place " + (p + 1));
                ground(g, camera, places, 0, 1, p == 0 ? 0 : 2, world, "On the ground, place " + (p + 1));
            } else ground(g, camera, places, 0, 2, 2, world, "On the ground, place 3");
            if(p == 0 && !cave) {
                ground(g, camera, places, Math.max(1, places.size() / 3), 2, 0, world, "On the ground, another view");
                tile(g, 0, 1, camera.top(W, H), "Map, " + world.size + " blocks wide");
                int top = Math.min(maxY, measure.high + 45), bottom = Math.max(minY, measure.low - 60);
                tile(g, 1, 1, camera.section(W, H, bottom, top), "Cut through the middle, y " + bottom + " to " + top);
            }
        }
        step("  pictures");
        colors(g, look, measures);
        List<Map<String, String>> notes = notes(biome, cave, look, measures, placed, views);
        header(g, id, notes);
        g.dispose();
        Path image = out.resolve(id.toLowerCase(Locale.ROOT) + ".png");
        Pictures.write(sheet, image);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("image", image.toAbsolutePath().toString());
        result.put("seconds", Math.round((System.nanoTime() - start) / 1e8) / 10.0);
        result.put("notes", notes);
        result.put("cave", cave);
        result.put("vanilla", look.vanilla);
        Map<String, String> colors = new LinkedHashMap<>();
        String[] names = { "sky", "fog", "water", "grass", "foliage" };
        for(int i = 0; i < names.length; i++) colors.put(names[i], String.format(Locale.ROOT, "#%06X", look.colors()[i]));
        result.put("colors", colors);
        result.put("sharePercent", share().get(id));
        result.put("places", measures);
        result.put("featureBlocks", placed);
        result.put("furniture", furniture);
        return result;
    }

    private void ground(Graphics2D g, Camera camera, List<double[]> places, int which, int column, int row, PreviewWorld world, String label) {
        if(places.isEmpty()) {
            tile(g, column, row, new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB), label + ": nowhere open to stand");
            return;
        }
        double[] at = places.get(Math.min(which, places.size() - 1));
        double[] target = { at[0] + Math.cos(at[3]) * 20, at[1] - 1.2, at[2] + Math.sin(at[3]) * 20 };
        tile(g, column, row, camera.perspective(new double[]{ at[0], at[1], at[2] }, target, 70, W, H, world.size * 0.18, world.size * 0.34), label);
    }

    private static void tile(Graphics2D g, int column, int row, BufferedImage image, String label) {
        int x = column * W, y = 60 + row * H;
        g.drawImage(image, x, y, null);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        int width = g.getFontMetrics().stringWidth(label);
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRect(x, y, width + 16, 26);
        g.setColor(Color.WHITE);
        g.drawString(label, x + 8, y + 18);
    }

    private void colors(Graphics2D g, Look look, List<Measures> measures) {
        int x = 2 * W, y = 60 + H;
        g.setColor(new Color(0x1E1E1E));
        g.fillRect(x, y, W, H);
        String[] names = { "Sky", "Fog", "Water", "Grass", "Leaves" };
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        for(int i = 0; i < 5; i++) {
            g.setColor(new Color(look.colors()[i]));
            g.fillRect(x + 16 + i * 122, y + 16, 114, 74);
            g.setColor(Color.WHITE);
            g.drawString(names[i], x + 18 + i * 122, y + 108);
        }
        Measures m = measures.getFirst();
        List<String> lines = new ArrayList<>();
        lines.add(String.format(Locale.ROOT, "Heights %d / %d / %d   slope %.2f   cliffs %.0f%%", m.low, m.middle, m.high, m.slope, m.cliffs * 100));
        lines.add(String.format(Locale.ROOT, "Water %.0f%%   trees %.1f and plants %.0f per chunk   shade %.0f%%", m.water * 100, m.treesPerChunk, m.plantsPerChunk, m.canopy * 100));
        lines.add("");
        m.surface.forEach((block, part) -> lines.add(String.format(Locale.ROOT, "%5.1f%%  %s", part * 100, block)));
        for(int i = 0; i < lines.size(); i++) g.drawString(lines.get(i), x + 18, y + 138 + i * 21);
    }

    private static void header(Graphics2D g, String id, List<Map<String, String>> notes) {
        g.setColor(new Color(0x101010));
        g.fillRect(0, 0, W * 3, 60);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
        g.setColor(Color.WHITE);
        g.drawString(id, 16, 40);
        long fail = notes.stream().filter(note -> note.get("level").equals("FAIL")).count(), warn = notes.stream().filter(note -> note.get("level").equals("WARN")).count();
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 18));
        g.setColor(fail > 0 ? new Color(0xFF6070) : warn > 0 ? new Color(0xFFD24A) : new Color(0xA8FF60));
        g.drawString(fail + " to fix, " + warn + " to look at", W * 3 - 240, 38);
    }

    private interface Value {
        double of(Measures measures);
    }

    private static double mean(List<Measures> measures, Value value) {
        return measures.stream().mapToDouble(value::of).average().orElse(0);
    }

    /** What a person would point at. FAIL is wrong for any biome; WARN can be what was wanted. */
    private List<Map<String, String>> notes(Biome biome, boolean cave, Look look, List<Measures> measures, Map<String, Integer> placed, List<double[]> views) {
        List<Map<String, String>> notes = new ArrayList<>();
        String id = biome.getID();
        Double part = share().get(id);
        if(part == null) notes.add(note("FAIL", "Never generates: it is in no list of the biome distribution, or its weight is too small to find it."));
        else if(!cave && part < 0.05) notes.add(note("WARN", String.format(Locale.ROOT, "Very rare: %.3f%% of the surface.", part)));
        else if(part > 8) notes.add(note("WARN", String.format(Locale.ROOT, "Very common: %.1f%% of the surface.", part)));

        double relief = mean(measures, m -> m.high - m.low), water = mean(measures, m -> m.water), slope = mean(measures, m -> m.slope);
        if(relief < 4 && water < 0.6 && !cave) notes.add(note("WARN", String.format(Locale.ROOT, "Flat: the ground only changes %.0f blocks in height.", relief)));
        if(slope > 2.2) notes.add(note("WARN", String.format(Locale.ROOT, "Very rough: neighbor columns differ by %.1f blocks on average. Hard to walk and to build on.", slope)));
        int high = measures.stream().mapToInt(m -> m.high).max().orElse(0);
        if(high > maxY - 12 && !cave) notes.add(note("FAIL", "The terrain reaches y " + high + " and the world ends at " + (maxY - 1) + ": its top is cut."));
        if(!cave && measures.stream().anyMatch(m -> m.high < minY)) notes.add(note("WARN", "There are places without any ground."));

        Map<String, Double> surface = new HashMap<>();
        for(Measures m : measures) m.surface.forEach((block, value) -> surface.merge(block, value / measures.size(), Double::sum));
        surface.entrySet().stream().max(Map.Entry.comparingByValue()).filter(top -> top.getValue() > 0.86 && water < 0.6)
            .ifPresent(top -> notes.add(note("WARN", String.format(Locale.ROOT, "One block is %.0f%% of the surface (%s): mix two or three more into the palette.", top.getValue() * 100, top.getKey()))));
        if(surface.getOrDefault("stone", 0.0) + surface.getOrDefault("deepslate", 0.0) > 0.5) notes.add(note("WARN", (cave ? "More than half of the cave floor is bare stone or deepslate." : "More than half of the surface is bare stone.") + " If it was not wanted, the palette may not cover slopes."));

        double trees = mean(measures, m -> m.treesPerChunk), plants = mean(measures, m -> m.plantsPerChunk), canopy = mean(measures, m -> m.canopy);
        if(trees < 0.05 && plants < 4 && water < 0.6 && !cave) notes.add(note("WARN", String.format(Locale.ROOT, "Empty: %.1f plants and %.2f trees per chunk.", plants, trees)));
        if(plants > 150) notes.add(note("WARN", String.format(Locale.ROOT, "Plants cover %.0f%% of the ground: it looks noisy, and costs frames.", Math.min(100, plants / 2.56))));
        if(canopy > 0.88) notes.add(note("WARN", String.format(Locale.ROOT, "Leaves hide %.0f%% of the sky: it is dark and everything looks the same inside.", canopy * 100)));
        if(measures.stream().allMatch(m -> m.water < 0.85) && views.stream().mapToDouble(view -> view[4]).average().orElse(0) < 9) {
            notes.add(note("WARN", String.format(Locale.ROOT, "One can't see far: from a usual place the view ends after %.0f blocks. Open some clearings.", views.stream().mapToDouble(view -> view[4]).average().orElse(0))));
        }
        int floating = measures.stream().mapToInt(m -> m.floating).max().orElse(0);
        if(floating > 400) notes.add(note("WARN", floating + " blocks float without touching anything. Fine for islands, wrong for trees and rocks."));
        double far = measures.stream().mapToDouble(m -> m.middle).max().orElse(0) - measures.stream().mapToDouble(m -> m.middle).min().orElse(0);
        if(far > 45 && !cave) notes.add(note("WARN", String.format(Locale.ROOT, "The height changes a lot from place to place (%.0f blocks): its border with other biomes can be a wall.", far)));

        List<String> missing = new ArrayList<>();
        for(String feature : features(biome)) if(!placed.containsKey(feature)) missing.add(feature);
        if(!missing.isEmpty()) notes.add(note("WARN", "Features that placed nothing in 3 places of " + CHUNKS * CHUNKS + " chunks: " + String.join(", ", missing)
            + ". Rare ones can be fine; otherwise check the locator (height, block below) and the distributor."));
        if(!nexo.unknown.isEmpty()) notes.add(note("WARN", "Nexo has no block with these ids: " + String.join(", ", nexo.unknown) + "."));

        String closest = null;
        double least = Double.MAX_VALUE;
        for(var other : looks.entrySet()) {
            if(other.getKey().equals(id)) continue;
            double distance = look.distance(other.getValue());
            if(distance < least) {
                least = distance;
                closest = other.getKey();
            }
        }
        if(closest != null && least < 12) notes.add(note("WARN", "Its colors are almost the ones of " + closest + ": the two are hard to tell apart."));
        if(Look.distance(look.sky, look.fog) > 330) notes.add(note("WARN", "Sky and fog are very different colors: there is a hard band at the horizon."));
        if(notes.isEmpty()) notes.add(note("OK", "Nothing measurable is wrong. Look at the pictures."));
        return notes;
    }

    /** Names of the features of a biome, from what the stages of the pack keep in its context. */
    private List<String> features(Biome biome) {
        List<String> names = new ArrayList<>();
        for(var stage : pack.getStages()) {
            try {
                for(var field : stage.getClass().getDeclaredFields()) {
                    if(!field.getType().getSimpleName().equals("PropertyKey")) continue;
                    field.setAccessible(true);
                    Object held = biome.getContext().get((com.dfsek.terra.api.properties.PropertyKey<?>) field.get(stage));
                    var accessor = held.getClass().getMethod("features");
                    accessor.setAccessible(true);
                    if(!(accessor.invoke(held) instanceof Map<?, ?> byStage) || !(byStage.get(stage) instanceof List<?> list)) continue;
                    for(Object feature : list) names.add(((com.dfsek.terra.api.structure.feature.Feature) feature).getID());
                }
            } catch(Exception e) {
                // this stage keeps them in another way
            }
        }
        return names;
    }
}
