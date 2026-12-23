package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.noise.InspectableSampler;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.noise.TerrainSamplers;
import com.dfsek.terra.api.world.biome.Biome;


import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.stream.IntStream;


/**
 * The variables of a terrain expression as pictures, from above and cut, with what each costs: {@code %BIOME}, or
 * {@code %BIOME:first,second} for some of them. Blue is below 0, red above, white is 0.
 */
final class HeatMap {
    private static final int BLOCKS = 512, SIDE = 256, CUT = 512, LOW = -64, HIGH = 320, TALL = 192, GAP = 12, TITLE = 40, MOST = 24;
    
    private record Row(String name, NoiseSampler sampler, Double cost) {
    }
    
    static Map<String, Object> draw(Biome biome, long seed, String only, Path out, int[] place) throws Exception {
        if(!biome.getContext().has(TerrainSamplers.class)) return Map.of("notes", List.of(Main.note("FAIL", "It has no noise terrain")));
        TerrainSamplers terrain = biome.getContext().get(TerrainSamplers.class);
        List<Map<String, String>> notes = new ArrayList<>();
        List<Row> rows = new ArrayList<>();
        NoiseSampler ground = new NoiseSampler() {
            @Override
            public double noise(long s, double x, double z) {
                return noise(s, x, 0, z);
            }
            
            @Override
            public double noise(long s, double x, double y, double z) {
                return terrain.base().noise(s, x, y, z) + terrain.elevation().noise(s, x, z);
            }
        };
        rows.add(new Row("the terrain", ground, null));
        Set<String> wanted = only.isEmpty() ? Set.of() : new HashSet<>(Arrays.asList(only.split(",")));
        for(var side : List.of(Map.entry("", terrain.base()), Map.entry("elevation ", terrain.elevation()), Map.entry("carving ", terrain.carving()))) {
            if(!(side.getValue() instanceof InspectableSampler sampler)) continue;
            Map<String, Double> costs = sampler.costs(seed, place[0], place[1]);
            if(costs.containsKey("")) {
                notes.add(Main.note("OK", (side.getKey().isEmpty() ? "terrain" : side.getKey().trim()) + ": %.1f ns for each block".formatted(costs.get(""))));
            }
            for(String name : sampler.parts()) {
                // Carving that is an output of the terrain has the same variables.
                if(!side.getKey().isEmpty() && terrain.base() instanceof InspectableSampler base && base.parts().contains(name)) continue;
                if(!wanted.isEmpty() && wanted.stream().noneMatch(name::equalsIgnoreCase)) continue;
                rows.add(new Row(side.getKey() + name, sampler.part(name), costs.get(name)));
            }
        }
        if(rows.size() == 1) notes.add(Main.note("WARN", "The expression has no variables" + (wanted.isEmpty() ? ": give names to its parts with let name = ...;" : " with those names")));
        if(rows.size() > MOST) {
            notes.add(Main.note("WARN", (rows.size() - MOST) + " variables are not shown: ask for some with %" + biome.getID() + ":name,name"));
            rows = rows.subList(0, MOST);
        }
        
        int height = TITLE + SIDE + GAP;
        BufferedImage sheet = new BufferedImage(SIDE + CUT + GAP * 3, rows.size() * height + GAP, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x1E1F22));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        // From above, each at the height of the ground there: what the variable does to the surface.
        int[] tops = new int[SIDE * SIDE];
        IntStream.range(0, SIDE).parallel().forEach(i -> {
            for(int j = 0; j < SIDE; j++) {
                int y = HIGH;
                while(y > LOW && !(ground.noise(seed, x(place, i), y, z(place, j)) > 0)) y -= 2;
                tops[i * SIDE + j] = y;
            }
        });
        for(int r = 0; r < rows.size(); r++) {
            Row row = rows.get(r);
            int top = GAP + r * height;
            double[] above = new double[SIDE * SIDE], cut = new double[CUT * TALL];
            IntStream.range(0, SIDE).parallel().forEach(i -> {
                for(int j = 0; j < SIDE; j++) above[i * SIDE + j] = row.name.equals("the terrain") ? tops[i * SIDE + j] : row.sampler.noise(seed, x(place, i), tops[i * SIDE + j], z(place, j));
            });
            IntStream.range(0, CUT).parallel().forEach(i -> {
                for(int j = 0; j < TALL; j++) cut[i * TALL + j] = row.sampler.noise(seed, place[0] - BLOCKS / 2.0 + i, HIGH - j * (HIGH - LOW) / (double) TALL, place[1]);
            });
            double[] a = range(above), c = range(cut);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
            g.setColor(new Color(0xF2F3F5));
            g.drawString(row.name + (row.cost == null ? "" : "   %.1f ns".formatted(row.cost)), GAP, top + 14);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
            g.setColor(new Color(0xB5BAC1));
            g.drawString((row.name.equals("the terrain") ? "height " : "at the ground ") + number(a[0]) + " to " + number(a[1]), GAP, top + 31);
            g.drawString("cut at z=" + place[1] + ", y " + HIGH + " to " + LOW + ": " + number(c[0]) + " to " + number(c[1]), GAP * 2 + SIDE, top + 31);
            boolean heights = row.name.equals("the terrain");
            for(int i = 0; i < SIDE; i++) for(int j = 0; j < SIDE; j++) sheet.setRGB(GAP + i, top + TITLE + j, heights ? grey(above[i * SIDE + j], a) : color(above[i * SIDE + j], a));
            for(int i = 0; i < CUT; i++) {
                for(int j = 0; j < TALL; j++) {
                    int rgb = heights ? (cut[i * TALL + j] > 0 ? 0x8A6F52 : 0x9CC7E8) : color(cut[i * TALL + j], c);
                    // The outline of the ground over every variable, to see what is where.
                    if(!heights) {
                        double here = ground.noise(seed, place[0] - BLOCKS / 2.0 + i, HIGH - j * 2, place[1]), below = ground.noise(seed, place[0] - BLOCKS / 2.0 + i, HIGH - j * 2 - 2, place[1]);
                        if(here > 0 != below > 0) rgb = 0x000000;
                    }
                    sheet.setRGB(GAP * 2 + SIDE + i, top + TITLE + j, rgb);
                }
            }
        }
        g.dispose();
        Path image = out.resolve(biome.getID().toLowerCase(Locale.ROOT) + (only.isEmpty() ? "" : "_" + only.split(",")[0].replaceAll("\\W", "")) + "_expression.png");
        Pictures.write(sheet, image);
        return Map.of("notes", notes, "image", image.toString());
    }
    
    private static double x(int[] place, int i) {
        return place[0] + (i - SIDE / 2) * (BLOCKS / SIDE);
    }
    
    private static double z(int[] place, int j) {
        return place[1] + (j - SIDE / 2) * (BLOCKS / SIDE);
    }
    
    static String number(double v) {
        return "%.2f".formatted(v);
    }
    
    static double[] range(double[] values) {
        double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
        for(double v : values) {
            if(!Double.isFinite(v)) continue;
            low = Math.min(low, v);
            high = Math.max(high, v);
        }
        return new double[]{ low, high };
    }
    
    private static int grey(double v, double[] range) {
        int t = (int) (40 + 215 * (v - range[0]) / Math.max(1e-9, range[1] - range[0]));
        return t << 16 | t << 8 | t;
    }
    
    /** Magenta is what is not a number. */
    static int color(double v, double[] range) {
        if(!Double.isFinite(v)) return 0xFF00FF;
        double t = v / Math.max(1e-9, Math.max(Math.abs(range[0]), Math.abs(range[1])));
        double far = Math.pow(Math.min(1, Math.abs(t)), 0.7);
        int[] to = t < 0 ? new int[]{ 0x21, 0x5F, 0xB0 } : new int[]{ 0xC0, 0x2C, 0x2C };
        int rgb = 0;
        for(int c : to) rgb = rgb << 8 | (int) (245 + (c - 245) * far);
        return rgb;
    }
}
