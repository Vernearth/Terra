package com.dfsek.terra.config.pack;

import it.unimi.dsi.fastutil.objects.Object2ObjectRBTreeMap;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.dfsek.terra.api.properties.Properties;


/** Identifies the configs of a pack: another one when any of them changes. */
public record PackVersion(String id) implements Properties {
    /** Goes up when Terra itself makes a different terrain from the same configs. */
    private static final String GENERATOR = "1";

    /** @param source folder or zip */
    public static PackVersion of(File source) {
        try {
            Map<String, byte[]> configs = new Object2ObjectRBTreeMap<>();
            if (source.isDirectory()) {
                Path root = source.toPath();
                try (Stream<Path> files = Files.walk(root)) {
                    for (Path file : files.filter(path -> path.toString().endsWith(".yml")).toList()) {
                        configs.put(root.relativize(file).toString().replace('\\', '/'), Files.readAllBytes(file));
                    }
                }
            } else {
                try (ZipFile zip = new ZipFile(source)) {
                    for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements(); ) {
                        ZipEntry entry = entries.nextElement();
                        if (!entry.getName().endsWith(".yml")) continue;
                        try (InputStream in = zip.getInputStream(entry)) {
                            configs.put(entry.getName(), in.readAllBytes());
                        }
                    }
                }
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(GENERATOR.getBytes());
            configs.forEach((name, content) -> {
                digest.update(name.getBytes());
                digest.update(content);
            });
            return new PackVersion(HexFormat.of().formatHex(digest.digest(), 0, 8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has it
        }
    }
}
