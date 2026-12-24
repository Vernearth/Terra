package com.dfsek.terra.bukkit.nms.dimension;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.timeline.Timeline;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.dfsek.terra.bukkit.nms.config.BiomeAttributes;


/**
 * Turns the {@code dimension} section of a pack into the files of a data pack. Starts from a vanilla dimension and changes
 * only what the section has. A wrong file would keep the server from starting, so everything goes through the codecs of
 * the game here: what can be left out is reported and left out, anything else fails the whole dimension.
 */
public final class DimensionBuilder {
    private static final Gson GSON = new Gson();
    
    /** Handled here instead of copied to the dimension type. */
    private static final Set<String> SPECIAL = Set.of("base", "sea_level", "attributes", "timelines");
    private static final Set<String> FIELDS = Set.of("has_skylight", "has_ceiling", "has_ender_dragon_fight", "coordinate_scale", "min_y", "height",
        "logical_height", "infiniburn", "ambient_light", "monster_spawn_light_level", "monster_spawn_block_light_limit", "skybox",
        "cardinal_light", "default_clock");
    
    /** Files by path inside {@code data/terra}, and what was left out of them. */
    public record Result(Map<String, JsonObject> files, List<Warning> warnings) {}
    
    /** @param option where it is in the pack.yml */
    public record Warning(String option, String text) {}
    
    private final String id;
    private final Map<?, ?> section;
    private final HolderLookup.Provider registries;
    private final RegistryOps<JsonElement> ops;
    private final Map<String, JsonObject> files = new Object2ObjectLinkedOpenHashMap<>();
    private final List<Warning> warnings = new ObjectArrayList<>();
    
    private DimensionBuilder(String id, Map<?, ?> section, HolderLookup.Provider registries) {
        this.id = id;
        this.section = section;
        this.registries = registries;
        this.ops = RegistryOps.create(JsonOps.INSTANCE, registries);
    }
    
    /** @throws IllegalArgumentException with the reason, when the dimension can't exist as written */
    public static Result build(String id, Map<?, ?> section, HolderLookup.Provider registries) {
        return new DimensionBuilder(id, section, registries).build();
    }
    
    /** The limits of the game, checked here first for a message that says what to change. */
    private static void checkHeight(JsonObject type) {
        if (!(type.get("min_y") instanceof JsonPrimitive minY && minY.isNumber() && type.get("height") instanceof JsonPrimitive height && height.isNumber())) {
            throw new IllegalArgumentException("min-y and height must be numbers");
        }
        int bottom = minY.getAsInt();
        int top = bottom + height.getAsInt();
        if (bottom % 16 != 0 || height.getAsInt() % 16 != 0) throw new IllegalArgumentException("min-y and height must be multiples of 16");
        if (height.getAsInt() < 16 || bottom < DimensionType.MIN_Y || top > DimensionType.MAX_Y + 1) {
            throw new IllegalArgumentException("the world would go from " + bottom + " to " + (top - 1) + ", the game allows from "
                + DimensionType.MIN_Y + " to " + DimensionType.MAX_Y);
        }
    }
    
    private void warn(String option, String text) {
        warnings.add(new Warning("dimension." + option, text));
    }
    
    private Result build() {
        Identifier base = Identifier.parse(String.valueOf(section.containsKey("base") ? section.get("base") : "overworld"));
        DimensionType vanilla = registries.lookupOrThrow(Registries.DIMENSION_TYPE).get(ResourceKey.create(Registries.DIMENSION_TYPE, base))
            .orElseThrow(() -> new IllegalArgumentException("no dimension " + base + " to use as base")).value();
        JsonObject type = DimensionType.DIRECT_CODEC.encodeStart(ops, vanilla).getOrThrow().getAsJsonObject();
        
        section.forEach((key, value) -> {
            String field = String.valueOf(key).replace('-', '_');
            if (FIELDS.contains(field)) type.add(field, GSON.toJsonTree(value));
            else if (!SPECIAL.contains(field)) warn(String.valueOf(key), "Unknown option: " + key);
        });
        if (section.containsKey("sea-level") && !(section.get("sea-level") instanceof Number)) warn("sea-level", "sea-level has to be a number");
        // Portals and chorus fruit reach the whole height unless the pack says otherwise.
        if (!section.containsKey("logical-height") && section.get("height") instanceof Number height) {
            boolean whole = vanilla.logicalHeight() == vanilla.height();
            type.addProperty("logical_height", whole ? height.intValue() : Math.min(vanilla.logicalHeight(), height.intValue()));
        }
        
        if (section.get("attributes") instanceof Map<?, ?> attributes) {
            JsonObject merged = type.has("attributes") ? type.getAsJsonObject("attributes") : new JsonObject();
            BiomeAttributes.toJson(attributes, ops, (name, text) -> warn("attributes." + name, text)).entrySet().forEach(entry -> merged.add(entry.getKey(), entry.getValue()));
            type.add("attributes", merged);
        }
        
        List<String> own = new ObjectArrayList<>();
        if (section.get("timelines") instanceof List<?> list) type.add("timelines", timelines(list, type, own));
        else if (section.containsKey("timelines")) warn("timelines", "timelines has to be a list (lines starting with \"- \")");
        
        checkHeight(type);
        validate(type, own);
        files.put("dimension_type/" + id + ".json", type);
        files.put("dimension/" + id + ".json", dimension(base));
        return new Result(files, warnings);
    }
    
    /** Our own timelines are not in the registry yet: the type is checked without them (each one was checked alone). */
    private void validate(JsonObject type, List<String> own) {
        JsonObject copy = type.deepCopy();
        if (!own.isEmpty()) {
            JsonArray known = new JsonArray();
            copy.getAsJsonArray("timelines").forEach(entry -> {
                if (!own.contains(entry.getAsString())) known.add(entry);
            });
            copy.add("timelines", known);
        }
        DimensionType.DIRECT_CODEC.parse(ops, copy).getOrThrow(IllegalArgumentException::new);
    }
    
    /**
     * The world itself. Terra takes the generator over, but the game needs a complete one: it answers for what the pack
     * leaves to vanilla (caves, decoration, structures).
     */
    private JsonObject dimension(Identifier base) {
        String path = base.getNamespace().equals("minecraft") ? base.getPath() : "overworld";
        JsonObject biomes = new JsonObject();
        biomes.addProperty("type", "minecraft:fixed");
        biomes.addProperty("biome", path.equals("the_nether") ? "minecraft:nether_wastes" : path.equals("the_end") ? "minecraft:the_end" : "minecraft:plains");
        JsonObject generator = new JsonObject();
        generator.addProperty("type", "minecraft:noise");
        generator.addProperty("settings", path.equals("the_nether") ? "minecraft:nether" : path.equals("the_end") ? "minecraft:end" : "minecraft:overworld");
        generator.add("biome_source", biomes);
        JsonObject dimension = new JsonObject();
        dimension.addProperty("type", TerraDimensions.NAMESPACE + ":" + id);
        dimension.add("generator", generator);
        return dimension;
    }
    
    // ------------------------------------------------------------------ timelines
    
    /** Ids ({@code minecraft:day}), tags ({@code #minecraft:in_overworld}) and timelines written right there. */
    private JsonArray timelines(List<?> list, JsonObject type, List<String> own) {
        Set<String> ids = new ObjectLinkedOpenHashSet<>();
        var registry = registries.lookupOrThrow(Registries.TIMELINE);
        int index = 0;
        for (Object entry : list) {
            index++;
            if (entry instanceof Map<?, ?> map) {
                String name = String.valueOf(map.containsKey("name") ? map.get("name") : index).toLowerCase(java.util.Locale.ROOT);
                JsonObject timeline = timeline(map, type, "Timeline " + name);
                String reference = TerraDimensions.NAMESPACE + ":" + id + "/" + name;
                if (timeline == null) continue;
                if (!Identifier.isValidPath(name)) {
                    warn("timelines", "Timeline " + name + ": the name only accepts a-z, 0-9, _ and -");
                    continue;
                }
                if (!ids.add(reference)) {
                    warn("timelines", "Timeline " + name + ": the name is used twice");
                    continue;
                }
                own.add(reference);
                files.put("timeline/" + id + "/" + name + ".json", timeline);
            } else if (String.valueOf(entry).startsWith("#")) {
                Identifier tag = Identifier.tryParse(String.valueOf(entry).substring(1));
                var holders = tag == null ? null : registry.get(TagKey.create(Registries.TIMELINE, tag)).orElse(null);
                if (holders == null) warn("timelines", "No timeline tag " + entry);
                else holders.stream().map(Holder::unwrapKey).forEach(key -> key.ifPresent(k -> ids.add(k.identifier().toString())));
            } else {
                Identifier known = Identifier.tryParse(String.valueOf(entry));
                if (known == null || registry.get(ResourceKey.create(Registries.TIMELINE, known)).isEmpty()) warn("timelines", "No timeline " + entry);
                else ids.add(known.toString());
            }
        }
        JsonArray array = new JsonArray();
        ids.forEach(array::add);
        return array;
    }
    
    private JsonObject timeline(Map<?, ?> map, JsonObject type, String where) {
        JsonObject json = new JsonObject();
        JsonElement clock = map.containsKey("clock") ? new JsonPrimitive(String.valueOf(map.get("clock"))) : type.get("default_clock");
        json.add("clock", clock != null ? clock : new JsonPrimitive("minecraft:overworld"));
        json.add("period_ticks", GSON.toJsonTree(map.containsKey("period-ticks") ? map.get("period-ticks") : 24000));
        JsonObject tracks = new JsonObject();
        if (map.get("tracks") instanceof Map<?, ?> section) section.forEach((name, value) -> {
            Identifier attribute = BiomeAttributes.find(String.valueOf(name));
            if (attribute == null || !(value instanceof Map<?, ?> track)) {
                warn("timelines", where + ": " + (attribute == null ? "unknown attribute " : "wrong track ") + name);
                return;
            }
            tracks.add(attribute.toString(), track(attribute, track));
        });
        json.add("tracks", tracks);
        var parsed = Timeline.DIRECT_CODEC.parse(ops, json);
        if (parsed.isSuccess()) return json;
        warn("timelines", where + ": " + BiomeAttributes.reason(parsed.error().orElseThrow().message()));
        return null;
    }
    
    /** {@code keyframes} can be the game's list of {ticks, value} or a short map of ticks to value. */
    private static JsonObject track(Identifier attribute, Map<?, ?> track) {
        Object modifier = track.get("modifier");
        JsonArray keyframes = new JsonArray();
        if (track.get("keyframes") instanceof Map<?, ?> frames) {
            frames.entrySet().stream().sorted(java.util.Comparator.comparingLong(frame -> ticks(frame.getKey())))
                .forEach(frame -> keyframes.add(keyframe(attribute, modifier, ticks(frame.getKey()), frame.getValue())));
        } else if (track.get("keyframes") instanceof List<?> frames) {
            for (Object frame : frames) if (frame instanceof Map<?, ?> f) keyframes.add(keyframe(attribute, modifier, ticks(f.get("ticks")), f.get("value")));
        }
        JsonObject json = new JsonObject();
        if (track.containsKey("ease")) json.add("ease", GSON.toJsonTree(track.get("ease")));
        if (modifier != null) json.add("modifier", GSON.toJsonTree(modifier));
        json.add("keyframes", keyframes);
        return json;
    }
    
    private static JsonObject keyframe(Identifier attribute, Object modifier, long ticks, Object value) {
        JsonObject json = new JsonObject();
        json.addProperty("ticks", ticks);
        json.add("value", BiomeAttributes.value(attribute, modifier, value));
        return json;
    }
    
    /** -1 (refused by the game, with a message) when it is not a number. */
    private static long ticks(Object value) {
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
