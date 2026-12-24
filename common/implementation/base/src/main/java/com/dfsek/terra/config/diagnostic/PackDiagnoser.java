package com.dfsek.terra.config.diagnostic;

import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.nodes.ScalarNode;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.dfsek.terra.config.diagnostic.PackSource.Definition;
import com.dfsek.terra.config.diagnostic.PackSource.Doc;
import com.dfsek.terra.config.diagnostic.PackSource.Spot;


/**
 * Turns the exceptions of a pack into {@link PackProblem}s.
 * <p>
 * An exception knows the options it went through, not the files: a wrong biome in a stage is reported against pack.yml,
 * which only points at the distribution. So the path in the message is walked again over the files ({@link PackSource}),
 * following the same references, and the wrong name itself is searched when that stops early.
 */
public final class PackDiagnoser {
    private static final Pattern CONFIGURATION = Pattern.compile("\\n\\tConfiguration: (.*)");
    private static final Pattern MESSAGE = Pattern.compile("\\n\\tMessage: (.*?)(?=\\n+\\tPath: |\\n+\\tFull Path: |\\z)", Pattern.DOTALL);
    private static final Pattern LEVEL = Pattern.compile("(From configuration|In entry|At index) \"?(.*?)\"?\\s*(?:\\n|\\z)");
    private static final Pattern NO_SUCH = Pattern.compile("No such (.+?) matching \"(.*?)\" was found in this registry", Pattern.DOTALL);
    private static final Pattern LISTED = Pattern.compile("\\n - (\\S+)");
    private static final Pattern PLACEHOLDERS = Pattern.compile("Biome Pipeline leaks placeholder biomes?:? ((?:\"[^\"]*\"(?:, )?)+)");
    private static final Pattern QUOTED = Pattern.compile("\"([^\"]*)\"");
    private static final Pattern NO_BIOME = Pattern.compile("No such biome: (\\S+)");
    private static final Pattern MISSING = Pattern.compile("Value \"(.*?)\" was not found in the provided config");
    private static final Pattern NO_PARENT = Pattern.compile("No such config \"(.*?)\"\\. Specified as parent of \"(.*?)\"");
    private static final Pattern CIRCULAR = Pattern.compile("(?i)circular");
    private static final Pattern NO_META_FILE = Pattern.compile("Cannot fetch metavalue: No such config: (.*)");
    private static final Pattern NO_META_KEY = Pattern.compile("Cannot fetch metavalue: No such key (.*) in configuration (.*)");
    private static final Pattern BLOCK = Pattern.compile("(?:Could not parse data|Invalid block data|Unknown block): (\\S+)");
    private static final Pattern POSITION = Pattern.compile("(\\d+):(\\d+)\\s*$");
    private static final Pattern EXPRESSION_PLACE = Pattern.compile("line (\\d+), column (\\d+): ([^\n]*)");
    private static final Pattern CAST = Pattern.compile("class (\\S+) cannot be cast to class (\\S+)");
    private static final Pattern NUMBER = Pattern.compile("For input string: \"(.*?)\"");

    /** How different a name can be and still be suggested (0 = equal, 1 = nothing in common). */
    private static final double SIMILAR = 0.34;

    /** Block ids for the suggestions, without namespace. The platform fills it in. */
    private static volatile Supplier<Collection<String>> blocks = List::of;

    private final String pack;
    private final PackSource source;
    private final List<PackProblem> problems = new ObjectArrayList<>();
    /** Configs that failed: who uses them fails too, and that is not worth telling. */
    private final Set<String> failed = new ObjectLinkedOpenHashSet<>();

    /** @param source folder or zip of the pack */
    public PackDiagnoser(String pack, File source) {
        this.pack = pack;
        this.source = new PackSource(source);
    }

    public static void setBlocks(Supplier<Collection<String>> ids) {
        blocks = ids;
    }

    // ------------------------------------------------------------------ entry points

    /** The problems behind a pack that did not load. Never empty. */
    public List<PackProblem> diagnose(Throwable error) {
        // A file that does not parse explains everything else, and the loader stops at the first one.
        source.docs().values().stream().filter(doc -> doc.error() != null).forEach(this::syntax);
        if (problems.isEmpty()) {
            if (error instanceof PackLoadException several) {
                several.getFailures().stream().map(PackLoadException.Failure::config).filter(Objects::nonNull).forEach(config -> {
                    failed.add(config);
                    // Before its type is known, a config is only a file.
                    Spot file = source.config(config, null);
                    source.definitions().stream().filter(definition -> file != null && definition.spot().doc() == file.doc()).map(Definition::id).forEach(failed::add);
                });
                several.getFailures().forEach(failure -> explain(failure.cause(), failure.type(), failure.config()));
            } else {
                explain(error, null, null);
            }
            // Often the reason of what is above: the id that is missing is written twice as another one.
            duplicates();
        }
        return merged();
    }

    /** Configs of the same type with the same id: only the last one loaded exists. */
    public List<PackProblem> duplicates() {
        Map<String, List<Definition>> byId = new Object2ObjectLinkedOpenHashMap<>();
        for (Definition definition : source.definitions()) {
            if (definition.type() == null) continue;
            String type = definition.type().substring(definition.type().indexOf(':') + 1);
            byId.computeIfAbsent(type + " " + definition.id(), key -> new ObjectArrayList<>()).add(definition);
        }
        byId.values().stream().filter(same -> same.size() > 1).forEach(same -> {
            Definition last = same.getLast();
            new Found("Two configs with the same id: " + last.id(), last.spot()).warning()
                .why("Every " + last.type() + " needs an id of its own. Only one of these exists in the game, the other is ignored.")
                .fix("Change the id in one of the files, or delete the one you don't use.")
                .others(same.subList(0, same.size() - 1).stream().map(Definition::spot).toList()).add();
        });
        return merged();
    }

    /** A block that does not exist, which the platform replaced by air. */
    public List<PackProblem> unknownBlock(String data, String reason) {
        block(data, reason, null, true, null);
        return merged();
    }

    /** A name that a script uses and does not exist. */
    public List<PackProblem> notFound(String kind, String name) {
        String file = null;
        int line = 0;
        for (Doc doc : source.docs().values()) { // scripts first: they are who asks for it
            if (!doc.path().endsWith(".tesf") || line > 0) continue;
            for (int i = 0; i < doc.lines().size() && line == 0; i++) if (doc.lines().get(i).contains("\"" + name + "\"")) line = i + 1;
            if (line > 0) file = doc.path();
        }
        if (file == null) {
            new Found(kind + " not found: " + name, written(name, null)).warning().why("A script of the pack uses it, and it does not exist.")
                .fix(suggest(name, withScripts(ids(null, false)), this::definedAt)).add();
        } else {
            problems.add(new PackProblem(pack, true, kind + " not found: " + name, file, line, 0, snippet(source.doc(file), line),
                List.of("This script uses it, and it does not exist. That part is not placed."), suggest(name, withScripts(ids(null, false)), this::definedAt), List.of(), List.of(), null));
        }
        return merged();
    }

    /** Something the game refused in an option of a config that still loaded. {@code names} are the ones it accepts. */
    public List<PackProblem> refused(String type, String config, String option, String title, String reason, Collection<String> names) {
        Spot found = source.config(config, type);
        Spot spot = found == null ? null : source.inherited(found.doc(), option, type);
        new Found(title, spot != null ? spot : found).warning().why(sentence(reason))
            .fix(suggest(option.substring(option.lastIndexOf('.') + 1), names, name -> "")).add();
        return merged();
    }

    /** Options of a config that could not be read, when it loaded without them. */
    public List<PackProblem> unread(String type, String config, String consequence, Throwable error) {
        int before = problems.size();
        explain(error, type, config);
        for (int i = before; i < problems.size(); i++) {
            PackProblem found = problems.get(i);
            List<String> why = new ObjectArrayList<>(found.why());
            why.add(consequence);
            problems.set(i, new PackProblem(found.pack(), true, found.title(), found.file(), found.line(), found.column(), found.snippet(), List.copyOf(why),
                found.fix(), found.route(), found.others(), found.cause()));
        }
        return merged();
    }
    
    /** The same mistake in several places is one problem. */
    private List<PackProblem> merged() {
        Map<String, PackProblem> merged = new Object2ObjectLinkedOpenHashMap<>();
        for (PackProblem problem : problems) {
            merged.merge(problem.title() + (problem.file() == null ? problem.why() : ""), problem, (first, again) -> {
                if (Objects.equals(first.place(), again.place())) return first;
                Set<String> others = new ObjectLinkedOpenHashSet<>(first.others());
                others.add(again.place());
                return new PackProblem(first.pack(), first.warning(), first.title(), first.file(), first.line(), first.column(), first.snippet(),
                    first.why(), first.fix(), first.route(), List.copyOf(others), first.cause());
            });
        }
        return List.copyOf(merged.values());
    }

    // ------------------------------------------------------------------ each kind of mistake

    private void syntax(Doc doc) {
        MarkedYAMLException error = doc.error();
        Mark mark = error.getProblemMark() != null ? error.getProblemMark() : error.getContextMark();
        int line = mark == null ? 0 : Math.clamp(mark.getLine() + 1, 1, Math.max(1, doc.lines().size()));
        String text = line > 0 && line <= doc.lines().size() ? doc.lines().get(line - 1) : "";

        List<String> why = new ObjectArrayList<>(List.of(sentence(error.getProblem())));
        if (error.getContext() != null) {
            int start = error.getContextMark() == null ? line : error.getContextMark().getLine() + 1;
            why.add("It happened " + error.getContext() + (start != line ? ", which starts at line " + start : "") + ".");
        }
        List<String> fix = new ObjectArrayList<>();
        if (text.contains("\t")) fix.add("This line has a tab. YAML only accepts spaces.");
        fix.add("Check the spaces at the start of this line and the one above, and look for a missing \":\", quote or bracket.");
        problems.add(new PackProblem(pack, false, "Invalid YAML", doc.path(), line, mark == null ? 0 : mark.getColumn() + 1, snippet(doc, line),
            why, fix, List.of(), List.of(), error));
    }

    private void explain(Throwable error, String type, String config) {
        List<Throwable> chain = new ObjectArrayList<>();
        for (Throwable t = error; t != null && !chain.contains(t) && chain.size() < 20; t = t.getCause()) chain.add(t);

        // The outer exception has the path. The reason may only be in an inner one.
        String outer = String.valueOf(error.getMessage());
        Matcher configuration = CONFIGURATION.matcher(outer);
        if (configuration.find()) config = configuration.group(1).trim();
        Walk walk = walk(outer, config, type);
        List<String> messages = chain.stream().map(Throwable::getMessage).filter(Objects::nonNull).map(PackDiagnoser::message).toList();
        for (String message : messages) if (known(message, messages.getLast(), walk, type, error)) return;

        if (messages.stream().anyMatch(message -> CIRCULAR.matcher(message).find())) {
            new Found("A config extends itself", walk.spot).walk(walk).cause(error).why(sentence(messages.getFirst()))
                .fix("Follow the \"extends\" of these configs and remove the one that closes the circle.").add();
            return;
        }
        other(chain, messages, walk, error);
    }

    /** Whether {@code message} is one of the mistakes with an explanation of its own. */
    private boolean known(String message, String deepest, Walk walk, String type, Throwable error) {
        Matcher m;
        if ((m = PLACEHOLDERS.matcher(message)).find()) {
            for (Matcher names = QUOTED.matcher(m.group(1)); names.find(); ) biome(names.group(1), walk, error);
        } else if ((m = NO_BIOME.matcher(message)).find()) {
            biome(m.group(1), walk, error);
        } else if ((m = NO_SUCH.matcher(message)).find()) {
            List<String> known = new ObjectArrayList<>();
            for (Matcher listed = LISTED.matcher(message); listed.find(); ) known.add(listed.group(1));
            if (failed.contains(m.group(2)) && !known.contains(m.group(2))) return true;
            name(kind(m.group(1)), m.group(2), known, walk, error);
        } else if ((m = NO_META_FILE.matcher(message)).find()) {
            String file = m.group(1).trim();
            new Found("File not found: " + file, written(file, walk)).walk(walk).cause(error)
                .why("The text before \":\" has to be the path of a file, from the folder of the pack.")
                .fix(suggest(file, source.docs().keySet(), path -> "")).add();
        } else if ((m = NO_META_KEY.matcher(message)).find()) {
            reference(m.group(1).trim(), m.group(2).trim().replace('\\', '/'), walk, error);
        } else if ((m = MISSING.matcher(message)).find()) {
            List<String> accepted = new ObjectArrayList<>();
            for (Matcher listed = LISTED.matcher(message); listed.find(); ) accepted.add(listed.group(1).substring(listed.group(1).indexOf(':') + 1));
            missing(m.group(1), accepted, walk, type, error);
        } else if ((m = NO_PARENT.matcher(message)).find()) {
            parent(m.group(1), m.group(2), type, error);
        } else if ((m = BLOCK.matcher(message)).find()) {
            block(m.group(1), deepest, walk, false, error);
        } else {
            return false;
        }
        return true;
    }

    private void biome(String id, Walk walk, Throwable error) {
        Found found = new Found("Biome not found: " + id, written(id, walk)).walk(walk).cause(error);
        Definition hidden = null;
        for (Definition definition : source.definitions()) {
            if (!definition.id().equals(id)) continue;
            if (!PackSource.sameType("BIOME", definition.type())) {
                found.why("There is a " + definition.type() + " called " + id + " (" + definition.spot().place() + "), but it is not a BIOME.");
            } else if (definition.isAbstract()) {
                hidden = definition;
            }
        }
        if (hidden != null) {
            found.why(id + " is abstract (" + hidden.spot().place() + "): it is only there for \"extends\" and never generates.");
        } else {
            found.why("The biome distribution uses " + id + ", but no biome of the pack has this id.");
        }
        found.fix(suggest(id, ids("BIOME", false), this::definedAt))
            .fix("If " + id + " is only a step of the distribution, a later stage has to replace it everywhere.").add();
    }

    /** Anything looked up by name: palettes, structures, samplers, types, addons... */
    private void name(String kind, String name, List<String> known, Walk walk, Throwable error) {
        String what = kind.toLowerCase(Locale.ROOT);
        Found found = new Found(kind + " not found: " + name, written(name, walk)).walk(walk).cause(error)
            .why("No " + what + " has this name, in the pack or in its addons.");
        String at = definedAt(name);
        if (!at.isEmpty()) found.why(name + " is defined" + at + ", but it is not a " + what + " or did not load either.");

        Set<String> names = new ObjectLinkedOpenHashSet<>(); // "PACK:NAME" in the message, NAME in the files
        for (String key : known) names.add(key.substring(key.indexOf(':') + 1));
        // The right one may be missing from the registry only because it failed too.
        Set<String> candidates = new ObjectLinkedOpenHashSet<>(names);
        candidates.addAll(ids(kind.replace(' ', '_').toUpperCase(Locale.ROOT), false));
        found.fix(suggest(name, kind.equals("Structure") ? withScripts(candidates) : candidates, this::definedAt));
        if (kind.equals("Addon")) found.fix("Check \"addons\" in the pack.yml and the files in plugins/Terra/addons.");
        else if (!names.isEmpty() && names.size() <= 14 && (found.fix.isEmpty() || kind.endsWith("ype"))) found.fix("Accepted here: " + String.join(", ", names) + ".");
        found.add();
    }

    /** {@code $file:key} where the file has no such key. */
    private void reference(String key, String file, Walk walk, Throwable error) {
        Found found = new Found("Option not found in " + file + ": " + key, written(file + ":" + key, walk)).walk(walk).cause(error)
            .why("This takes a value from " + file + ", and there is no \"" + key + "\" there.");
        Doc doc = source.doc(file);
        if (doc != null) {
            // The deepest part that exists: the mistake is in the one after it.
            Spot parent = new Spot(doc, null, doc.root());
            String wrong = key;
            for (int dot = key.lastIndexOf('.'); dot > 0; dot = key.lastIndexOf('.', dot - 1)) {
                Spot deeper = source.child(doc, doc.root(), key.substring(0, dot));
                if (deeper == null) continue;
                parent = deeper;
                wrong = key.substring(dot + 1);
                break;
            }
            Spot inside = parent;
            List<String> keys = PackSource.keys(parent.value());
            List<String> similar = suggest(wrong, keys, name -> {
                Spot at = source.child(inside.doc(), inside.value(), name);
                return at == null ? "" : " (" + at.place() + ")";
            });
            found.fix(similar);
            if (similar.isEmpty() && !keys.isEmpty()) {
                found.fix("It has: " + String.join(", ", keys.subList(0, Math.min(12, keys.size()))) + (keys.size() > 12 ? "..." : "."));
            }
        }
        found.add();
    }

    private void missing(String option, List<String> accepted, Walk walk, String type, Throwable error) {
        Spot config = walk.start;
        Spot id = config == null ? null : source.child(config.doc(), config.doc().root(), "id");
        String name = id != null && id.value() instanceof ScalarNode scalar ? scalar.getValue() : config == null ? "The config" : config.doc().path();
        List<String> parents = config == null ? List.of() : source.parents(config.doc());
        // In an option (a sampler without frequency), that option is the place. Otherwise it is the config as a whole.
        boolean inside = walk.depth > 0 && walk.spot != null;
        Spot spot = inside ? walk.spot : id != null ? id : config;

        Found found = new Found("Missing option: " + option, spot).walk(walk).cause(error)
            .why(inside ? "This section needs the option \"" + option + "\"."
                : name + " needs the option \"" + option + "\"" + (parents.isEmpty() ? "." : ", and " + String.join(", ", parents) + " (which it extends) does not have it either."));
        // A key that looks like it is more likely a typo than something extra.
        if (spot != null) found.fix(suggest(option.substring(option.lastIndexOf('.') + 1), PackSource.keys(inside ? spot.value() : spot.doc().root()), key -> " (written here)"));
        for (Definition other : inside || config == null ? List.<Definition>of() : source.definitions()) {
            if (other.spot().doc() == config.doc() || !PackSource.sameType(type, other.type())) continue;
            Spot example = source.child(other.spot().doc(), other.spot().doc().root(), option);
            if (example == null || example.line() == 0) continue;
            found.fix("Add it. " + other.id() + ", for example, has \"" + example.doc().lines().get(example.line() - 1).trim() + "\" (" + example.place() + ").");
            found.add();
            return;
        }
        if (!accepted.isEmpty()) found.fix("It can be " + String.join(", ", accepted) + ".");
        found.fix("Add \"" + option + ": ...\"" + (inside || parents.isEmpty() ? "." : " here or in a config it extends.")).add();
    }

    private void parent(String parent, String child, String type, Throwable error) {
        Spot config = source.config(child, type);
        Spot parents = config == null ? null : source.child(config.doc(), config.doc().root(), "extends");
        String actual = type;
        for (Definition definition : source.definitions()) if (actual == null && config != null && definition.spot().doc() == config.doc()) actual = definition.type();
        new Found("Config to extend not found: " + parent, parents != null ? parents : config).cause(error)
            .why(child + " extends " + parent + ", but no " + (actual == null ? "config" : actual) + " has this id.")
            .fix(suggest(parent, ids(actual, true), this::definedAt)).add();
    }

    private void block(String data, String reason, Walk walk, boolean warning, Throwable error) {
        int bracket = data.indexOf('[');
        String id = bracket < 0 ? data : data.substring(0, bracket);
        String plain = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
        Collection<String> known = blocks.get();
        boolean exists = bracket > 0 && known.contains(plain);
        Spot spot = written(data, walk);
        Found found = new Found((exists ? "Wrong block properties: " : "Block not found: ") + data, spot).walk(walk).cause(error);
        if (exists) {
            found.why("The block exists, but not with " + data.substring(bracket) + ".").fix("Check the names and values between [ and ].");
            if (reason != null) found.why(sentence(reason));
        } else {
            found.why("The game has no block with this id.").fix(suggest(plain, known, name -> ""));
        }
        if (warning) found.warning().why("Terra places air instead.");
        found.others(source.occurrences(data).stream().filter(other -> spot == null || !other.place().equals(spot.place())).toList()).add();
    }

    /** No explanation of its own: say where it was, and what the code says. */
    private void other(List<Throwable> chain, List<String> messages, Walk walk, Throwable error) {
        for (Throwable t : chain) {
            if (!t.getClass().getSimpleName().equals("ParseException")) continue;
            String text = String.valueOf(t.getMessage());
            Doc script = script(chain);
            Matcher position = POSITION.matcher(text);
            if (script != null && position.find()) {
                int line = Math.clamp(Long.parseLong(position.group(1)), 1, Math.max(1, script.lines().size()));
                problems.add(new PackProblem(pack, false, "Error in a TerraScript", script.path(), line, Integer.parseInt(position.group(2)),
                    snippet(script, line), List.of(sentence(text.substring(0, position.start()).replaceAll("[:\\s]+$", ""))), List.of(), List.of(), List.of(), error));
            } else {
                Spot expression = walk.spot == null ? null : source.child(walk.spot.doc(), walk.spot.value(), "expression");
                if (expression(messages, expression, walk, error)) return;
                new Found("Wrong number or expression", expression != null ? expression : walk.spot).walk(walk).cause(error)
                    .why(sentence(text.replaceAll("\\d+ errors? occured\\. First:\\s*", "").replaceAll("^\\s*\\d+:\\s*\\d+:\\s*", "")))
                    .fix("It has to be a number, or an expression where every variable, sampler and function is declared. Check the operators and parentheses too.").add();
            }
            return;
        }
        Throwable root = chain.getLast();
        String reason = messages.isEmpty() ? root.getClass().getSimpleName() : messages.getLast();
        boolean kind = root instanceof ClassCastException || root instanceof NumberFormatException;
        Found found = new Found(kind ? "Wrong kind of value" : "This option could not be read", walk.spot).walk(walk).cause(error);
        if (root instanceof NullPointerException) {
            found.why("Something required is empty or missing here (a \"type\", an \"id\" or a value).").fix("Compare it with a similar config that works.");
        } else {
            found.why(kind ? cast(reason) : sentence(reason));
        }
        if (walk.missing != null) found.why("It is inside the option \"" + walk.missing + "\".");
        found.add();
    }

    /** An error that says its place in the expression ({@code ExpressionEnvironment.explain}): the line of the file, not where the expression starts. */
    private boolean expression(List<String> messages, Spot spot, Walk walk, Throwable error) {
        for (String said : messages) {
            // What loads the config can have put words before it.
            int start = said.indexOf("The expression has an error:") >= 0 ? said.indexOf("The expression has an error:") : said.indexOf("The function ");
            if (start < 0 || !said.contains(" has an error:")) continue;
            String message = said.substring(start);
            Matcher place = EXPRESSION_PLACE.matcher(message);
            if (!place.find()) continue;
            int line = Integer.parseInt(place.group(1)), column = Integer.parseInt(place.group(2));
            Found found = new Found("Error in an expression", spot != null ? spot : walk.spot).walk(walk).cause(error).why(sentence(place.group(3)));
            String text = spot == null || spot.line() < 1 || spot.line() > spot.doc().lines().size() ? "" : spot.doc().lines().get(spot.line() - 1);
            if (message.startsWith("The expression") && text.strip().matches("expression:\\s*[|>][-+0-9]*(\\s+#.*)?")) {
                // A block of text starts on the next line, as far in as its first line.
                int real = Math.min(spot.line() + line, spot.doc().lines().size());
                String first = spot.doc().lines().get(Math.min(spot.line(), spot.doc().lines().size() - 1));
                found.at(real, column + first.length() - first.stripLeading().length());
            } else {
                String[] lines = message.split("\n");
                found.why(message.substring(0, message.indexOf(" has an error:")) + ", line " + line + (lines.length > 2 ? ": " + lines[2].strip() : "."));
            }
            found.add();
            return true;
        }
        return false;
    }

    /** The script an exception talks about: a .tesf named in one of its messages. */
    private Doc script(List<Throwable> chain) {
        for (Throwable t : chain) {
            String message = String.valueOf(t.getMessage()).replace('\\', '/');
            for (Doc doc : source.docs().values()) {
                if (doc.path().endsWith(".tesf") && message.contains(doc.path().substring(doc.path().lastIndexOf('/') + 1))) return doc;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ places

    /** Where the path of an exception leads in the files. */
    private static final class Walk {
        /** Root of the config the path starts in. */
        private Spot start;
        /** Deepest value reached. */
        private Spot spot;
        private int depth;
        /** Rest of the path, when the files don't have it. */
        private String missing;
        /** References followed from one file to another. */
        private final List<String> route = new ObjectArrayList<>();
    }

    private Walk walk(String message, String config, String type) {
        Walk walk = new Walk();
        walk.start = config == null ? null : source.config(config, type);
        if (walk.start == null) return walk;
        walk.spot = walk.start;

        int path = message.indexOf("Full Path:");
        Matcher level = LEVEL.matcher(path < 0 ? "" : message.substring(path));
        while (level.find()) {
            if (level.group(1).equals("From configuration")) continue; // the files say it by themselves
            Spot here = source.follow(walk.spot);
            if (here == null) break;
            if (here.doc() != walk.spot.doc()) walk.route.add(walk.spot.place());
            Spot next;
            if (level.group(1).equals("In entry")) {
                String key = level.group(2);
                next = source.child(here.doc(), here.value(), key);
                if (next == null && walk.depth == 0) next = source.inherited(here.doc(), key, type);
                if (next == null) {
                    walk.missing = key;
                    walk.spot = here;
                    break;
                }
            } else {
                next = source.element(here, Integer.parseInt(level.group(2).trim()));
                if (next == null) break;
            }
            if (next.doc() != here.doc()) { // through a "<<" or an "extends"
                source.mentions(here.doc(), next.doc().path()).stream().findFirst().ifPresent(user -> walk.route.add(user.place()));
            }
            walk.spot = next;
            walk.depth++;
        }
        Spot end = source.follow(walk.spot);
        if (end != null && end.doc() != walk.spot.doc()) {
            walk.route.add(walk.spot.place());
            walk.spot = end;
        }
        return walk;
    }

    /** Where {@code text} is written: near where the path leads, or else anywhere in the pack. */
    private Spot written(String text, Walk walk) {
        List<Spot> found = source.occurrences(text);
        Spot near = walk == null ? null : walk.spot;
        if (found.isEmpty()) return near;
        if (near == null) return found.getFirst();
        int line = near.line();
        // Options come after their key, so a line before it is the last choice.
        return found.stream().filter(spot -> spot.doc() == near.doc())
            .min(Comparator.comparingInt(spot -> spot.line() >= line ? spot.line() - line : 1_000_000 + line - spot.line()))
            .orElseGet(found::getFirst);
    }

    /** From the config where the path starts to the file of {@code spot}. Empty when they are the same file. */
    private List<String> route(Spot spot, Walk walk) {
        if (walk.start == null || walk.start.doc() == spot.doc()) return List.of();
        // The search may end deeper than the path did: the rest comes from who mentions each file.
        List<String> tail = new ObjectArrayList<>();
        Set<String> seen = new ObjectLinkedOpenHashSet<>();
        for (Doc doc = spot.doc(); doc != walk.spot.doc() && doc != walk.start.doc() && seen.add(doc.path()); ) {
            String target = doc.path();
            List<Spot> users = source.occurrences(target).stream().filter(user -> !user.doc().path().equals(target)).toList();
            if (users.isEmpty()) break;
            Spot user = users.stream().filter(candidate -> candidate.doc() == walk.spot.doc()).findFirst().orElseGet(users::getFirst);
            tail.addFirst(user.place());
            doc = user.doc();
        }
        Set<String> route = new ObjectLinkedOpenHashSet<>(walk.route);
        route.addAll(tail);
        route.add(spot.place());
        return route.size() < 2 ? List.of() : List.copyOf(route);
    }

    private static List<PackProblem.Line> snippet(Doc doc, int line) {
        List<PackProblem.Line> shown = new ObjectArrayList<>();
        for (int i = Math.max(1, line - 2); line > 0 && i <= Math.min(doc.lines().size(), line + 2); i++) {
            String text = doc.lines().get(i - 1).replace("\t", "  ").stripTrailing();
            shown.add(new PackProblem.Line(i, text.length() > 100 ? text.substring(0, 97) + "..." : text, i == line));
        }
        return shown;
    }

    /** Collects the parts of a problem. */
    private final class Found {
        private final String title;
        private final Spot spot;
        private final List<String> why = new ObjectArrayList<>();
        private final List<String> fix = new ObjectArrayList<>();
        private List<String> others = List.of();
        private List<String> route = List.of();
        private boolean warning;
        private int line, column;
        private Throwable cause;

        private Found(String title, Spot spot) {
            this.title = title;
            this.spot = spot;
            this.line = spot == null ? 0 : spot.line();
            this.column = spot == null ? 0 : spot.column();
        }

        /** Another place of the same file. */
        private void at(int line, int column) {
            this.line = line;
            this.column = column;
        }

        private Found warning() {
            warning = true;
            return this;
        }

        private Found walk(Walk walk) {
            if (walk != null && spot != null) route = route(spot, walk);
            return this;
        }

        private Found cause(Throwable error) {
            cause = error;
            return this;
        }

        private Found why(String line) {
            why.add(line);
            return this;
        }

        private Found fix(String line) {
            fix.add(line);
            return this;
        }

        private Found fix(List<String> lines) {
            fix.addAll(lines);
            return this;
        }

        private Found others(List<Spot> spots) {
            others = spots.stream().map(Spot::place).distinct().toList();
            return this;
        }

        private void add() {
            problems.add(new PackProblem(pack, warning, title, spot == null ? null : spot.doc().path(), line,
                column, spot == null ? List.of() : snippet(spot.doc(), line), List.copyOf(why), List.copyOf(fix), route, others, cause));
        }
    }

    // ------------------------------------------------------------------ words

    private List<String> ids(String type, boolean withAbstract) {
        return source.definitions().stream().filter(definition -> type == null || PackSource.sameType(type, definition.type()))
            .filter(definition -> withAbstract || !definition.isAbstract()).map(Definition::id).distinct().toList();
    }

    /** {@code " (file:line)"}, or nothing. */
    private String definedAt(String id) {
        return source.definitions().stream().filter(definition -> definition.id().equals(id)).findFirst()
            .map(definition -> " (" + definition.spot().place() + ")")
            .orElseGet(() -> source.docs().keySet().stream().filter(path -> path.endsWith(".tesf") && script(path).equals(id)).findFirst()
                .map(path -> " (" + path + ")").orElse(""));
    }
    
    /** Scripts have no id inside: it is the name of the file. */
    private List<String> withScripts(Collection<String> ids) {
        List<String> all = new ObjectArrayList<>(ids);
        source.docs().keySet().stream().filter(path -> path.endsWith(".tesf")).map(PackDiagnoser::script).forEach(all::add);
        return all;
    }
    
    private static String script(String path) {
        return path.substring(path.lastIndexOf('/') + 1, path.length() - ".tesf".length());
    }

    /** "Did you mean" with the closest names, best first. Empty when none is close. */
    static List<String> suggest(String wrong, Collection<String> names, Function<String, String> place) {
        record Match(String name, double distance) {}
        String text = wrong.toLowerCase(Locale.ROOT);
        List<Match> close = names.stream().distinct().map(name -> {
            String candidate = name.toLowerCase(Locale.ROOT);
            double distance = distance(text, candidate) / (double) Math.max(1, Math.max(text.length(), candidate.length()));
            // desert.yml for biomes/desert.yml
            boolean part = text.length() > 3 && candidate.length() > 3 && (candidate.contains(text) || text.contains(candidate));
            return new Match(name, part ? Math.min(distance, SIMILAR) : distance);
        }).filter(match -> match.distance() <= SIMILAR).sorted(Comparator.comparingDouble(Match::distance).thenComparing(Match::name)).limit(3).toList();
        // When one is clearly better, the others only distract.
        List<String> matches = close.stream().filter(match -> match.distance() <= close.getFirst().distance() + 0.1)
            .map(match -> match.name() + place.apply(match.name())).toList();
        return matches.isEmpty() ? List.of() : List.of("Did you mean " + String.join(" or ", matches) + "?");
    }

    /** Levenshtein, with two swapped letters as one mistake. */
    private static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1, d[i - 1][j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
        }
        return d[a.length()][b.length()];
    }

    /** The message of a Tectonic exception without its path. */
    private static String message(String full) {
        Matcher message = MESSAGE.matcher(full);
        return message.find() ? message.group(1).trim() : full.trim();
    }

    /** com.dfsek.terra.api.world.chunk.generation.util.Palette -> Palette */
    private static String kind(String type) {
        String name = type.replaceAll("<.*", "");
        name = name.substring(Math.max(name.lastIndexOf('.'), name.lastIndexOf('$')) + 1);
        return switch (name) {
            case "BaseAddon" -> "Addon";
            case "ConfigType" -> "Config type";
            case "NoiseSampler" -> "Sampler";
            case "Supplier", "ObjectTemplate" -> "Type";
            default -> name.replaceAll("(?<=[a-z])(?=[A-Z])", " ");
        };
    }

    private static String cast(String reason) {
        Matcher classes = CAST.matcher(reason);
        if (classes.find()) return "It is " + value(classes.group(1)) + ", but this option needs " + value(classes.group(2)) + ".";
        Matcher number = NUMBER.matcher(reason);
        return number.find() ? "\"" + number.group(1) + "\" is not a number." : sentence(reason);
    }

    private static String value(String type) {
        String name = type.substring(type.lastIndexOf('.') + 1);
        return switch (name) {
            case "String" -> "text";
            case "Integer", "Long", "Number" -> "a whole number";
            case "Double", "Float" -> "a number";
            case "Boolean" -> "true or false";
            case "List", "ArrayList", "Collection" -> "a list (lines starting with \"- \")";
            case "Map", "LinkedHashMap" -> "a section (with options inside)";
            default -> name;
        };
    }

    /** One clean line, starting with a capital and ending in a full stop. */
    private static String sentence(String text) {
        if (text == null || text.isBlank()) return "No reason was given.";
        String clean = text.replace("Unexpected exception thrown during type loading: ", "").replaceAll("\\s*\\n\\s*", " ").trim();
        if (clean.length() > 300) clean = clean.substring(0, 297) + "...";
        return Character.toUpperCase(clean.charAt(0)) + clean.substring(1) + (clean.matches(".*[.!?:]$") ? "" : ".");
    }
}
