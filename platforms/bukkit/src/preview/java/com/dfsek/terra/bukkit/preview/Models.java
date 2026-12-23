package com.dfsek.terra.bukkit.preview;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipFile;


/** Block models and textures, read from the client of the game. Without one, blocks are cubes of their map color. */
final class Models implements AutoCloseable {
    enum Tint {NONE, GRASS, FOLIAGE, DRY_FOLIAGE, FIXED}

    /** A square texture at every size down to one pixel, so that far blocks don't sparkle. */
    record Texture(int[][] levels, int size) {
        int at(double u, double v, int level) {
            level = Math.min(level, levels.length - 1);
            int side = Math.max(1, size >> level);
            return levels[level][Math.clamp((int) (v * side), 0, side - 1) * side + Math.clamp((int) (u * side), 0, side - 1)];
        }
    }

    record Face(Texture texture, double u0, double v0, double u1, double v1, int turn, boolean tinted) {
    }

    /** Faces in the order down, up, north, south, west, east. Sizes in blocks. */
    record Box(double[] from, double[] to, Face[] faces, int axis, double angle, double[] origin, double scale) {
    }

    record Part(List<Box> boxes, int turnX, int turnY) {
    }

    record Model(Part[] parts, Tint tint, int fixed, boolean light) {
    }

    private static final String[] SIDES = { "down", "up", "north", "south", "west", "east" };

    private final ZipFile client;
    private final Nexo nexo;
    private final Map<String, JsonObject> json = new ConcurrentHashMap<>();
    private final Map<String, Texture> textures = new ConcurrentHashMap<>();
    private final Model[] models = new Model[States.count()];
    private final Texture missing = flat(0xFFB050C8);

    Models(Path jar, Nexo nexo) throws Exception {
        this.client = jar == null ? null : new ZipFile(jar.toFile());
        this.nexo = nexo;
    }

    /** The tables that give grass and leaves their color by climate. A server does not have them. */
    void climateColors() throws Exception {
        try(InputStream grass = open("textures/colormap/grass.png"); InputStream leaves = open("textures/colormap/foliage.png"); InputStream dry = open("textures/colormap/dry_foliage.png")) {
            if(grass != null) net.minecraft.world.level.GrassColor.init(table(grass));
            if(leaves != null) net.minecraft.world.level.FoliageColor.init(table(leaves));
            if(dry != null) net.minecraft.world.level.DryFoliageColor.init(table(dry));
        }
    }
    
    /**
     * A picture with the numbers of its file. Java takes grey pictures for linear light and makes them brighter: stone came out nearly white,
     * and grass and leaves too pale.
     */
    static BufferedImage read(InputStream in) throws Exception {
        BufferedImage image = ImageIO.read(in);
        if(image == null || image.getColorModel().getColorSpace().getType() != java.awt.color.ColorSpace.TYPE_GRAY) return image;
        var raster = image.getRaster();
        int most = (1 << image.getColorModel().getComponentSize(0)) - 1;
        BufferedImage exact = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for(int x = 0; x < image.getWidth(); x++) for(int y = 0; y < image.getHeight(); y++) {
            int grey = raster.getSample(x, y, 0) * 255 / most;
            exact.setRGB(x, y, image.getRGB(x, y) & 0xFF000000 | grey << 16 | grey << 8 | grey);
        }
        return exact;
    }

    private static int[] table(InputStream in) throws Exception {
        BufferedImage image = read(in);
        return image.getRGB(0, 0, 256, 256, null, 0, 256);
    }

    Model of(char state) {
        Model model = models[state];
        if(model == null) models[state] = model = make(States.of(state));
        return model;
    }

    Texture texture(String name) {
        return textures.computeIfAbsent(name, key -> {
            try(InputStream in = open("textures/" + key + ".png")) {
                return in == null ? missing : scale(read(in));
            } catch(Exception e) {
                return missing;
            }
        });
    }

    private InputStream open(String path) throws Exception {
        if(client == null) return null;
        var entry = client.getEntry("assets/minecraft/" + path);
        return entry == null ? null : client.getInputStream(entry);
    }

    private JsonObject json(String path) {
        JsonObject found = json.computeIfAbsent(path, key -> {
            try(InputStream in = open(key)) {
                return in == null ? new JsonObject() : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch(Exception e) {
                return new JsonObject();
            }
        });
        return found.isEmpty() ? null : found;
    }

    private Model make(BlockState state) {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        boolean light = state.getLightEmission() > 6;
        String custom = nexo.name(state);
        if(custom != null) {
            Path file = nexo.texture(custom);
            Texture texture = missing;
            if(file != null) try(InputStream in = Files.newInputStream(file)) {
                texture = scale(read(in));
            } catch(Exception e) {
                // the purple one says it
            }
            return new Model(new Part[]{ custom.startsWith("nexo:note") ? cube(texture) : cross(texture) }, Tint.NONE, 0, light);
        }
        if(client == null) return new Model(state.isAir() ? new Part[0] : new Part[]{ cube(flat(0xFF000000 | state.getBlock().defaultMapColor().col)) }, Tint.NONE, 0, light);

        List<Part> parts = new ArrayList<>();
        JsonObject definition = json("blockstates/" + id + ".json");
        if(definition != null) {
            Map<String, String> values = values(state);
            if(definition.has("variants")) {
                for(var variant : definition.getAsJsonObject("variants").entrySet()) {
                    if(!matches(variant.getKey(), values)) continue;
                    parts.add(part(variant.getValue()));
                    break;
                }
            } else if(definition.has("multipart")) {
                for(JsonElement element : definition.getAsJsonArray("multipart")) {
                    JsonObject piece = element.getAsJsonObject();
                    if(!piece.has("when") || when(piece.getAsJsonObject("when"), values)) parts.add(part(piece.get("apply")));
                }
            }
        }
        Tint tint = Tint.NONE;
        int fixed = 0;
        switch(id) {
            case "grass_block", "short_grass", "tall_grass", "fern", "large_fern", "sugar_cane", "bush", "pink_petals", "wildflowers" -> tint = Tint.GRASS;
            case "oak_leaves", "jungle_leaves", "acacia_leaves", "dark_oak_leaves", "mangrove_leaves", "vine" -> tint = Tint.FOLIAGE;
            case "leaf_litter" -> tint = Tint.DRY_FOLIAGE;
            case "birch_leaves" -> { tint = Tint.FIXED; fixed = 0x80A755; }
            case "spruce_leaves" -> { tint = Tint.FIXED; fixed = 0x619961; }
            case "lily_pad" -> { tint = Tint.FIXED; fixed = 0x208030; }
            default -> { }
        }
        return new Model(parts.toArray(Part[]::new), tint, fixed, light);
    }

    private static Map<String, String> values(BlockState state) {
        Map<String, String> values = new HashMap<>();
        String text = state.toString();
        int at = text.lastIndexOf('[');
        if(at >= 0) for(String pair : text.substring(at + 1, text.length() - 1).split(",")) values.put(pair.substring(0, pair.indexOf('=')), pair.substring(pair.indexOf('=') + 1));
        return values;
    }

    private static boolean matches(String key, Map<String, String> values) {
        if(key.isEmpty() || key.equals("normal")) return true;
        for(String pair : key.split(",")) if(!pair.substring(pair.indexOf('=') + 1).equals(values.get(pair.substring(0, pair.indexOf('='))))) return false;
        return true;
    }

    private static boolean when(JsonObject when, Map<String, String> values) {
        if(when.has("OR")) {
            for(JsonElement one : when.getAsJsonArray("OR")) if(when(one.getAsJsonObject(), values)) return true;
            return false;
        }
        if(when.has("AND")) {
            for(JsonElement one : when.getAsJsonArray("AND")) if(!when(one.getAsJsonObject(), values)) return false;
            return true;
        }
        for(var pair : when.entrySet()) if(!List.of(pair.getValue().getAsString().split("\\|")).contains(values.get(pair.getKey()))) return false;
        return true;
    }

    private Part part(JsonElement variant) {
        JsonObject object = variant.isJsonArray() ? variant.getAsJsonArray().get(0).getAsJsonObject() : variant.getAsJsonObject();
        return new Part(boxes(object.get("model").getAsString()), object.has("x") ? object.get("x").getAsInt() : 0, object.has("y") ? object.get("y").getAsInt() : 0);
    }

    private List<Box> boxes(String name) {
        Map<String, String> names = new HashMap<>();
        JsonArray elements = null;
        for(int depth = 0; name != null && depth < 12; depth++) {
            JsonObject model = json("models/" + name.replace("minecraft:", "") + ".json");
            if(model == null) break;
            if(model.has("textures")) for(var texture : model.getAsJsonObject("textures").entrySet()) {
                JsonElement value = texture.getValue();
                names.putIfAbsent(texture.getKey(), value.isJsonObject() ? value.getAsJsonObject().get("sprite").getAsString() : value.getAsString());
            }
            if(elements == null && model.has("elements")) elements = model.getAsJsonArray("elements");
            name = model.has("parent") ? model.get("parent").getAsString() : null;
        }
        List<Box> boxes = new ArrayList<>();
        if(elements != null) for(JsonElement element : elements) boxes.add(box(element.getAsJsonObject(), names));
        return boxes;
    }

    private static double[] three(JsonElement array) {
        JsonArray values = array.getAsJsonArray();
        return new double[]{ values.get(0).getAsDouble() / 16, values.get(1).getAsDouble() / 16, values.get(2).getAsDouble() / 16 };
    }

    private Box box(JsonObject element, Map<String, String> names) {
        double[] from = three(element.get("from")), to = three(element.get("to"));
        Face[] faces = new Face[6];
        JsonObject all = element.has("faces") ? element.getAsJsonObject("faces") : new JsonObject();
        for(int i = 0; i < 6; i++) {
            if(!all.has(SIDES[i])) continue;
            JsonObject face = all.getAsJsonObject(SIDES[i]);
            String texture = face.get("texture").getAsString();
            for(int depth = 0; depth < 8 && names.containsKey(texture.replace("#", "")); depth++) texture = names.get(texture.replace("#", ""));
            double[] uv = switch(i) {
                case 0 -> new double[]{ from[0], 1 - to[2], to[0], 1 - from[2] };
                case 1 -> new double[]{ from[0], from[2], to[0], to[2] };
                case 2 -> new double[]{ 1 - to[0], 1 - to[1], 1 - from[0], 1 - from[1] };
                case 3 -> new double[]{ from[0], 1 - to[1], to[0], 1 - from[1] };
                case 4 -> new double[]{ from[2], 1 - to[1], to[2], 1 - from[1] };
                default -> new double[]{ 1 - to[2], 1 - to[1], 1 - from[2], 1 - from[1] };
            };
            if(face.has("uv")) for(int j = 0; j < 4; j++) uv[j] = face.getAsJsonArray("uv").get(j).getAsDouble() / 16;
            faces[i] = new Face(texture(texture.replace("minecraft:", "")), uv[0], uv[1], uv[2], uv[3], face.has("rotation") ? face.get("rotation").getAsInt() / 90 : 0, face.has("tintindex"));
        }
        int axis = -1;
        double angle = 0, scale = 1;
        double[] origin = { 0.5, 0.5, 0.5 };
        if(element.has("rotation")) {
            JsonObject rotation = element.getAsJsonObject("rotation");
            if(rotation.has("axis")) {
                axis = "xyz".indexOf(rotation.get("axis").getAsString());
                angle = Math.toRadians(rotation.get("angle").getAsDouble());
                origin = three(rotation.get("origin"));
                if(rotation.has("rescale") && rotation.get("rescale").getAsBoolean()) scale = 1 / Math.cos(Math.abs(angle));
            }
        }
        return new Box(from, to, faces, axis, angle, origin, scale);
    }

    private static Part cube(Texture texture) {
        Face face = new Face(texture, 0, 0, 1, 1, 0, false);
        return new Part(List.of(new Box(new double[]{ 0, 0, 0 }, new double[]{ 1, 1, 1 }, new Face[]{ face, face, face, face, face, face }, -1, 0, null, 1)), 0, 0);
    }

    private static Part cross(Texture texture) {
        Face face = new Face(texture, 0, 0, 1, 1, 0, false);
        double[] center = { 0.5, 0.5, 0.5 };
        return new Part(List.of(
            new Box(new double[]{ 0.05, 0, 0.5 }, new double[]{ 0.95, 1, 0.5 }, new Face[]{ null, null, face, face, null, null }, 1, Math.PI / 4, center, Math.sqrt(2)),
            new Box(new double[]{ 0.5, 0, 0.05 }, new double[]{ 0.5, 1, 0.95 }, new Face[]{ null, null, null, null, face, face }, 1, Math.PI / 4, center, Math.sqrt(2))), 0, 0);
    }

    private static Texture flat(int color) {
        return new Texture(new int[][]{ { color } }, 1);
    }

    /** The first frame, when it is an animation. */
    private static Texture scale(BufferedImage image) {
        int size = Integer.highestOneBit(Math.min(image.getWidth(), image.getHeight()));
        List<int[]> levels = new ArrayList<>();
        levels.add(image.getRGB(0, 0, size, size, null, 0, size));
        for(int side = size / 2; side >= 1; side /= 2) {
            int[] big = levels.getLast(), small = new int[side * side];
            for(int i = 0; i < small.length; i++) {
                int x = i % side * 2, y = i / side * 2;
                long a = 0, r = 0, g = 0, b = 0;
                for(int j = 0; j < 4; j++) {
                    int color = big[(y + j / 2) * side * 2 + x + j % 2], alpha = color >>> 24;
                    a += alpha;
                    r += (long) (color >> 16 & 255) * alpha;
                    g += (long) (color >> 8 & 255) * alpha;
                    b += (long) (color & 255) * alpha;
                }
                // Leaves must stay as full from far as they are from close.
                small[i] = a == 0 ? 0 : (a >= 384 ? 255 : (int) (a / 4)) << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
            }
            levels.add(small);
        }
        return new Texture(levels.toArray(int[][]::new), size);
    }

    @Override
    public void close() throws Exception {
        if(client != null) client.close();
    }
}
