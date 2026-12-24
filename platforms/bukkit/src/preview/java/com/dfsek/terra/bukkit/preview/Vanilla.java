package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.bukkit.nms.NMSChunkGeneratorDelegate;

import java.util.Map;


/**
 * A pack with {@code vanilla: structures: false} may have no structure of the game at all: one that is only written down, without its blocks,
 * still has the ground made ready for it (the beard), and that is a hill or a hole for nothing.
 */
final class Vanilla {
    private Vanilla() {
    }

    /** Asks the generator of the server for the structures of a chunk, without a server: one that wants none is done before it needs it. */
    static Map<String, String> structures(ConfigPack pack) {
        if(pack.vanillaStructures()) return Main.note("OK", "the pack wants the structures of the game");
        try {
            var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafe.setAccessible(true);
            var generator = (NMSChunkGeneratorDelegate) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(NMSChunkGeneratorDelegate.class);
            var field = NMSChunkGeneratorDelegate.class.getDeclaredField("pack");
            field.setAccessible(true);
            field.set(generator, pack);
            generator.createStructures(null, null, null, null, null, null);
            return Main.note("OK", "no structure of the game is started");
        } catch(NullPointerException e) {
            return Main.note("FAIL", "the pack has structures: false, but the game still starts its structures: the ground is shaped for buildings that never come");
        } catch(ReflectiveOperationException e) {
            return Main.note("WARN", "could not ask for the structures of the game: " + e);
        }
    }
}
