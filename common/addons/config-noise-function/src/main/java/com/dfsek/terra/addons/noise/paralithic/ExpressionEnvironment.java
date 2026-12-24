/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.paralithic;

import com.dfsek.paralithic.eval.parser.Mode;
import com.dfsek.paralithic.eval.parser.Parser;
import com.dfsek.paralithic.eval.parser.Parser.ParseOptions;
import com.dfsek.paralithic.eval.parser.Scope;
import com.dfsek.paralithic.eval.tokenizer.ParseError;
import com.dfsek.paralithic.eval.tokenizer.ParseException;
import com.dfsek.paralithic.functions.Function;
import com.dfsek.paralithic.lang.CompiledExpression;
import com.dfsek.paralithic.lang.Params;
import com.dfsek.paralithic.lang.Words;

import it.unimi.dsi.fastutil.objects.Object2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import com.dfsek.terra.addons.noise.config.templates.FunctionTemplate;
import com.dfsek.terra.addons.noise.paralithic.defined.UserDefinedFunction;
import com.dfsek.terra.addons.noise.paralithic.noise.ExpressionSource;
import com.dfsek.terra.addons.noise.paralithic.noise.NoiseFunction2;
import com.dfsek.terra.addons.noise.paralithic.noise.NoiseFunction3;
import com.dfsek.terra.addons.noise.samplers.noise.ExpressionFunction;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.config.PackParams;
import com.dfsek.terra.api.noise.NoiseSampler;


/** What every expression of a pack has besides what it declares: the values of the world, and the files of the pack to include. */
public class ExpressionEnvironment {
    private final ParseOptions options;
    private final ConfigPack pack;
    private final Mode mode;
    private final Params params;
    private final Map<String, Double> world;
    private final Map<String, Function> functions;
    /** What the world file of the pack adds, when it has one. */
    private volatile Map<String, ? extends Function> maps = Map.of();
    private volatile Words words = Words.NONE;
    private static final Pattern SPACE = Pattern.compile("\\b(xyz|xz|at|warp|grad|slope|lowres|include|out)\\b");
    private final Map<NoiseSampler, Function> samplers = new Reference2ObjectOpenHashMap<>(), flatSamplers = new Reference2ObjectOpenHashMap<>();
    private final Map<String, String> files = new ConcurrentHashMap<>();
    private final Map<FunctionTemplate, UserDefinedFunction> defined = new ConcurrentHashMap<>();

    public ExpressionEnvironment(ParseOptions options, ConfigPack pack, WorldValues world) {
        this.options = options;
        this.pack = pack;
        this.world = world.values();
        this.mode = world.mode();
        this.params = Params.fixed(PackParams.changed(world.pack()));
        this.functions = Map.of("worldSeed", new WorldSeedFunction(), "borderDistance", new BorderDistanceFunction(pack));
    }

    public ParseOptions options() {
        return options;
    }

    /** Values with a name that every expression has. */
    public Map<String, Double> constants() {
        return world;
    }

    /** From now on every expression can use these. */
    public void maps(Map<String, ? extends Function> maps) {
        this.maps = maps;
    }

    public void words(Words words) {
        this.words = words;
    }

    /** The numbers that can be tried in the game. */
    public PackParams params() {
        return new PackParams(() -> params.all().stream().map(param -> new PackParams.Value(param.name, param.initial, param.low, param.high, param.value)).toList());
    }

    /** A parser with everything of the pack. What the expression declares goes before it. */
    public Parser parser(Map<String, Function> declared) {
        Parser parser = new Parser(options).mode(mode).params(params).includes(this::read).words(words);
        functions.forEach(parser::registerFunction);
        maps.forEach(parser::registerFunction);
        declared.forEach(parser::registerFunction);
        return parser;
    }

    /** An expression of x, y and z. */
    public CompiledExpression compile(String expression, Map<String, Function> declared, Map<String, Double> variables, String... arguments)
    throws ParseException {
        Scope scope = new Scope();
        List<String> names = List.of(arguments);
        names.forEach(scope::addInvocationVariable);
        Map<String, Double> all = new Object2DoubleOpenHashMap<>(world);
        all.putAll(variables);
        all.forEach((name, value) -> {
            if(!names.contains(name)) scope.create(name, value);
        });
        try {
            return compile(expression, declared, scope, names);
        } catch(ParseException e) {
            // With all the samplers written into it there can be too much. Then they stay apart, as calls.
            Map<String, Function> plain = new Object2ObjectOpenHashMap<>(declared);
            plain.replaceAll((name, function) -> function instanceof ExpressionSource source ? source.plain() : function);
            if(plain.equals(declared)) throw e;
            try {
                return compile(expression, plain, scope, names);
            } catch(ParseException again) {
                throw e;
            }
        }
    }

    private CompiledExpression compile(String expression, Map<String, Function> declared, Scope scope, List<String> names) throws ParseException {
        Parser parser = parser(declared);
        if(names.contains("y")) parser.inner("y");
        return parser.compile(expression, scope);
    }

    /** A sampler as a function. The same sampler is always the same function: that is how an expression knows that two calls are one. */
    Function sampler(NoiseSampler sampler, boolean flat) {
        Map<NoiseSampler, Function> known = flat ? flatSamplers : samplers;
        synchronized(known) {
            Function found = known.get(sampler);
            if(found == null) known.put(sampler, found = make(sampler, flat));
            return found;
        }
    }

    private Function make(NoiseSampler sampler, boolean flat) {
        Function plain = flat ? new NoiseFunction2(sampler) : new NoiseFunction3(sampler);
        ExpressionFunction.Text text = sampler instanceof ExpressionFunction expression ? expression.text() : null;
        // What moves the space moves the one of the whole expression, and here it has to be only its own.
        if(text == null || SPACE.matcher(text.expression()).find()) return plain;
        Scope scope = new Scope();
        Map<String, Double> all = new Object2DoubleOpenHashMap<>(world);
        all.putAll(text.variables());
        List<String> parameters = flat ? List.of("x", "z") : List.of("x", "y", "z");
        // In two dimensions y is 0, as when it is asked for by itself.
        all.put("y", 0.0);
        parameters.forEach(all::remove);
        all.forEach(scope::create);
        try {
            return new ExpressionSource(parser(text.functions()).define(text.expression(), parameters, scope), plain);
        } catch(ParseException e) {
            return plain;
        }
    }

    /** A function of the pack: once for each pack, since what it includes and the world are of the pack. */
    public UserDefinedFunction defined(FunctionTemplate template) throws ParseException {
        UserDefinedFunction found = defined.get(template);
        if(found == null) defined.put(template, found = UserDefinedFunction.newInstance(template, this, world));
        return found;
    }

    public String read(String path) throws IOException {
        String text = files.get(path);
        if(text == null) {
            try(InputStream in = pack.getLoader().get(path)) {
                files.put(path, text = new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return text;
    }

    /** What an error says, without the place. */
    public static String message(ParseError error) {
        return error.getMessage().replaceFirst("^\\s*\\d+:\\s*\\d+:\\s*", "");
    }

    /** The errors with the lines they are in, and an arrow to the place. */
    public static String explain(String what, String expression, ParseException e) {
        String[] lines = expression.split("\n", -1);
        StringBuilder out = new StringBuilder(what).append(" has an error:");
        for(ParseError error : e.getErrors()) {
            int line = error.getPosition().getLine(), column = error.getPosition().getPos();
            out.append("\n  line ").append(line).append(", column ").append(column).append(": ").append(message(error));
            if(line >= 1 && line <= lines.length) {
                out.append("\n    ").append(lines[line - 1].replace('\t', ' ')).append("\n    ").append(" ".repeat(Math.max(0, column - 1))).append('^');
            }
        }
        return out.toString();
    }
}
