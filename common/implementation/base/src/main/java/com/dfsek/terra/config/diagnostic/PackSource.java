package com.dfsek.terra.config.diagnostic;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;

import it.unimi.dsi.fastutil.objects.Object2ObjectRBTreeMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipFile;


/** The files of a pack with the line of every value. Only read when there is something to explain. */
final class PackSource {
    /** @param root null when the file is empty, is not YAML or does not parse ({@code error}) */
    record Doc(String path, List<String> lines, Node root, MarkedYAMLException error) {}
    
    /** A value and the file it is written in. {@code key} is the node of its key, when it has one. */
    record Spot(Doc doc, Node key, Node value) {
        Node shown() {
            return key != null ? key : value;
        }
        
        int line() {
            return shown() == null ? 0 : shown().getStartMark().getLine() + 1;
        }
        
        int column() {
            return shown() == null ? 0 : shown().getStartMark().getColumn() + 1;
        }
        
        String place() {
            return line() > 0 ? doc.path() + ":" + line() : doc.path();
        }
    }
    
    /** A config with an id. */
    record Definition(String id, String type, boolean isAbstract, Spot spot) {}
    
    private final Map<String, Doc> docs = new Object2ObjectRBTreeMap<>();
    private final List<Definition> definitions = new ObjectArrayList<>();
    
    /** @param source folder or zip of the pack */
    PackSource(File source) {
        if (source.isDirectory()) {
            Path root = source.toPath();
            try (Stream<Path> files = Files.walk(root)) {
                files.filter(Files::isRegularFile).forEach(file -> {
                    try {
                        add(root.relativize(file).toString(), Files.readAllBytes(file));
                    } catch (IOException ignored) {
                        // The loader reports files it can't read.
                    }
                });
            } catch (IOException ignored) {
                // Same.
            }
        } else if (source.isFile()) {
            try (ZipFile zip = new ZipFile(source)) {
                for (var entry : Collections.list(zip.entries())) if (!entry.isDirectory()) add(entry.getName(), zip.getInputStream(entry).readAllBytes());
            } catch (IOException ignored) {
                // Same.
            }
        }
        docs.values().forEach(doc -> {
            Spot id = child(doc, doc.root(), "id");
            if (id == null || !(id.value() instanceof ScalarNode name)) return;
            Spot type = child(doc, doc.root(), "type");
            Spot hidden = child(doc, doc.root(), "abstract");
            definitions.add(new Definition(name.getValue(), type != null && type.value() instanceof ScalarNode scalar ? scalar.getValue() : null,
                hidden != null && hidden.value() instanceof ScalarNode flag && flag.getValue().equalsIgnoreCase("true"), id));
        });
    }
    
    private void add(String name, byte[] bytes) {
        String path = name.replace('\\', '/');
        boolean yaml = path.endsWith(".yml");
        if (!yaml && !path.endsWith(".tesf")) return;
        String text = new String(bytes, StandardCharsets.UTF_8);
        Node root = null;
        MarkedYAMLException error = null;
        if (yaml) try {
            LoaderOptions options = new LoaderOptions();
            options.setCodePointLimit(Integer.MAX_VALUE);
            options.setMaxAliasesForCollections(Integer.MAX_VALUE);
            root = new Yaml(options).compose(new StringReader(text));
        } catch (MarkedYAMLException e) {
            error = e;
        } catch (RuntimeException ignored) {
            // Not YAML after all: there is no line to point at.
        }
        docs.put(path, new Doc(path, text.lines().toList(), root, error));
    }
    
    Map<String, Doc> docs() {
        return docs;
    }
    
    List<Definition> definitions() {
        return definitions;
    }
    
    Doc doc(String path) {
        return docs.get(path.replace('\\', '/'));
    }
    
    /** The config a message calls {@code name}: a path, or an id ({@code type} settles ids shared by two types). */
    Spot config(String name, String type) {
        Doc doc = doc(name);
        if (doc != null) return new Spot(doc, null, doc.root());
        Definition found = null;
        for (Definition definition : definitions) {
            if (!definition.id().equals(name)) continue;
            if (found == null || type != null && sameType(type, definition.type())) found = definition;
        }
        return found == null ? null : new Spot(found.spot().doc(), null, found.spot().doc().root());
    }
    
    /** Types may have a namespace: {@code BIOME} and {@code config-biome:BIOME} are the same. */
    static boolean sameType(String a, String b) {
        return a != null && b != null && a.substring(a.indexOf(':') + 1).equals(b.substring(b.indexOf(':') + 1));
    }
    
    // ------------------------------------------------------------------ walking
    
    /** The value of {@code key} in a mapping, through {@code <<} merges. {@code a.b} also finds b inside a. */
    Spot child(Doc doc, Node node, String key) {
        Spot here = follow(new Spot(doc, null, node));
        if (here == null || !(here.value() instanceof MappingNode mapping)) return null;
        for (NodeTuple tuple : mapping.getValue()) {
            if (tuple.getKeyNode() instanceof ScalarNode name && name.getValue().equals(key)) return new Spot(here.doc(), name, tuple.getValueNode());
        }
        for (NodeTuple tuple : mapping.getValue()) {
            if (!(tuple.getKeyNode() instanceof ScalarNode name) || !name.getValue().equals("<<")) continue;
            List<Node> merged = tuple.getValueNode() instanceof SequenceNode list ? list.getValue() : List.of(tuple.getValueNode());
            for (Node reference : merged) {
                Spot target = reference instanceof ScalarNode scalar ? reference(scalar.getValue()) : null;
                Spot found = target == null ? null : child(target.doc(), target.value(), key);
                if (found != null) return found;
            }
        }
        for (int dot = key.indexOf('.'); dot > 0; dot = key.indexOf('.', dot + 1)) {
            Spot parent = child(here.doc(), here.value(), key.substring(0, dot));
            Spot found = parent == null ? null : child(parent.doc(), parent.value(), key.substring(dot + 1));
            if (found != null) return found;
        }
        return null;
    }
    
    /** {@link #child}, also in the configs this one extends. */
    Spot inherited(Doc doc, String key, String type) {
        return inherited(doc, key, type, new ObjectOpenHashSet<>());
    }
    
    private Spot inherited(Doc doc, String key, String type, Set<Doc> seen) {
        if (!seen.add(doc)) return null;
        Spot own = child(doc, doc.root(), key);
        if (own != null) return own;
        for (String parent : parents(doc)) {
            Spot config = config(parent, type);
            Spot found = config == null ? null : inherited(config.doc(), key, type, seen);
            if (found != null) return found;
        }
        return null;
    }
    
    List<String> parents(Doc doc) {
        Spot parents = child(doc, doc.root(), "extends");
        if (parents == null) return List.of();
        if (parents.value() instanceof ScalarNode one) return List.of(one.getValue());
        List<String> names = new ObjectArrayList<>();
        if (parents.value() instanceof SequenceNode list) list.getValue().forEach(node -> {
            if (node instanceof ScalarNode name) names.add(name.getValue());
        });
        return names;
    }
    
    /** The n-th element of a list once its {@code << file:key} lines are replaced by what they bring. */
    Spot element(Spot list, int index) {
        List<Spot> elements = elements(list, new ObjectOpenHashSet<>());
        return index < elements.size() ? elements.get(index) : null;
    }
    
    private List<Spot> elements(Spot list, Set<Node> seen) {
        Spot here = follow(list);
        List<Spot> elements = new ObjectArrayList<>();
        if (here == null || !(here.value() instanceof SequenceNode sequence) || !seen.add(sequence)) return elements;
        for (Node node : sequence.getValue()) {
            if (node instanceof ScalarNode scalar && scalar.getValue().trim().startsWith("<< ")) {
                Spot target = reference(scalar.getValue().trim().substring(3).trim());
                if (target != null) elements.addAll(elements(target, seen));
            } else {
                elements.add(new Spot(here.doc(), null, node));
            }
        }
        return elements;
    }
    
    /** Where a {@code $file:key} value leads, or the same spot when it is not one. Null when it leads nowhere. */
    Spot follow(Spot spot) {
        for (int i = 0; i < 32 && spot != null && spot.value() instanceof ScalarNode scalar; i++) {
            String value = scalar.getValue().trim();
            if (!value.startsWith("$") || value.startsWith("${")) return spot;
            spot = reference(value.substring(1));
        }
        return spot;
    }
    
    /** {@code file:key} */
    Spot reference(String meta) {
        int separator = meta.indexOf(':');
        Doc doc = separator < 0 ? null : doc(meta.substring(0, separator).trim());
        return doc == null ? null : child(doc, doc.root(), meta.substring(separator + 1).trim());
    }
    
    /** Every place where {@code text} is written, as a key, a value or a part of one ({@code BLOCK:text}). Not its own id. */
    List<Spot> occurrences(String text) {
        List<Spot> found = new ObjectArrayList<>();
        for (Doc doc : docs.values()) {
            if (doc.root() == null) continue;
            scalars(doc, null, doc.root(), new ReferenceOpenHashSet<>(), spot -> {
                if (contains(((ScalarNode) spot.value()).getValue(), text) && !(spot.key() instanceof ScalarNode key && key.getValue().equals("id"))) {
                    found.add(new Spot(doc, null, spot.value()));
                }
            });
        }
        return found;
    }
    
    /** Where {@code doc} names another file. */
    List<Spot> mentions(Doc doc, String path) {
        return occurrences(path).stream().filter(spot -> spot.doc() == doc).toList();
    }

    private static boolean contains(String value, String text) {
        for (int at = value.indexOf(text); at >= 0 && !text.isEmpty(); at = value.indexOf(text, at + 1)) {
            int end = at + text.length();
            if ((at == 0 || !word(value.charAt(at - 1))) && (end == value.length() || !word(value.charAt(end)))) return true;
        }
        return false;
    }
    
    private static boolean word(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '/' || c == '.';
    }
    
    private static void scalars(Doc doc, Node key, Node node, Set<Node> seen, Consumer<Spot> visitor) {
        if (!seen.add(node)) return; // anchors: the same node in two places
        switch (node) {
            case ScalarNode scalar -> visitor.accept(new Spot(doc, key, scalar));
            case SequenceNode list -> list.getValue().forEach(child -> scalars(doc, key, child, seen, visitor));
            case MappingNode mapping -> mapping.getValue().forEach(tuple -> {
                scalars(doc, null, tuple.getKeyNode(), seen, visitor);
                scalars(doc, tuple.getKeyNode(), tuple.getValueNode(), seen, visitor);
            });
            default -> {
            }
        }
    }
    
    /** The keys of a mapping. */
    static List<String> keys(Node node) {
        List<String> keys = new ObjectArrayList<>();
        if (node instanceof MappingNode mapping) mapping.getValue().forEach(tuple -> {
            if (tuple.getKeyNode() instanceof ScalarNode name) keys.add(name.getValue());
        });
        return keys;
    }
}
