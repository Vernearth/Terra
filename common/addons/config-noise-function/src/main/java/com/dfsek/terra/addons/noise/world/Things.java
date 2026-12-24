/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.registry.Registry;
import com.dfsek.terra.api.structure.feature.Feature;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.chunk.generation.util.Palette;


/** The biomes, blocks, palettes and plants of a pack, each with a number: that is what an expression works with. */
final class Things {
    /** In the blocks and in the plants: the ones the biome has. */
    static final int OF_THE_BIOME = 0;
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]+");

    private record Single(BlockState state) implements Palette {
        @Override
        public BlockState get(int layer, double x, double y, double z, long seed) {
            return state;
        }
    }

    private final Platform platform;
    private final Registry<Palette> palettes;
    private final Registry<Feature> features;
    private final List<Biome> biomes;
    private final Reference2IntOpenHashMap<Biome> biomeNumbers = new Reference2IntOpenHashMap<>();
    private final Map<String, Integer> biomeNames = new Object2IntOpenHashMap<>(), blockNames = new Object2IntOpenHashMap<>(), plantNames = new Object2IntOpenHashMap<>();

    private final List<Palette> blocks = new CopyOnWriteArrayList<>();
    private final List<Feature> plants = new ObjectArrayList<>();
    /** Every state seen in the world, with the number of its block. */
    private final Map<Object, Integer> seen = new ConcurrentHashMap<>();
    private final Map<Integer, BlockState> examples = new ConcurrentHashMap<>();

    /** Only when the biomes, palettes and features of the pack are loaded. */
    Things(ConfigPack pack, Platform platform) {
        this.platform = platform;
        this.palettes = pack.getRegistry(Palette.class);
        this.features = pack.getRegistry(Feature.class);
        this.biomes = List.copyOf(pack.getRegistry(Biome.class).entries());
        biomeNumbers.defaultReturnValue(-1);
        for(int i = 0; i < biomes.size(); i++) {
            biomeNumbers.put(biomes.get(i), i);
            biomeNames.put(biomes.get(i).getID(), i);
        }
        blocks.add(null);
        plants.add(null);
        // Nor is 1 a plant: a choice between 0 and 1 is what a condition is, and would become one
        plants.add(null);
    }

    // ---- by name: null when there is none

    Integer biome(String name) {
        return biomeNames.get(name);
    }

    synchronized Integer block(String name) {
        Integer known = blockNames.get(name);
        if(known == null) {
            blockNames.put(name, known = find(name));
        }
        return known < 0 ? null : known;
    }

    private int find(String name) {
        if(ID.matcher(name).matches()) {
            Palette palette = palettes == null ? null : palettes.getByID(name).orElse(null);
            if(palette != null) return add(palette);
        }
        if(!name.equals(name.toLowerCase(Locale.ROOT)) || name.isBlank()) return -1;
        String text = name.indexOf(':') < 0 ? "minecraft:" + name : name;
        BlockState state = platform.getWorldHandle().findBlockState(text);
        return state == null ? -1 : number(text, state);
    }

    private synchronized int number(String text, BlockState state) {
        Integer known = blockNames.get(text);
        if(known != null && known >= 0) return known;
        int number = add(new Single(state));
        blockNames.put(text, number);
        // Blocks of plugins, and states written in another order, are found in the world by the whole name of the state
        if(text.indexOf('[') >= 0 || !text.startsWith("minecraft:")) blockNames.putIfAbsent(state.getAsString(), number);
        examples.put(number, state);
        return number;
    }

    private int add(Palette palette) {
        blocks.add(palette);
        return blocks.size() - 1;
    }

    synchronized Integer plant(String name) {
        Integer known = plantNames.get(name);
        if(known != null) return known;
        Feature feature = features == null || !ID.matcher(name).matches() ? null : features.getByID(name).orElse(null);
        if(feature == null) return null;
        plants.add(feature);
        plantNames.put(name, plants.size() - 1);
        return plants.size() - 1;
    }

    // ---- by number

    Biome biome(int number) {
        return biomes.get(number);
    }

    int number(Biome biome) {
        return biomeNumbers.getInt(biome);
    }

    Palette[] blocks() {
        return blocks.toArray(new Palette[0]);
    }

    List<Feature> plants() {
        return plants;
    }

    /** A block of the world has the number of its exact state when a file has it by that, and if not the one of the block. */
    int number(BlockState state) {
        Integer known = seen.get(state.getHandle());
        if(known != null) return known;
        String exact = state.getAsString(), name = exact.indexOf('[') < 0 ? exact : exact.substring(0, exact.indexOf('['));
        Integer number;
        synchronized(this) {
            number = blockNames.get(exact);
        }
        if(number == null || number < 0) number = number(name, state);
        seen.put(state.getHandle(), number);
        return number;
    }

    boolean tagged(int block, String tag) {
        BlockState state = examples.get(block);
        return state != null && state.is(tag);
    }

    // ---- to suggest

    Collection<String> biomeNames() {
        return biomeNames.keySet();
    }

    Collection<String> blockNames() {
        List<String> names = new ObjectArrayList<>(platform.getWorldHandle().blockNames());
        if(palettes != null) palettes.keys().forEach(key -> names.add(key.getID()));
        return names;
    }

    Collection<String> plantNames() {
        return features == null ? List.of() : features.keys().stream().map(key -> key.getID()).toList();
    }

    Collection<Biome> biomes() {
        return biomes;
    }
}
