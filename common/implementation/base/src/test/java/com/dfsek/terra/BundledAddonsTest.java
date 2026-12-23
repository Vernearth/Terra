package com.dfsek.terra;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;


class BundledAddonsTest {
    private static final String ADDON = "addons/Terra-x-1.0.0-all.jar";
    
    @TempDir
    Path data;
    
    private void start(String bundled) throws IOException {
        BundledAddons addons = new BundledAddons(data);
        addons.update(ADDON, bundled.getBytes());
        addons.save();
    }
    
    private void put(String content) throws IOException {
        Files.createDirectories(data.resolve("addons"));
        Files.writeString(data.resolve(ADDON), content);
    }
    
    private String installed() throws IOException {
        return Files.readString(data.resolve(ADDON));
    }
    
    @Test
    void installsWhatIsMissing() throws IOException {
        start("new");
        assertEquals("new", installed());
        assertFalse(Files.exists(data.resolve("old-addons")));
    }
    
    @Test
    void replacesTheAddonOfAnOlderJarWithTheSameName() throws IOException {
        put("old");
        start("new");
        assertEquals("new", installed());
        assertEquals("old", Files.readString(data.resolve("old-addons/Terra-x-1.0.0-all.jar")));
    }
    
    @Test
    void keepsAnAddonChangedByHandUntilTheJarBringsAnotherOne() throws IOException {
        start("new");
        put("by hand");
        start("new");
        assertEquals("by hand", installed());
        start("newer");
        assertEquals("newer", installed());
    }
}
