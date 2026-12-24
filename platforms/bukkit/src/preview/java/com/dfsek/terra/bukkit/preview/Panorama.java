package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.world.biome.Biome;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;


/**
 * A landscape as it is in the world, with all its biomes where they really are, seen from one place.
 * {@code ^x,z[,chunks[,direction[,up[,down[,fov[,bare]]]]]]}: direction in degrees, 0 is south and 90 west as in the game; up are blocks
 * above the ground, down the degrees the eye looks down; bare leaves plants and trees out.
 */
final class Panorama {
    private Panorama() {
    }
    
    static Map<String, Object> draw(ConfigPack pack, Models models, long seed, String arguments, Path out) throws Exception {
        String[] a = arguments.split(",");
        if(a[0].equalsIgnoreCase("storeys")) return Under.storeys(pack, seed, a);
        if(a[0].equalsIgnoreCase("grid")) return Grid.print(pack, seed, a, out);
        if(a[0].equalsIgnoreCase("caves")) return Caves.check(pack, seed, a, out);
        if(a[0].equalsIgnoreCase("column")) return Grid.column(pack, seed, a);
        if(a[0].equalsIgnoreCase("visit")) return CaveVisit.walk(pack, models, seed, a, out);
        if(a[0].equalsIgnoreCase("tunnels")) return Under.find(pack, seed, a);
        if(a[0].equalsIgnoreCase("in")) return Under.look(pack, models, seed, arguments, a, out);
        if(a[0].equalsIgnoreCase("map")) return map(pack, seed, Integer.parseInt(a[1]), Integer.parseInt(a[2]), a.length > 3 ? Integer.parseInt(a[3]) : 4000, out);
        if(!a[0].matches("-?[0-9.]+")) return Map.of("notes", List.of(Main.note("FAIL", "no view called ^" + a[0] + ". There are: ^x,z ^map ^caves ^visit ^in ^column ^grid ^storeys ^tunnels")));
        double x = Double.parseDouble(a[0]), z = Double.parseDouble(a[1]);
        int chunks = a.length > 2 ? Integer.parseInt(a[2]) : 40;
        double yaw = Math.toRadians(a.length > 3 ? Double.parseDouble(a[3]) : 0), up = a.length > 4 ? Double.parseDouble(a[4]) : 30;
        double pitch = Math.toRadians(a.length > 5 ? Double.parseDouble(a[5]) : 6), fov = a.length > 6 ? Double.parseDouble(a[6]) : 42;
        boolean bare = a.length > 7;
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), size = chunks * 16;
        // The eye is near an edge of the square, or in a corner when it looks along the diagonal.
        double back = 0.46 / Math.max(Math.abs(fx), Math.abs(fz));
        int minX = (int) Math.floor((x + fx * size * back - size / 2) / 16), minZ = (int) Math.floor((z + fz * size * back - size / 2) / 16);
        long start = System.nanoTime();
        var scene = Tour.scene(pack, seed, minX, minZ, chunks, !bare);
        var world = scene.world();
        double seconds = (System.nanoTime() - start) / 1e9;
        
        String water = scene.water();
        Map<String, Integer> share = new TreeMap<>();
        for(String biome : scene.biomes()) share.merge(biome, 1, Integer::sum);
        int low = Arrays.stream(world.ground).min().getAsInt(), high = Arrays.stream(world.ground).max().getAsInt(), columns = world.ground.length;
        double ex = x - world.minX, ez = z - world.minZ;
        int sx = Math.clamp((int) ex, 0, world.size - 1), sz = Math.clamp((int) ez, 0, world.size - 1);
        double ey = Math.max(world.ground[sx + sz * world.size], 62) + up;
        var camera = scene.camera(models, sx, sz).sun(-fz * 0.75 - fx * 0.5, 0.62, fx * 0.75 - fz * 0.5);
        double[] eye = { Math.clamp(ex, 1, world.size - 1), ey, Math.clamp(ez, 1, world.size - 1) };
        double[] target = { eye[0] + fx * Math.cos(pitch), eye[1] - Math.sin(pitch), eye[2] + fz * Math.cos(pitch) };
        var image = camera.perspective(eye, target, fov, 1280, 720, size * 0.35, size * 3.2);
        Path file = out.resolve("panorama-" + arguments.replaceAll("[^0-9A-Za-z-]+", "_") + ".png");
        Pictures.write(image, file);
        Pictures.write(camera.top(900, 900), out.resolve(file.getFileName().toString().replace(".png", "-map.png")));
        
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("image", file.toAbsolutePath().toString());
        StringBuilder shares = new StringBuilder();
        for(var entry : share.entrySet()) shares.append(shares.isEmpty() ? "" : ", ").append(entry.getKey()).append(' ').append(Math.round(entry.getValue() * 100.0 / columns)).append('%');
        result.put("notes", List.of(Main.note(water.startsWith("OK") ? "OK" : "FAIL", "Water that would move: " + (water.startsWith("OK") ? "none, " + water.substring(3) : water)), Main.note("OK", "%d blocks wide in %.0f s, ground from %d to %d: %s".formatted(world.size, seconds, low, high, shares))));
        return result;
    }
    
    /** {@code ^map,x,z,size}: the relief of a large area from above, half of the colour from the biome. Only right where the terrain is one height. */
    private static Map<String, Object> map(ConfigPack pack, long seed, int middleX, int middleZ, int size, Path out) throws Exception {
        int pixels = 1000;
        double step = (double) size / pixels;
        double[] height = new double[pixels * pixels];
        int[] colors = new int[pixels * pixels];
        var biomes = pack.getBiomeProvider();
        java.util.stream.IntStream.range(0, pixels).parallel().forEach(j -> {
            for(int i = 0; i < pixels; i++) {
                int x = (int) (middleX + (i - pixels / 2) * step), z = (int) (middleZ + (j - pixels / 2) * step);
                Biome biome = biomes.getBiome(x, 100, z, seed);
                var terrain = biome.getContext().get(com.dfsek.terra.api.noise.TerrainSamplers.class);
                height[i + j * pixels] = terrain.base().noise(seed, x, 0, z) + terrain.elevation().noise(seed, x, z);
                colors[i + j * pixels] = biome.getColor();
            }
        });
        double low = java.util.Arrays.stream(height).min().orElse(0), high = java.util.Arrays.stream(height).max().orElse(0);
        var image = new java.awt.image.BufferedImage(pixels, pixels, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for(int j = 0; j < pixels; j++) for(int i = 0; i < pixels; i++) {
            int at = i + j * pixels, c = colors[at];
            double dx = height[Math.min(i + 1, pixels - 1) + j * pixels] - height[Math.max(i - 1, 0) + j * pixels], dz = height[i + Math.min(j + 1, pixels - 1) * pixels] - height[i + Math.max(j - 1, 0) * pixels];
            double light = Math.clamp(0.72 + (dx * 0.7 + dz * 0.7) / (2 * step) * 0.55, 0.15, 1.25), up = (height[at] - low) / (high - low) * 160 + 60;
            double[] rgb = { ((c >> 16 & 255) + up) / 2, ((c >> 8 & 255) + up) / 2, ((c & 255) + up) / 2 };
            if(height[at] < 62) rgb = new double[]{ 50, 90, 150 };
            image.setRGB(i, j, (int) Math.min(255, rgb[0] * light) << 16 | (int) Math.min(255, rgb[1] * light) << 8 | (int) Math.min(255, rgb[2] * light));
        }
        Path file = out.resolve("map-" + middleX + "-" + middleZ + "-" + size + ".png");
        Pictures.write(image, file);
        // For a script that compares two versions of a pack
        try(var to = new java.io.DataOutputStream(new java.io.BufferedOutputStream(java.nio.file.Files.newOutputStream(out.resolve(file.getFileName().toString().replace(".png", "-heights.bin")))))) {
            for(double h : height) to.writeDouble(h);
        }
        double[] sorted = height.clone();
        java.util.Arrays.sort(sorted);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("image", file.toAbsolutePath().toString());
        result.put("notes", List.of(Main.note("OK", "heights: lowest %.0f, a quarter below %.0f, half below %.0f, 90%% below %.0f, highest %.0f".formatted(low, sorted[sorted.length / 4], sorted[sorted.length / 2], sorted[sorted.length * 9 / 10], high))));
        return result;
    }
}
