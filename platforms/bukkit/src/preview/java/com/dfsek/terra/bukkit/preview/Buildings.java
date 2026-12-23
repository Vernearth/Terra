package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.util.Rotation;
import com.dfsek.terra.api.world.WritableWorld;
import com.dfsek.terra.api.world.landscape.Landscape;
import com.dfsek.terra.api.world.landscape.Sites;
import com.dfsek.terra.bukkit.memory.StructureRecord;
import com.dfsek.terra.bukkit.structure.BetterStructure;
import com.dfsek.terra.bukkit.structure.SiteStage;
import com.dfsek.terra.bukkit.structure.SiteStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;


/**
 * What the pack builds on the sites of its world file, checked: is the ground flat, is what the chunks make one by one the same as all
 * of it at once, does a tree stand in it, does the server know again where its chests are.
 * {@code ~castle,x,z,range,sites}
 */
final class Buildings {
    private Buildings() {
    }

    static Map<String, Object> look(ConfigPack pack, long seed, String arguments) throws Exception {
        String[] a = arguments.split(",");
        int x = Integer.parseInt(a[1]), z = Integer.parseInt(a[2]), range = Integer.parseInt(a[3]), most = a.length > 4 ? Integer.parseInt(a[4]) : 2;
        List<Map<String, String>> notes = new ArrayList<>();
        Landscape landscape = pack.getContext().get(Landscape.class);
        if(landscape.relief() == null) pack.getGeneratorProvider().newInstance(pack);
        Sites sites = landscape.sites().get(a[0]);
        long start = System.nanoTime();
        List<Sites.Site> all = new ArrayList<>(sites.between(seed, x - range, z - range, x + range, z + range));
        notes.add(Main.note(all.isEmpty() ? "FAIL" : "OK", all.size() + " sites of " + a[0] + " in " + range * 2 + " x " + range * 2 + " blocks, found in " + (System.nanoTime() - start) / 1_000_000 + " ms"));
        all.sort(java.util.Comparator.comparingDouble(site -> Math.hypot(site.x() - x, site.z() - z)));
        SiteStage stage = pack.getStages().stream().filter(each -> each instanceof SiteStage of && of.getSite().equals(a[0])).map(each -> (SiteStage) each).findFirst().orElse(null);
        for(Sites.Site site : all.subList(0, Math.min(most, all.size()))) check(pack, landscape, stage, seed, site, notes);
        return Map.of("notes", notes);
    }

    private static PreviewWorld world(ConfigPack pack, long seed, Sites.Site site, int chunks, boolean plants) throws Exception {
        PreviewWorld world = new PreviewWorld(pack, pack.getBiomeProvider(), seed, (site.x() >> 4) - chunks / 2, (site.z() >> 4) - chunks / 2, chunks, -64, PreviewWorld.top(pack), null);
        world.generate(plants);
        return world;
    }

    private static void check(ConfigPack pack, Landscape landscape, SiteStage stage, long seed, Sites.Site site, List<Map<String, String>> notes) throws Exception {
        String here = site.x() + " " + site.level() + " " + site.z() + ": ";
        int half = site.wide() / 2, wrong = 0, count = 0, steep = 0;
        for(int dx = -half + 6; dx <= half - 6; dx++) for(int dz = -half + 6; dz <= half - 6; dz++) {
            count++;
            if(height(landscape, seed, site.x() + dx, site.z() + dz) != site.level()) wrong++;
        }
        for(int turn = 0; turn < 72; turn++) {
            int before = 0;
            for(int out = half - 4; out < half + 30; out++) {
                int now = height(landscape, seed, site.x() + (int) (Math.cos(turn * Math.PI / 36) * out), site.z() + (int) (Math.sin(turn * Math.PI / 36) * out));
                if(out > half - 4) steep = Math.max(steep, Math.abs(now - before));
                before = now;
            }
        }
        notes.add(Main.note(wrong > count / 100 ? "FAIL" : "OK", here + wrong + " of " + count + " columns of the flat ground are not at its level; the largest step on the way down is " + steep));
        if(stage == null) return;

        PreviewWorld done = world(pack, seed, site, 14, true), land = world(pack, seed, site, 14, false);
        for(SiteStage.Plan plan : stage.around(land, site.x(), site.z(), site.x(), site.z())) {
            SiteStructure structure = plan.getStructure();
            StructureRecord record = plan.getRecord();
            // Chunk by chunk, in an order of chance, against what the world has
            List<int[]> chunks = new ArrayList<>();
            for(int cx = land.minX >> 4; cx < land.minX + land.size >> 4; cx++) for(int cz = land.minZ >> 4; cz < land.minZ + land.size >> 4; cz++) chunks.add(new int[]{ cx, cz });
            Collections.shuffle(chunks, new Random(3));
            long start = System.nanoTime();
            for(int[] chunk : chunks) structure.complete(land, record, chunk[0], chunk[1]);
            long took = (System.nanoTime() - start) / 1_000_000;
            notes.add(compare(here + record.getId() + " " + record.getBoxes().size() + " boxes, " + took + " ms; in the world, with its plants", done, land, record, 0));
            var places = structure.containers(land, record);
            int empty = 0;
            for(var entry : places.entrySet()) {
                BlockPos at = BlockPos.of(entry.getKey());
                String is = name(land, at.getX(), at.getY(), at.getZ());
                if(!is.contains("chest") && !is.equals("barrel")) empty++;
            }
            notes.add(Main.note(empty > 0 ? "FAIL" : "OK", here + places.size() + " containers known, " + empty + " are something else"));
            if(structure.getMemory() != null && structure.getMemory().getBoss() != null) {
                int[] boss = structure.bossPlace(land, record);
                String at = name(land, boss[0], boss[1], boss[2]), above = name(land, boss[0], boss[1] + 1, boss[2]), under = name(land, boss[0], boss[1] - 1, boss[2]);
                notes.add(Main.note((at.contains("air") || at.contains("carpet")) && above.contains("air") && !under.contains("air") ? "OK" : "FAIL", here + "its boss stands in " + at + " and " + above + ", on " + under));
            }
            if(structure instanceof com.dfsek.terra.bukkit.structure.Assembly assembly) walk(assembly, record, land, notes, here);
            if(structure instanceof BetterStructure better) {
                PreviewWorld whole = world(pack, seed, site, 14, false);
                better.whole(whole, record);
                notes.add(compare(here + "all at once", whole, land, record, 16));
                parts(pack, seed, site, better, record, notes, here);
            }
        }
    }

    /** Whether a player can walk from the grass to every piece, and how different the ones of other seeds are. */
    private static void walk(com.dfsek.terra.bukkit.structure.Assembly assembly, StructureRecord record, PreviewWorld land, List<Map<String, String>> notes, String here) {
        var pieces = assembly.pieces(land, record);
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> next = new java.util.ArrayDeque<>();
        var first = pieces.getFirst().getBox();
        for(int x = first.getMinX() - 4; x <= first.getMaxX() + 4; x++) for(int z = first.getMinZ() - 4; z <= first.getMaxZ() + 4; z++) {
            if(first.has(x, first.getMinY(), z, 0)) continue;
            for(int y = record.getY() + 12; y > record.getY() - 12; y--) if(isFloor(land, x, y, z)) {
                BlockPos at = new BlockPos(x, y, z);
                if(seen.add(at)) next.add(at);
                break;
            }
        }
        while(!next.isEmpty()) {
            BlockPos at = next.remove();
            for(var side : com.dfsek.terra.bukkit.structure.Side.values()) {
                if(side.getDy() != 0) continue;
                int x = at.getX() + side.getDx(), z = at.getZ() + side.getDz();
                if(x < land.minX || z < land.minZ || x >= land.minX + land.size || z >= land.minZ + land.size) continue;
                for(int y = at.getY() + 1; y >= at.getY() - 3; y--) {
                    if(y > at.getY() ? !isFree(land, at.getX(), y + 1, at.getZ()) : !isFree(land, x, y + 1, z)) { if(y > at.getY()) continue; break; }
                    if(isFloor(land, x, y, z)) {
                        BlockPos to = new BlockPos(x, y, z);
                        if(seen.add(to)) next.add(to);
                        break;
                    }
                }
            }
        }
        List<String> lost = new ArrayList<>();
        int open = 0;
        for(var piece : pieces) {
            open += piece.getOpen().size();
            if(piece.getRule().getEnd()) continue;
            boolean there = false;
            for(BlockPos at : seen) if(piece.getBox().has(at.getX(), at.getY(), at.getZ(), 0)) { there = true; break; }
            if(!there) lost.add(piece.getRule().getId() + " " + piece.getX() + " " + piece.getY() + " " + piece.getZ());
        }
        notes.add(Main.note(lost.isEmpty() ? "OK" : "FAIL", here + "on foot from the grass, " + lost.size() + " of " + pieces.size() + " pieces can't be reached " + lost + "; " + open + " doors were closed with a wall"));
        int far = 0;
        for(long place : assembly.containers(land, record).keySet()) {
            BlockPos chest = BlockPos.of(place);
            boolean near = false;
            for(int dx = -2; dx <= 2 && !near; dx++) for(int dy = -2; dy <= 2 && !near; dy++) for(int dz = -2; dz <= 2 && !near; dz++) near = seen.contains(chest.offset(dx, dy, dz));
            if(!near) far++;
        }
        notes.add(Main.note(far > 0 ? "WARN" : "OK", here + far + " containers are out of reach on foot (ladders are not climbed here)"));

        java.util.Set<String> kinds = new java.util.HashSet<>();
        Map<String, Integer> uses = new java.util.TreeMap<>();
        int least = Integer.MAX_VALUE, most = 0, closed = 0;
        long start = System.nanoTime();
        for(int seed = 0; seed < 300; seed++) {
            StructureRecord other = assembly.plan(land, record.getX(), record.getY(), record.getZ(), seed);
            var now = assembly.pieces(land, other);
            StringBuilder kind = new StringBuilder();
            int size = 0;
            for(var piece : now) {
                kind.append(piece.getRule().getId()).append(piece.getX()).append(',').append(piece.getZ()).append(',').append(piece.getTurn()).append(' ');
                uses.merge(piece.getRule().getId(), 1, Integer::sum);
                closed += piece.getOpen().size();
                if(!piece.getRule().getEnd()) size++;
            }
            least = Math.min(least, size);
            most = Math.max(most, size);
            kinds.add(kind.toString());
        }
        notes.add(Main.note(kinds.size() < 295 ? "FAIL" : "OK", here + "300 seeds: " + kinds.size() + " different, " + least + " to " + most + " pieces, " + closed + " doors closed with a wall, " +
            (System.nanoTime() - start) / 300_000 / 1000.0 + " ms each; " + uses));
    }

    private static boolean isFree(PreviewWorld world, int x, int y, int z) {
        String is = name(world, x, y, z);
        return is.endsWith("_door") || is.endsWith("fence_gate") || is.endsWith("carpet") || PreviewWorld.game(world.getBlockState(x, y, z)).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    /** Whether one can stand with the feet there. */
    private static boolean isFloor(PreviewWorld world, int x, int y, int z) {
        return !isFree(world, x, y - 1, z) && isFree(world, x, y, z) && isFree(world, x, y + 1, z);
    }

    /** What a feature does: a place where only the chunks next to it can be written, and the rest comes later, also after a restart. */
    private static void parts(ConfigPack pack, long seed, Sites.Site site, BetterStructure structure, StructureRecord like, List<Map<String, String>> notes, String here) throws Exception {
        PreviewWorld later = world(pack, seed, site, 14, false), restarted = world(pack, seed, site, 14, false), whole = world(pack, seed, site, 14, false);
        Random random = new Random(11);
        StructureRecord record = structure.plan(whole, like.getX(), like.getY(), like.getZ(), new Random(11).nextLong() ^ seed);
        structure.whole(whole, record);
        Set<Long> missing = new LinkedHashSet<>();
        for(PreviewWorld world : List.of(later, restarted)) {
            WritableWorld near = near(world, record.getX() >> 4, record.getZ() >> 4, missing);
            structure.generate(record.getX(), record.getY(), record.getZ(), near, new Random(11), Rotation.NONE, record.getX() >> 4, record.getZ() >> 4);
        }
        List<Long> order = new ArrayList<>(missing);
        Collections.shuffle(order, random);
        for(long chunk : order) {
            int cx = (int) chunk, cz = (int) (chunk >> 32);
            structure.complete(restarted, record, cx, cz);
        }
        notes.add(compare(here + missing.size() + " chunks that came after a restart", restarted, whole, record, 16));
        notes.add(Main.note(missing.isEmpty() ? "FAIL" : "OK", here + differences(later, whole, record, 16).values().stream().mapToInt(Integer::intValue).sum() + " blocks would be missing without them"));
    }

    private static WritableWorld near(PreviewWorld world, int cx, int cz, Set<Long> missing) {
        return (WritableWorld) Proxy.newProxyInstance(Buildings.class.getClassLoader(), new Class<?>[]{ com.dfsek.terra.api.world.chunk.generation.ProtoWorld.class }, (proxy, method, args) -> {
            if(method.getName().equals("isAccessible")) return Math.abs(((int) args[0] >> 4) - cx) <= 1 && Math.abs(((int) args[2] >> 4) - cz) <= 1;
            if(method.getName().equals("addPostgenCallback")) {
                missing.add(((int) args[0] >> 4) & 0xFFFFFFFFL | (long) ((int) args[1] >> 4) << 32);
                return null;
            }
            try {
                return method.invoke(world, args);
            } catch(InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }

    private static Map<String, String> compare(String what, PreviewWorld one, PreviewWorld other, StructureRecord record, int margin) {
        Map<String, Integer> found = differences(one, other, record, margin);
        int sum = found.values().stream().mapToInt(Integer::intValue).sum();
        return Main.note(sum == 0 ? "OK" : "WARN", what + ": " + sum + " other blocks " + found.entrySet().stream().sorted((p, q) -> q.getValue() - p.getValue()).limit(8).toList());
    }

    private static Map<String, Integer> differences(PreviewWorld one, PreviewWorld other, StructureRecord record, int margin) {
        Map<String, Integer> found = new TreeMap<>();
        Set<Long> seen = new java.util.HashSet<>();
        for(var box : record.getBoxes()) {
            for(int x = box.getMinX() - margin; x <= box.getMaxX() + margin; x++) for(int z = box.getMinZ() - margin; z <= box.getMaxZ() + margin; z++) {
                for(int y = box.getMinY() - margin; y <= box.getMaxY(); y++) {
                    if(!one.isAccessible(x, y, z) || !seen.add(BlockPos.asLong(x, y, z))) continue;
                    BlockState a = one.getBlockState(x, y, z), b = other.getBlockState(x, y, z);
                    if(PreviewWorld.game(a) != PreviewWorld.game(b)) found.merge(name(one, x, y, z) + "/" + name(other, x, y, z), 1, Integer::sum);
                }
            }
        }
        return found;
    }

    private static String name(PreviewWorld world, int x, int y, int z) {
        return BuiltInRegistries.BLOCK.getKey(PreviewWorld.game(world.getBlockState(x, y, z)).getBlock()).getPath();
    }

    private static int height(Landscape landscape, long seed, int x, int z) {
        return landscape.relief().surfaces(seed, x >> 4, z >> 4)[(x & 15) << 4 | z & 15];
    }
}
