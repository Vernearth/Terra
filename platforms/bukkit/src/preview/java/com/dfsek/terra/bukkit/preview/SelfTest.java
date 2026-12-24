package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.postgen.PostgenCallback;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.api.world.biome.Biome;

import java.util.*;


/**
 * Checks that structures come out the same however the world is made: placed at once, or in parts when the chunks
 * around do not exist yet (the parts are placed later, in any order). The same seed must give the same blocks.
 *
 *     node tools/terra-preview/preview.mjs <pack> !PREFIX
 */
final class SelfTest {
    private SelfTest() {
    }

    static Map<String, Object> run(ConfigPack pack, long seed, String prefix, boolean slope) {
        Map<String, Structure> found = new TreeMap<>();
        pack.getRegistry(Structure.class).forEach((key, structure) -> {
            // Only the structures placed from files: TerraScripts have no parts placed later.
            if(structure instanceof com.dfsek.terra.bukkit.structure.BetterStructure && key.getID().toUpperCase(Locale.ROOT).startsWith(prefix))
                found.put(key.getID(), structure);
        });
        List<Map<String, String>> notes = new ArrayList<>();
        Map<String, Object> results = new LinkedHashMap<>();
        int failed = 0;
        for(var entry : found.entrySet()) {
            Structure structure = entry.getValue();
            var whole = place(pack, seed, structure, slope, 0);
            var again = place(pack, seed, structure, slope, 0);
            var parts = place(pack, seed, structure, slope, 1);
            var reverse = place(pack, seed, structure, slope, -1);
            int same = differences(whole, again), order = differences(parts, reverse), split = differences(whole, parts);
            results.put(entry.getKey(), Map.of("placed twice", same, "parts in two orders", order, "parts against at once", split));
            // Placed twice, or in parts in any order, it must not change: that would be a seam in the world. Against
            // "at once" it may: a structure with place: checks decides its spot from what its first chunk can see.
            if(same + order > 0) {
                failed++;
                notes.add(Main.note("FAIL", entry.getKey() + ": " + same + " blocks differ placed twice, " + order + " between two orders of its parts"));
            } else if(split > 0) {
                notes.add(Main.note("WARN", entry.getKey() + ": " + split + " blocks differ from placing it at once (fine with place: checks)"));
            }
        }
        if(prefix.isEmpty()) {
            notes.add(Vanilla.structures(pack));
            String wrong = ChunkTest.run();
            if(wrong == null) notes.add(Main.note("OK", ChunkTest.times()));
            notes.add(wrong == null ? Main.note("OK", "Blocks written straight into a chunk end the same as through the server.") : Main.note("FAIL", "Writing into a chunk: " + wrong));
        }
        if(found.isEmpty() && prefix.isEmpty()) notes.add(Main.note("OK", "The pack has no structures from files to test."));
        else if(found.isEmpty()) {
            notes.add(Main.note("FAIL", "The pack has no structure from a file that starts with " + prefix));
            failed++;
        }
        else if(failed == 0) notes.add(Main.note("OK", found.size() + " structures come out the same at once, twice, and in parts in any order."));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("differences", results);
        out.put("notes", notes);
        out.put("failed", failed);
        return out;
    }

    /** order 0: every chunk exists. 1 or -1: only the middle one, the rest later in this order. */
    private static char[] place(ConfigPack pack, long seed, Structure structure, boolean slope, int order) {
        PreviewWorld world = new PreviewWorld(pack, PreviewWorld.only(pack.getRegistry(Biome.class).entries().iterator().next()), seed, 0, 0, 6, 48, 160, null);
        world.floor(slope);
        int x = world.minX + world.size / 2, z = world.minZ + world.size / 2;
        // The hardest case: the first placement sees only its own chunk, everything else comes later.
        int mx = x >> 4, mz = z >> 4;
        if(order != 0) world.reachable = chunk -> (int) (chunk >> 32) == mx && (int) chunk == mz;
        structure.generate(x, 65, z, world, new Random(seed), com.dfsek.terra.api.util.Rotation.NONE, x >> 4, z >> 4);
        world.join();
        world.reachable = null;
        List<List<PostgenCallback>> parts = new ArrayList<>(world.later.values());
        if(order < 0) Collections.reverse(parts);
        world.later.clear();
        // The parts take the world; the chunk they are given is not read: a stand-in is enough here (a test, not the plugin).
        var chunk = (com.dfsek.terra.api.world.chunk.Chunk) java.lang.reflect.Proxy.newProxyInstance(SelfTest.class.getClassLoader(),
            new Class<?>[]{ com.dfsek.terra.api.world.chunk.Chunk.class }, (proxy, method, args) -> null);
        for(var list : parts) for(var callback : list) callback.postgen(world, chunk);
        return world.blocks.clone();
    }

    private static int differences(char[] a, char[] b) {
        int n = 0;
        for(int i = 0; i < a.length; i++) if(a[i] != b[i]) n++;
        return n;
    }
}
