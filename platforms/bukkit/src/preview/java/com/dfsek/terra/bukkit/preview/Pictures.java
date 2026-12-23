package com.dfsek.terra.bukkit.preview;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;


/** Writes pictures while the next one is drawn. A picture must not be changed any more once it is here. */
final class Pictures {
    private static final List<CompletableFuture<Void>> WRITING = new ArrayList<>();

    private Pictures() {
    }

    static synchronized void write(BufferedImage image, Path file) {
        WRITING.add(CompletableFuture.runAsync(() -> {
            ImageWriter writer = ImageIO.getImageWritersByFormatName("png").next();
            Path part = file.resolveSibling(file.getFileName() + ".part");
            try {
                try(var out = ImageIO.createImageOutputStream(part.toFile())) {
                    ImageWriteParam how = writer.getDefaultWriteParam();
                    // Quickly, not as small as possible: nothing of the picture is lost either way
                    how.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                    how.setCompressionQuality(0.7f);
                    writer.setOutput(out);
                    writer.write(null, new IIOImage(image, null, null), how);
                }
                Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
            } catch(IOException e) {
                throw new UncheckedIOException(e);
            } finally {
                writer.dispose();
            }
        }));
    }

    /** Waits until every picture is on the disk. */
    static void finish() {
        List<CompletableFuture<Void>> all;
        synchronized(Pictures.class) {
            all = List.copyOf(WRITING);
            WRITING.clear();
        }
        all.forEach(CompletableFuture::join);
    }
}
