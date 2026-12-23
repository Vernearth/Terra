package com.dfsek.terra;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Properties;


/**
 * Keeps the addons in the addons folder the ones of the running Terra jar. An addon rarely changes its version, so its file
 * name says nothing about its content: without this, a new Terra jar runs with the addons of the first one ever installed.
 * <p>
 * An addon is replaced when the jar brings other content than the last time. One changed by hand stays until then, and what
 * is replaced is kept in {@code old-addons}.
 */
final class BundledAddons {
    private static final Logger logger = LoggerFactory.getLogger(BundledAddons.class);
    
    private final Path data;
    private final Path record;
    private final Properties installed = new Properties();
    private boolean changed;
    
    BundledAddons(Path data) throws IOException {
        this.data = data;
        this.record = data.resolve("addons.properties");
        if(Files.exists(record)) {
            try(InputStream in = Files.newInputStream(record)) {
                installed.load(in);
            }
        }
    }
    
    /** @param path the addon, from the data folder, with {@code /} */
    void update(String path, byte[] bundled) throws IOException {
        Path file = data.resolve(path);
        String hash = hash(bundled);
        if(hash.equals(installed.getProperty(path)) && Files.exists(file)) return;
        
        if(!Files.exists(file)) {
            write(file, bundled);
        } else if(!Arrays.equals(Files.readAllBytes(file), bundled)) {
            Path old = data.resolve("old-addons").resolve(file.getFileName().toString());
            Files.createDirectories(old.getParent());
            Files.copy(file, old, StandardCopyOption.REPLACE_EXISTING);
            write(file, bundled);
            logger.info("Updated addon {} to the one of this Terra version.", file.getFileName());
        }
        installed.setProperty(path, hash);
        changed = true;
    }
    
    void save() throws IOException {
        if(!changed) return;
        try(OutputStream out = Files.newOutputStream(record)) {
            installed.store(out, "Addons that Terra installed. Do not edit.");
        }
    }
    
    /** Whole or not at all: an addon cut in half stops the server from loading. */
    private static void write(Path file, byte[] content) throws IOException {
        Files.createDirectories(file.getParent());
        Path part = file.resolveSibling(file.getFileName() + ".part");
        Files.write(part, content);
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
    }
    
    private static String hash(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch(NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
