package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.world.landscape.Landscape;
import com.dfsek.terra.api.world.landscape.Overview;


import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.stream.IntStream;


/**
 * The maps and regions of the world file of the pack from above, each with its range and what it costs: {@code %world}, or
 * {@code %world:first,second} for some of them. Blue is below 0, red above, white is 0.
 */
final class WorldMaps {
    private static final int SIDE = 384, STEP = 4, GAP = 12, TITLE = 40, COLUMNS = 3, SLOW = 500, PART = 32, ACROSS = SIDE / PART;

    static Map<String, Object> draw(ConfigPack pack, long seed, String only, Path out, int[] place) throws Exception {
        if(!pack.getContext().has(Landscape.class)) return Map.of("notes", List.of(Main.note("FAIL", "The pack has no world file: world: math/world.math in the pack.yml")));
        if(pack.getContext().get(Landscape.class).relief() == null) pack.getGeneratorProvider().newInstance(pack);
        Overview overview = pack.getContext().get(Landscape.class).overview();
        List<String> wanted = only.isEmpty() ? List.of() : List.of(only.split(","));
        Map<String, NoiseSampler> maps = new LinkedHashMap<>();
        overview.maps().forEach((name, map) -> {
            if(wanted.isEmpty() || wanted.stream().anyMatch(name::equalsIgnoreCase)) maps.put(name, map);
        });
        if(maps.isEmpty()) return Map.of("notes", List.of(Main.note("WARN", wanted.isEmpty() ? "The world file has no maps and no regions" : "The world file has only " + String.join(", ", overview.maps().keySet()))));

        List<Map<String, String>> notes = new ArrayList<>();
        int rows = (maps.size() + COLUMNS - 1) / COLUMNS;
        BufferedImage sheet = new BufferedImage(COLUMNS * (SIDE + GAP) + GAP, rows * (SIDE + TITLE + GAP) + GAP, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x1E1F22));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        int at = 0;
        for(var entry : maps.entrySet()) {
            NoiseSampler map = entry.getValue();
            double[] values = new double[SIDE * SIDE];
            // In squares: what is known of a chunk serves for all of its columns
            IntStream.range(0, ACROSS * ACROSS).parallel().forEach(square -> {
                for(int k = 0; k < PART * PART; k++) {
                    int i = square / ACROSS * PART + k / PART, j = square % ACROSS * PART + k % PART;
                    values[i * SIDE + j] = map.noise(seed, place[0] + (i - SIDE / 2) * STEP, place[1] + (j - SIDE / 2) * STEP);
                }
            });
            double cost = cost(map, seed, place);
            // Again, backwards and with the memory full of other places: the order in which chunks are made can't change anything.
            int different = IntStream.range(0, ACROSS * ACROSS).parallel().map(back -> {
                int square = ACROSS * ACROSS - 1 - back, count = 0;
                for(int k = PART * PART - 1; k >= 0; k -= 7) {
                    int i = square / ACROSS * PART + k / PART, j = square % ACROSS * PART + k % PART;
                    if(values[i * SIDE + j] != map.noise(seed, place[0] + (i - SIDE / 2) * STEP, place[1] + (j - SIDE / 2) * STEP)) count++;
                }
                return count;
            }).sum();
            if(different > 0) notes.add(Main.note("FAIL", entry.getKey() + " gave another value in " + different + " columns when they were asked in another order"));
            double[] range = HeatMap.range(values);
            int left = GAP + at % COLUMNS * (SIDE + GAP), top = GAP + at / COLUMNS * (SIDE + TITLE + GAP);
            at++;
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
            g.setColor(new Color(0xF2F3F5));
            g.drawString(entry.getKey() + "   " + String.format(Locale.ROOT, "%.0f ns a column", cost), left, top + 14);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
            g.setColor(new Color(0xB5BAC1));
            g.drawString(HeatMap.number(range[0]) + " to " + HeatMap.number(range[1]) + ", " + SIDE * STEP + " blocks", left, top + 31);
            for(int i = 0; i < SIDE; i++) for(int j = 0; j < SIDE; j++) sheet.setRGB(left + i, top + TITLE + j, HeatMap.color(values[i * SIDE + j], range));
            notes.add(Main.note("OK", String.format(Locale.ROOT, "%s: %.2f to %.2f, %.0f ns for a new column", entry.getKey(), range[0], range[1], cost)));
        }
        g.dispose();
        overview.regions().forEach((name, millis) -> {
            if(!maps.containsKey(name)) return;
            String text = String.format(Locale.ROOT, "region %s: %.0f ms for a square", name, millis);
            notes.add(millis > SLOW ? Main.note("WARN", text + ". Whoever enters one waits for it: make the squares smaller, the step larger or repeat less") : Main.note("OK", text));
        });
        Path image = out.resolve("world" + (only.isEmpty() ? "" : "_" + wanted.get(0).replaceAll("\\W", "")) + "_maps.png");
        Pictures.write(sheet, image);
        return Map.of("notes", notes, "image", image.toString());
    }

    /** Of columns nobody asked for yet, in whole chunks, as the generator does it. */
    private static double cost(NoiseSampler map, long seed, int[] place) {
        double best = Double.MAX_VALUE;
        for(int round = 0; round < 5; round++) {
            int from = place[0] + 4096 + round * 512;
            long start = System.nanoTime();
            double sum = 0;
            for(int x = 0; x < 128; x++) for(int z = 0; z < 128; z++) sum += map.noise(seed, from + x, place[1] + z);
            best = Math.min(best, (System.nanoTime() - start) / (128.0 * 128));
            Fingerprint.sink = sum;
        }
        return best;
    }
}
