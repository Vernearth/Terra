package com.dfsek.terra.bukkit.nms.config;

import com.dfsek.terra.config.diagnostic.PackReports;
import com.dfsek.tectonic.api.config.template.dynamic.DynamicTemplate;
import com.dfsek.tectonic.api.config.template.dynamic.DynamicValue;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.attribute.AttributeTypes;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.level.biome.Biome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

import com.dfsek.terra.api.event.events.config.ConfigurationLoadEvent;
import com.dfsek.terra.api.properties.Properties;
import com.dfsek.terra.api.util.reflection.TypeKey;


/**
 * Every environment attribute of the game, straight from the {@code attributes} section of a biome.
 * <p>
 * The list comes from the game's registry, so attributes of later versions work without touching this class. Each one
 * answers to its id ({@code visual/sky_color}) and to a short name ({@code sky-color}). The value is what a data pack
 * would have: a plain value, or {@code {modifier: multiply, argument: 0.5}} to change the value of the layers below.
 * Each key is inherited on its own, like the other biome options.
 */
public final class BiomeAttributes implements Properties {
    private static final Logger LOGGER = LoggerFactory.getLogger(BiomeAttributes.class);
    private static final Gson GSON = new Gson();
    private static final TypeKey<RawValue> RAW = new TypeKey<>() {
    };
    
    /** The options of {@link VanillaBiomeProperties} in the same section. */
    private static final Set<String> NAMED = Set.of("fastlava", "cloudheight", "fog-start", "fog-end", "sky-fog-end", "cloud-fog-end",
        "water-fog-start", "water-fog-end", "sky-light-factor", "star-brightness", "music-volume");
    
    private final Map<Identifier, Object> values;
    /** The name the pack used for each one, to point at it. */
    private final Map<Identifier, String> written;
    
    private BiomeAttributes(Map<Identifier, Object> values, Map<Identifier, String> written) {
        this.values = values;
        this.written = written;
    }
    
    private String written(Identifier id) {
        return written.get(id);
    }
    
    private static void refused(String pack, String biome, String name, String title, String reason) {
        if (!PackReports.warn(pack, report -> report.refused("BIOME", biome, "attributes." + name, title, reason, names().keySet()))) {
            LOGGER.warn("Biome {}: {}. {}.", biome, title, reason);
        }
    }
    
    /** What the codecs of the game say, without the part that repeats the input. */
    public static String reason(String error) {
        String text = error.replaceAll("(?s)\\s*missed input:.*", "");
        java.util.regex.Matcher first = java.util.regex.Pattern.compile("(?s)^Failed to parse either\\. First: (.*?); Second: .*").matcher(text);
        return first.matches() ? first.group(1) : text;
    }
    
    /** Accepted name -> attribute. A short name shared by two attributes is left out: those need the full id. */
    private static Map<String, Identifier> names() {
        Map<String, Identifier> names = new Object2ObjectLinkedOpenHashMap<>();
        Map<String, Integer> uses = new Object2IntOpenHashMap<>();
        for (Identifier id : BuiltInRegistries.ENVIRONMENT_ATTRIBUTE.keySet()) uses.merge(shortName(id), 1, Integer::sum);
        for (Identifier id : BuiltInRegistries.ENVIRONMENT_ATTRIBUTE.keySet()) {
            names.put(id.getPath(), id);
            if (uses.get(shortName(id)) == 1) names.put(shortName(id), id);
        }
        return names;
    }
    
    private static String shortName(Identifier id) {
        return id.getPath().substring(id.getPath().lastIndexOf('/') + 1).replace('_', '-').toLowerCase(Locale.ROOT);
    }
    
    public static BiomeAttributes load(ConfigurationLoadEvent event, String biome) {
        Map<String, Identifier> names = names();
        DynamicTemplate.Builder builder = DynamicTemplate.builder().value("", value("attributes"));
        names.keySet().forEach(name -> builder.value(name, value("attributes." + name)));
        DynamicTemplate template = event.load(builder.build());
        
        if (template.get("", RawValue.class) instanceof RawValue(Map<?, ?> section)) {
            Set<String> unknown = new ObjectOpenHashSet<>();
            section.keySet().forEach(key -> unknown.add(String.valueOf(key)));
            unknown.removeAll(names.keySet());
            unknown.removeAll(NAMED);
            unknown.forEach(name -> refused(null, biome, name, "Unknown attribute: " + name, "The game has no environment attribute with this name, so it is ignored"));
        }
        
        Map<Identifier, Object> values = new Object2ObjectLinkedOpenHashMap<>();
        Map<Identifier, String> written = new Object2ObjectOpenHashMap<>();
        names.forEach((name, id) -> {
            RawValue raw = template.get(name, RawValue.class);
            // sky-light-factor and the like are read by VanillaBiomeProperties too, with the same meaning.
            if (raw != null && raw.value() != null && values.putIfAbsent(id, raw.value()) == null) written.put(id, name);
        });
        return new BiomeAttributes(values, written);
    }
    
    private static DynamicValue<RawValue> value(String path) {
        return DynamicValue.builder(path, RawValue.class).annotatedType(RAW.getAnnotatedType()).setDefault(null).build();
    }
    
    public boolean isEmpty() {
        return values.isEmpty();
    }
    
    /** Adds the attributes to the biome. A wrong one is reported and left out, the others still apply. */
    public void apply(Biome.BiomeBuilder builder, String pack, String biome, HolderLookup.Provider registries) {
        if (values.isEmpty()) return;
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        values.forEach((id, value) -> {
            EnvironmentAttribute<?> attribute = BuiltInRegistries.ENVIRONMENT_ATTRIBUTE.getValue(id);
            if (attribute == null) return;
            if (!attribute.isPositional()) {
                refused(pack, biome, written(id), "Attribute not allowed in a biome: " + shortName(id), "The game only accepts it in a dimension. Move it to dimension.attributes in the pack.yml");
                return;
            }
            JsonObject json = new JsonObject();
            json.add(id.toString(), json(attribute, value));
            EnvironmentAttributeMap.CODEC.parse(ops, json)
                .resultOrPartial(error -> refused(pack, biome, written(id), "Wrong value for the attribute " + shortName(id), reason(error)))
                .ifPresent(builder::putAttributes);
        });
    }
    
    /** The attribute with this id or short name (also the short names of {@link VanillaBiomeProperties}), or null. */
    public static Identifier find(String name) {
        Map<String, Identifier> names = names();
        String path = name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name;
        return names.get(switch (path) {
            case "fastlava" -> "fast-lava";
            case "cloudheight" -> "cloud-height";
            case "fog-start", "fog-end", "sky-fog-end", "cloud-fog-end", "water-fog-start", "water-fog-end" -> path + "-distance";
            default -> path;
        });
    }
    
    /** A whole section for a dimension, where every attribute is accepted. What is wrong goes to {@code warnings}. */
    public static JsonObject toJson(Map<?, ?> section, DynamicOps<JsonElement> ops, BiConsumer<String, String> warnings) {
        JsonObject result = new JsonObject();
        section.forEach((name, value) -> {
            Identifier id = find(String.valueOf(name));
            if (id == null) {
                warnings.accept(String.valueOf(name), "Unknown attribute: " + name);
                return;
            }
            JsonObject json = new JsonObject();
            json.add(id.toString(), json(BuiltInRegistries.ENVIRONMENT_ATTRIBUTE.getValue(id), value));
            EnvironmentAttributeMap.CODEC.parse(ops, json)
                .resultOrPartial(error -> warnings.accept(String.valueOf(name), "Wrong value for the attribute " + name + ": " + reason(error)))
                .ifPresent(valid -> result.add(id.toString(), json.get(id.toString())));
        });
        return result;
    }
    
    /** The value of a timeline keyframe: the argument of {@code modifier}, or a plain value without one. */
    public static JsonElement value(Identifier id, Object modifier, Object value) {
        EnvironmentAttribute<?> attribute = BuiltInRegistries.ENVIRONMENT_ATTRIBUTE.getValue(id);
        if (modifier == null) return json(attribute, value);
        JsonElement wrapped = json(attribute, Map.of("modifier", modifier, "argument", value == null ? "" : value));
        return wrapped.getAsJsonObject().get("argument");
    }
    
    private static JsonElement json(EnvironmentAttribute<?> attribute, Object value) {
        if (attribute.type() == AttributeTypes.ARGB_COLOR || attribute.type() == AttributeTypes.RGB_COLOR) {
            boolean transparent = attribute.type() == AttributeTypes.ARGB_COLOR;
            if (value instanceof Number number) return color(number, transparent);
            if (value instanceof Map<?, ?> map && map.get("argument") instanceof Number number) {
                JsonObject object = GSON.toJsonTree(map).getAsJsonObject();
                // The argument of alpha_blend has transparency even when the attribute has none.
                object.add("argument", color(number, transparent || "alpha_blend".equals(map.get("modifier"))));
                return object;
            }
        }
        return GSON.toJsonTree(value);
    }
    
    /** 0xRRGGBB (opaque) or 0xAARRGGBB, as the hexadecimal text the game reads. */
    private static JsonElement color(Number number, boolean transparent) {
        long color = number.longValue() & 0xFFFFFFFFL;
        if (!transparent) return new JsonPrimitive(String.format("#%06x", color & 0xFFFFFF));
        return new JsonPrimitive(String.format("#%08x", color <= 0xFFFFFF ? color | 0xFF000000L : color));
    }
}
