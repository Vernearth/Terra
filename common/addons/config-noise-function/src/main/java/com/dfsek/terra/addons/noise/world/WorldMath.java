/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import com.dfsek.paralithic.eval.parser.Parser;
import com.dfsek.paralithic.eval.parser.Scope;
import com.dfsek.paralithic.eval.tokenizer.ParseException;
import com.dfsek.paralithic.functions.Function;
import com.dfsek.paralithic.functions.dynamic.DynamicFunction;
import com.dfsek.paralithic.lang.CompiledExpression;
import com.dfsek.paralithic.lang.Placements;
import com.dfsek.paralithic.lang.RegionProgram;
import com.dfsek.paralithic.lang.WorldFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import it.unimi.dsi.fastutil.objects.Object2DoubleLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectRBTreeSet;
import java.io.IOException;
import java.util.*;

import com.dfsek.terra.addons.noise.config.DimensionApplicableNoiseSampler;
import com.dfsek.terra.addons.noise.config.templates.FunctionTemplate;
import com.dfsek.terra.addons.noise.paralithic.ExpressionEnvironment;
import com.dfsek.terra.addons.noise.paralithic.FunctionUtil;
import com.dfsek.terra.addons.noise.paralithic.noise.SeedContext;
import com.dfsek.terra.addons.noise.world.PackWords.Where;
import com.dfsek.terra.addons.noise.world.Staged.Stage;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.properties.Properties;
import com.dfsek.terra.api.structure.feature.Feature;
import com.dfsek.terra.api.world.WritableWorld;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.chunk.generation.util.Palette;
import com.dfsek.terra.api.world.landscape.*;


/**
 * The {@code world} file of a pack. Its maps and regions are made before the configs are read, so all of them can use them, and
 * its sections after, when the biomes, palettes and features they name exist.
 */
public final class WorldMath implements Properties, Overview {
    private static final Logger logger = LoggerFactory.getLogger(WorldMath.class);
    /** How many blocks the ground sections decide when they don't say it. */
    private static final int LAYERS = 8;

    private final ConfigPack pack;
    private final Platform platform;
    private final ExpressionEnvironment environment;
    private final String path, text;
    private final WorldFile file;
    private final NearbyBiomes nearby;
    private final Landscape landscape;
    private final Surface surface;

    private final Map<String, Function> functions = new Object2ObjectOpenHashMap<>();
    private final Map<String, String> broken = new Object2ObjectOpenHashMap<>();
    private final Map<String, MapFunction> maps = new Object2ObjectLinkedOpenHashMap<>();
    private final Set<String> warned = new ObjectOpenHashSet<>();
    private Things things;
    private PlaceFunction nearest;

    public WorldMath(ConfigPack pack, Platform platform, ExpressionEnvironment environment, String path) {
        this.pack = pack;
        this.platform = platform;
        this.environment = environment;
        this.path = path;
        this.nearby = new NearbyBiomes(pack, (int) (double) environment.constants().get("seaLevel"));
        this.landscape = new Landscape(this, (int) (double) environment.constants().get("minHeight"), (int) (double) environment.constants().get("maxHeight"));
        this.surface = new Surface(landscape);
        try {
            this.text = environment.read(path);
        } catch(IOException e) {
            throw new IllegalArgumentException("'world: " + path + "' in the pack.yml: there is no such file in the pack.", e);
        }
        try {
            this.file = new Parser(environment.options()).world(text);
        } catch(ParseException e) {
            // Without the cause: the reports would show that one, that doesn't know the file nor the line.
            throw new IllegalArgumentException(ExpressionEnvironment.explain(path, text, e));
        }
        environment.words(words(Where.PACK));
        pack.getContext().put(this);
        pack.getContext().put(landscape);
    }

    private PackWords words(Where where) {
        return new PackWords(where, this, nearby, surface, things);
    }

    /** With what the pack.yml declares: the maps and the regions, in the order of the file. */
    public void calculate(Map<String, DimensionApplicableNoiseSampler> samplers, Map<String, FunctionTemplate> declared) {
        try {
            functions.putAll(FunctionUtil.convertFunctionsAndSamplers(Map.of(), samplers, environment));
        } catch(ParseException e) {
            throw new IllegalStateException(e); // there are no functions in it
        }
        declared.forEach((name, template) -> {
            try {
                functions.put(name, environment.defined(template));
            } catch(ParseException e) {
                // It can be one for the configs, that uses a map. It is an error if the file calls it.
                broken.put(name, "'" + name + "' of the pack.yml can't be used here: " + ExpressionEnvironment.message(e.getErrors().get(0)));
            }
        });

        List<String> errors = new ObjectArrayList<>();
        for(WorldFile.Part part : file.parts()) {
            if(part instanceof WorldFile.Section) continue;
            if(functions.containsKey(part.name()) || broken.containsKey(part.name())) {
                logger.warn("{}, line {}: '{}' is also a sampler or function of the pack.yml. The configs use the one of the pack.yml.", path, part.line(), part.name());
            }
            Parser parser = parser(Where.MAPS);
            try {
                MapFunction made;
                if(part instanceof WorldFile.Region region) {
                    RegionProgram program = parser.region(region, scope());
                    warn(program.warnings());
                    made = new RegionFunction(region.name(), stage(program.dynamics()), program, region.size(), region.step());
                } else if(part instanceof WorldFile.Sites sites) {
                    CompiledExpression value = parser.compile(part, scope("x", "z"), null);
                    warn(value.warnings());
                    CompiledExpression when = sites.when() == null ? null : parser.compile(sites.when(), scope("x", "z"), null);
                    Set<DynamicFunction> used = new ObjectOpenHashSet<>(value.dynamics());
                    if(when != null) {
                        warn(when.warnings());
                        used.addAll(when.dynamics());
                    }
                    Stage stage = stage(used);
                    SiteFinder finder = new SiteFinder(part.name(), value, when, sites.cell(), sites.wide(), sites.steep());
                    made = finder.map(part.name(), stage, SiteFinder.DISTANCE);
                    maps.put(part.name() + "Level", finder.map(part.name() + "Level", stage, SiteFinder.LEVEL));
                    maps.put(part.name() + "Pick", finder.map(part.name() + "Pick", stage, SiteFinder.PICK));
                    landscape.sites().put(part.name(), finder);
                } else if(part instanceof WorldFile.Rivers rivers) {
                    CompiledExpression value = parser.compile(part, scope("x", "z"), null);
                    warn(value.warnings());
                    CompiledExpression into = rivers.into() == null ? null : parser.compile(rivers.into(), scope("x", "z"), null);
                    Set<DynamicFunction> used = new ObjectOpenHashSet<>(value.dynamics());
                    if(into != null) {
                        warn(into.warnings());
                        used.addAll(into.dynamics());
                    }
                    Stage stage = stage(used);
                    Double sea = environment.constants().get("seaLevel");
                    RiverNetwork network = new RiverNetwork(value, into, rivers.cell(), rivers.from(), rivers.wide(), rivers.forks(), rivers.caves(), sea == null ? 62 : sea.intValue() - 1);
                    made = network.map(part.name(), stage, RiverNetwork.DISTANCE);
                    maps.put(part.name() + "Level", network.map(part.name() + "Level", stage, RiverNetwork.LEVEL));
                    maps.put(part.name() + "Valley", network.map(part.name() + "Valley", stage, RiverNetwork.VALLEY));
                    maps.put(part.name() + "Flow", network.map(part.name() + "Flow", stage, RiverNetwork.FLOW));
                    maps.put(part.name() + "Cave", network.map(part.name() + "Cave", stage, RiverNetwork.CAVE));
                    maps.put(part.name() + "CaveLevel", network.map(part.name() + "CaveLevel", stage, RiverNetwork.CAVE_LEVEL));
                    maps.put(part.name() + "Spring", network.map(part.name() + "Spring", stage, RiverNetwork.SPRING));
                } else {
                    CompiledExpression value = parser.compile(part, scope("x", "z"), null);
                    warn(value.warnings());
                    made = new MapFunction.Columns(part.name(), stage(value.dynamics()), value, ((WorldFile.Map) part).every());
                }
                maps.put(part.name(), made);
            } catch(ParseException e) {
                errors.add(ExpressionEnvironment.explain(path, text, e));
                broken.put(part.name(), "'" + part.name() + "' has an error of its own");
            }
        }
        fail(errors);
        environment.maps(maps);
        environment.words(words(Where.CONFIGS));
    }

    private Parser parser(Where where) {
        Map<String, Function> all = new Object2ObjectOpenHashMap<>(functions);
        all.putAll(maps);
        return environment.parser(all).words(words(where));
    }

    private Scope scope(String... arguments) {
        Scope scope = new Scope();
        List<String> names = List.of(arguments);
        names.forEach(scope::addInvocationVariable);
        environment.constants().forEach((name, value) -> {
            if(!names.contains(name)) scope.create(name, value);
        });
        return scope;
    }

    private static Stage stage(Set<DynamicFunction> used) {
        Stage last = Stage.LAND;
        for(DynamicFunction function : used) {
            if(function instanceof Staged staged && staged.stage().compareTo(last) > 0) last = staged.stage();
        }
        return last;
    }

    private void warn(List<String> warnings) {
        for(String warning : warnings) if(warned.add(warning)) logger.warn("{}, {}", path, warning);
    }

    private static void fail(List<String> errors) {
        if(!errors.isEmpty()) throw new IllegalArgumentException(String.join("\n", errors));
    }

    // ------------------------------------------------------------------ sections

    /** With the biomes, palettes and features of the pack. */
    public void decide() {
        things = new Things(pack, platform);
        List<String> errors = new ObjectArrayList<>();
        nearby.biomes().forEach((id, written) -> {
            if(things.biome(id) == null) errors.add(written + ": " + none("biome", id, things.biomeNames()));
        });
        Set<String> tags = new ObjectRBTreeSet<>();
        things.biomes().forEach(biome -> tags.addAll(biome.getTags()));
        nearby.tags().forEach((tag, written) -> {
            if(!tags.contains(tag)) errors.add(written + ": " + none("biome with the tag", tag, tags));
        });

        Set<String> done = new ObjectOpenHashSet<>();
        for(WorldFile.Part part : file.parts()) {
            if(!(part instanceof WorldFile.Section section)) continue;
            try {
                String what = section(section);
                if(!done.add(what)) throw new IllegalArgumentException("There are two sections for " + what);
            } catch(ParseException e) {
                errors.add(ExpressionEnvironment.explain(path, text, e));
            } catch(IllegalArgumentException e) {
                errors.add(path + ", line " + part.line() + ": " + e.getMessage());
            }
        }
        if(errors.isEmpty()) {
            try {
                file.check();
            } catch(ParseException e) {
                errors.add(ExpressionEnvironment.explain(path, text, e));
            }
        }
        fail(errors);
    }

    /** @return what it decides */
    private String section(WorldFile.Section section) throws ParseException {
        String argument = section.argument();
        switch(section.name()) {
            case "biome" -> {
                PackWords words = words(Where.BIOME);
                CompiledExpression value = parser(Where.BIOME).words(words).compile(section, scope("x", "z"), "biome");
                needs(section, value.dynamics(), Stage.LAND);
                warn(value.warnings());
                landscape.biomes(new Biomes(value, words.biomes().stream().map(things::biome).toList(), things));
                return "the biomes";
            }
            case "ground" -> {
                boolean caves = "caves".equals(argument);
                int layers = LAYERS;
                if(argument != null && !caves) {
                    try {
                        layers = (int) Double.parseDouble(argument);
                    } catch(NumberFormatException e) {
                        throw new IllegalArgumentException("It is ground { ... }, ground 20 { ... } for more layers, or ground caves { ... }");
                    }
                    if(layers < 1 || layers > 256) throw new IllegalArgumentException("The ground can have from 1 to 256 layers");
                }
                CompiledExpression value = parser(Where.GROUND).compile(section, scope("x", "y", "z", "depth", "biome"), "block");
                needs(section, value.dynamics(), Stage.RELIEF);
                warn(value.warnings());
                Ground ground = new Ground(value, layers, things.blocks(), things);
                if(caves) landscape.caves(ground);
                else landscape.ground(ground);
                return caves ? "the ground of the caves" : "the ground";
            }
            default -> {
                List<String> stages = pack.getStages().stream().filter(PlantStage.class::isInstance).map(stage -> ((PlantStage) stage).getID()).toList();
                if(stages.isEmpty()) throw new IllegalArgumentException("plants needs a stage of type FEATURE in the pack.yml");
                String stage = argument == null ? stages.get(stages.size() - 1) : argument;
                if(!stages.contains(stage)) throw new IllegalArgumentException(none("stage", stage, stages) + " The pack.yml has " + String.join(", ", stages));
                Placements placements = parser(Where.PLANTS).places(section, scope("x", "z", "biome"), "plant");
                warn(placements.warnings());
                landscape.plants(stage, new Plants(placements, things, landscape));
                return "the plants of " + stage;
            }
        }
    }

    private static void needs(WorldFile.Section section, Set<DynamicFunction> used, Stage most) {
        for(DynamicFunction function : used) {
            if(function instanceof Staged staged && staged.stage().compareTo(most) > 0) {
                throw new IllegalArgumentException(section.name() + " uses " + staged.written() + ", that needs " + staged.stage().needs + ", and that comes after it");
            }
        }
    }

    private record Biomes(CompiledExpression value, Collection<Biome> possible, Things things) implements BiomeSection {
        @Override
        public Biome at(long seed, int x, int z) {
            return things.biome((int) value.evaluate(SeedContext.of(seed), x, z));
        }
    }


    private record Ground(CompiledExpression value, int layers, Palette[] blocks, Things things) implements GroundSection {
        @Override
        public Palette at(long seed, int x, int y, int z, int depth, Biome biome) {
            return blocks[(int) value.evaluate(SeedContext.of(seed), x, y, z, depth, things.number(biome))];
        }
    }


    private record Plants(Placements placements, Things things, Landscape landscape) implements PlantSection {
        @Override
        public List<Feature> at(long seed, WritableWorld world, int x, int z, int surface, Biome biome, boolean near) {
            IntList found = placements.at(new PlantsContext(seed, things, near ? landscape : null, world, x, z, surface), x, z,
                things.number(biome));
            if(found.isEmpty()) return List.of();
            Feature[] plants = new Feature[found.size()];
            for(int i = 0; i < plants.length; i++) plants[i] = things.plants().get(found.getInt(i));
            return ObjectArrayList.wrap(plants);
        }
    }

    // ------------------------------------------------------------------ what the names ask

    synchronized PlaceFunction nearestBiome() {
        if(nearest == null) nearest = nearby.nearest(things::number);
        return nearest;
    }

    String path() {
        return path;
    }

    Set<String> names() {
        return maps.keySet();
    }

    /** Why a name of the file, or of the pack, is not known where it is used. */
    String explain(String name) {
        if(broken.containsKey(name)) return broken.get(name);
        for(WorldFile.Part part : file.parts()) {
            if(part instanceof WorldFile.Section || !part.name().equals(name)) continue;
            return "'" + name + "' is made in " + path + ", line " + part.line() + ", and that comes after this";
        }
        return null;
    }

    static String none(String kind, String name, Collection<String> known) {
        String best = null;
        int least = Math.max(2, name.length() / 3) + 1;
        for(String other : known) {
            int far = far(name.toLowerCase(Locale.ROOT), other.toLowerCase(Locale.ROOT));
            if(far < least) {
                least = far;
                best = other;
            }
        }
        return "There is no " + kind + " '" + name + "'." + (best == null ? "" : " Did you mean '" + best + "'?");
    }

    /** How many letters to change from one to the other. */
    private static int far(String a, String b) {
        int[] row = new int[b.length() + 1];
        for(int j = 0; j < row.length; j++) row[j] = j;
        for(int i = 1; i <= a.length(); i++) {
            int corner = row[0];
            row[0] = i;
            for(int j = 1; j <= b.length(); j++) {
                int change = corner + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                corner = row[j];
                row[j] = Math.min(change, Math.min(row[j], row[j - 1]) + 1);
            }
        }
        return row[b.length()];
    }

    // ------------------------------------------------------------------ for the tools

    private record Shown(MapFunction map) implements NoiseSampler {
        @Override
        public double noise(long seed, double x, double z) {
            return map.at(seed, x, z);
        }

        @Override
        public double noise(long seed, double x, double y, double z) {
            return map.at(seed, x, z);
        }
    }

    @Override
    public Map<String, NoiseSampler> maps() {
        Map<String, NoiseSampler> shown = new Object2ObjectLinkedOpenHashMap<>();
        maps.forEach((name, map) -> shown.put(name, new Shown(map)));
        return shown;
    }

    @Override
    public Map<String, String> at(long seed, int x, int z) {
        Map<String, String> out = new Object2ObjectLinkedOpenHashMap<>();
        maps.forEach((name, map) -> out.put(name, number(map.at(seed, x, z))));
        if(landscape.biomes() != null) out.put("biome section", landscape.biomes().at(seed, x, z).getID());
        SeedContext context = SeedContext.of(seed);
        for(PlaceFunction function : List.of(surface.surface, surface.slope, surface.facing, surface.waterLevel, surface.waterDistance)) {
            out.put(function.written(), number(function.eval(context, x, z)));
        }
        out.put("nearestBiome", things.biome((int) nearestBiome().eval(context, x, z)).getID());
        return out;
    }

    private static String number(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.4f", value);
    }

    @Override
    public Map<String, Double> regions() {
        Map<String, Double> out = new Object2DoubleLinkedOpenHashMap<>();
        maps.forEach((name, map) -> {
            if(map instanceof RegionFunction region) out.put(name, region.millis());
        });
        return out;
    }
}
