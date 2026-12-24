/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import com.dfsek.paralithic.lang.Words;

import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import com.dfsek.terra.addons.noise.world.Staged.Stage;


/** The names an expression of the pack can use besides numbers, by where it is. */
final class PackWords implements Words {
    enum Where {
        /** The samplers and functions of the pack.yml, that the world file can use: they come before everything in it. */
        PACK,
        /** The maps of the world file. */
        MAPS,
        /** The expressions in the configs. */
        CONFIGS, BIOME, GROUND, PLANTS;

        boolean section() {
            return this == BIOME || this == GROUND || this == PLANTS;
        }
    }

    private static final Set<String> FAR = Set.of("biomeDistance", "tagDistance"), RELIEF = Set.of("surface", "slope", "facing", "shade", "wind", "moisture", "overWater", "waterLevel", "waterDistance");

    private final Where where;
    private final WorldMath world;
    private final NearbyBiomes nearby;
    private final Surface surface;
    /** Null where the names of the pack are not known yet. */
    private final Things things;
    private final AtomicInteger draws = new AtomicInteger();
    private final Set<Integer> biomes = new IntLinkedOpenHashSet();

    PackWords(Where where, WorldMath world, NearbyBiomes nearby, Surface surface, Things things) {
        this.where = where;
        this.world = world;
        this.nearby = nearby;
        this.surface = surface;
        this.things = things;
    }

    /** The biomes that were named. */
    Set<Integer> biomes() {
        return biomes;
    }

    @Override
    public Map<String, Integer> things(String name) {
        if(!where.section()) return Map.of();
        Map<String, Integer> found = new Object2IntLinkedOpenHashMap<>();
        Integer biome = things.biome(name);
        if(biome != null) {
            biomes.add(biome);
            found.put("biome", biome);
        }
        if(where != Where.BIOME) {
            Integer block = where == Where.GROUND && name.equals("biome.ground") ? Integer.valueOf(Things.OF_THE_BIOME) : things.block(name);
            if(block != null) found.put("block", block);
        }
        if(where == Where.PLANTS) {
            Integer plant = name.equals("biome.plants") ? Integer.valueOf(Things.OF_THE_BIOME) : things.plant(name);
            if(plant != null) found.put("plant", plant);
        }
        return found;
    }

    @Override
    public Value value(String name) {
        if(where == Where.PACK) return null;
        switch(name) {
            case "surface" -> {
                return new Value(surface.surface, null);
            }
            case "slope" -> {
                return new Value(surface.slope, null);
            }
            case "facing" -> {
                return new Value(surface.facing, null);
            }
            case "shade" -> {
                return new Value(surface.shade, null);
            }
            case "wind" -> {
                return new Value(surface.wind, null);
            }
            case "moisture" -> {
                return new Value(surface.moisture, null);
            }
            case "overWater" -> {
                return new Value(surface.overWater, null);
            }
            case "waterLevel" -> {
                return new Value(surface.waterLevel, null);
            }
            case "waterDistance" -> {
                return new Value(surface.waterDistance, null);
            }
            default -> {
            }
        }
        if(where != Where.GROUND && where != Where.PLANTS) return null;
        if(name.equals("biome")) return new Value(null, "biome");
        if(name.equals("nearestBiome")) return new Value(world.nearestBiome(), "biome");
        if(where != Where.PLANTS) return null;
        return switch(name) {
            case "block" -> new Value(PlantsContext.BLOCK, "block");
            case "space" -> new Value(PlantsContext.SPACE, null);
            case "taken" -> new Value(PlantsContext.TAKEN, null);
            default -> null;
        };
    }

    private record Named(int place, int numbers, String usage, java.util.function.Function<String, PlaceFunction> made) implements Naming {
        @Override
        public PlaceFunction with(String name, int numbers) {
            if(numbers != this.numbers) throw new IllegalArgumentException("It is written " + usage);
            return made.apply(name);
        }
    }

    @Override
    public Naming naming(String name) {
        if(where == Where.PACK) return null;
        if(name.equals("biomeDistance")) return new Named(0, 0, "biomeDistance(OCEAN)", id -> {
            if(things != null && things.biome(id) == null) throw new IllegalArgumentException(WorldMath.none("biome", id, things.biomeNames()));
            return nearby.toBiome(id);
        });
        if(name.equals("tagDistance")) return new Named(0, 0, "tagDistance(\"ocean\")", nearby::toTag);
        if(name.equals("hasTag") && (where == Where.GROUND || where == Where.PLANTS)) return new Named(0, 0, "hasTag(\"river\")", tag -> {
            BitSet with = new BitSet();
            things.biomes().forEach(biome -> {
                if(biome.getTags().contains(tag)) with.set(things.number(biome));
            });
            return new PlaceFunction("hasTag", Stage.LAND, 0, List.of("biome"), (context, args) -> args[0] >= 0 && with.get((int) args[0]) ? 1 : 0);
        });
        if(where != Where.PLANTS) return null;
        if(name.equals("isTag")) return new Named(1, 1, "isTag(block, \"minecraft:dirt\")", tag ->
            new PlaceFunction("isTag", Stage.LAND, 1, List.of(), (context, args) -> things.tagged((int) args[0], tag) ? 1 : 0));
        if(name.equals("chance")) return new Naming() {
            @Override
            public int place() {
                return -1;
            }

            @Override
            public PlaceFunction with(String none, int numbers) {
                if(numbers != 1 && numbers != 2) throw new IllegalArgumentException("It is written chance(0.4), or chance(0.4, 7) to keep the same draw");
                if(numbers == 2) return new PlaceFunction("chance", Stage.LAND, 2, List.of("x", "z"),
                    (context, args) -> draw(context.world(), (int) args[2], (int) args[3], (long) args[1]) < args[0] ? 1 : 0);
                long salt = 0x5EED0000L + draws.getAndIncrement();
                return new PlaceFunction("chance", Stage.LAND, 1, List.of("x", "z"),
                    (context, args) -> draw(context.world(), (int) args[1], (int) args[2], salt) < args[0] ? 1 : 0);
            }
        };
        return null;
    }

    /** From 0 to 1, always the same for a column. */
    private static double draw(long seed, int x, int z, long salt) {
        long h = seed * 0x9E3779B97F4A7C15L + x * 0xBF58476D1CE4E5B9L + z * 0x94D049BB133111EBL + salt * 0xD1342543DE82EF95L;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h >>> 11) * 0x1.0p-53;
    }

    @Override
    public String explain(String name) {
        String map = world.explain(name);
        if(map != null) return map;
        if(where == Where.PACK) {
            return FAR.contains(name) || RELIEF.contains(name) ? "'" + name + "' can't be used in the samplers and functions of the pack.yml: they come before the biomes. Use it in " +
                                                                 world.path() + " or in the configs" : null;
        }
        return switch(name) {
            case "biome", "nearestBiome", "hasTag" -> "'" + name + "' is only for ground and plants. In what shapes the land it would make a step at the border: use " +
                                                      "biomeDistance(NAME), that changes little by little, as lerp(a, b, smoothstep(0, 40, biomeDistance(NAME)))";
            case "block", "space", "taken", "isTag", "chance" -> "'" + name + "' is only for plants";
            case "biome.ground" -> "'biome.ground' is only for ground";
            case "biome.plants" -> "'biome.plants' is only for plants";
            case "depth" -> where == Where.CONFIGS ? null : "'depth' is only for ground";
            case "y" -> "There is no y here: this is decided once for the whole column" + (where == Where.PLANTS ? ". The height of the ground is surface" : "");
            default -> null;
        };
    }

    @Override
    public Collection<String> names() {
        List<String> names = new ObjectArrayList<>(world.names());
        if(where != Where.PACK) {
            names.addAll(RELIEF);
        }
        if(!where.section()) return names;
        names.addAll(things.biomeNames());
        if(where != Where.BIOME) {
            names.addAll(List.of("biome", "nearestBiome"));
            names.addAll(things.blockNames());
        }
        if(where == Where.PLANTS) {
            names.addAll(List.of("block", "space", "taken"));
            names.addAll(things.plantNames());
        }
        return names;
    }
}
