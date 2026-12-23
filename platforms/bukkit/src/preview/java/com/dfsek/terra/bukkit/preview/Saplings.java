package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.bukkit.structure.BetterStructure;
import com.dfsek.terra.bukkit.structure.Growth;
import com.dfsek.terra.bukkit.structure.Placement;
import com.dfsek.terra.bukkit.structure.SaplingOptions;
import com.dfsek.terra.bukkit.structure.StructureModel;
import com.dfsek.terra.bukkit.structure.TreeLook;
import com.dfsek.terra.bukkit.structure.Trees;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;


/** {@code $x,z,chunks}: plants every sapling, alone and in fours, all over an area, grows them, and checks what came out. */
final class Saplings {
    private static final List<String> KINDS = List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "cherry", "mangrove", "pale_oak", "azalea", "poplar");

    private Saplings() {
    }

    static Map<String, Object> grow(ConfigPack pack, Models models, long seed, String arguments, Path out) throws Exception {
        String[] a = arguments.split(",");
        int x = Integer.parseInt(a[0]), z = Integer.parseInt(a[1]), chunks = Integer.parseInt(a[2]), each = a.length > 3 ? Integer.parseInt(a[3]) : 12;
        Tour.Scene scene = Tour.scene(pack, seed, Math.floorDiv(x, 16) - chunks / 2, Math.floorDiv(z, 16) - chunks / 2, chunks, true);
        PreviewWorld world = scene.world();
        SaplingOptions options = pack.getContext().get(SaplingOptions.class);
        Map<Structure, TreeLook> all = Trees.INSTANCE.of(pack);
        List<Map<String, String>> notes = new ArrayList<>();
        notes.add(Main.note(all.isEmpty() ? "FAIL" : "OK", all.size() + " structures of the pack are trees"));
        BlockState stone = com.dfsek.terra.bukkit.structure.StructureModelKt.terra(Blocks.STONE_BRICKS.defaultBlockState());

        Random random = new Random(7);
        long slowest = 0, reading = 0;
        int places = 0;
        for(String kind : KINDS) for(boolean big : new boolean[]{ false, true }) {
            Map<String, Integer> grown = new TreeMap<>();
            int none = 0, wrong = 0;
            String problem = null;
            for(int i = 0; i < each; i++) {
                int px = 0, pz = 0, y = 0;
                for(int attempt = 0; attempt < 400; attempt++) {
                    px = 40 + random.nextInt(world.size - 80);
                    pz = 40 + random.nextInt(world.size - 80);
                    y = world.ground[px + pz * world.size] + 1;
                    boolean room = true;
                    for(int k = 0; k < (big ? 4 : 1); k++) {
                        String under = BuiltInRegistries.BLOCK.getKey(world.local(px + k % 2, y - 1, pz + k / 2).getBlock()).getPath();
                        var on = world.local(px + k % 2, y, pz + k / 2);
                        room &= (under.equals("grass_block") || under.equals("podzol")) && on.canBeReplaced() && !on.liquid();
                    }
                    if(room) break;
                }
                int wx = world.minX + px, wz = world.minZ + pz;
                var biome = world.getBiomeProvider().getBiome(wx, y, wz, seed);
                long start = System.nanoTime();
                var around = Trees.INSTANCE.around(pack, world, biome, wx, wz, true);
                reading += System.nanoTime() - start;
                places++;
                // Every third one next to a wall that someone built
                Set<BlockPos> built = new HashSet<>();
                if(i % 3 == 0) for(int dy = -2; dy < 12; dy++) for(int d = -4; d <= 4; d++) {
                    BlockPos at = new BlockPos(wx + 4, y + dy, wz + d);
                    if(world.isAccessible(at.getX(), at.getY(), at.getZ())) {
                        built.add(at);
                    }
                }
                Map<BlockPos, BlockState> before = new java.util.HashMap<>();
                for(BlockPos at : built) {
                    before.put(at, world.getBlockState(at.getX(), at.getY(), at.getZ()));
                    world.setBlockState(at.getX(), at.getY(), at.getZ(), stone, false);
                }
                start = System.nanoTime();
                var trees = Trees.INSTANCE.candidates(pack, options, kind, big, around, random);
                var result = Growth.Companion.grow(trees, world, wx, y, wz, big, random, (cx, cz) -> cx >= world.minX && cz >= world.minZ && cx < world.minX + world.size && cz < world.minZ + world.size);
                slowest = Math.max(slowest, System.nanoTime() - start);
                if(result == null) none++;
                else {
                    TreeLook look = all.get(result.getFirst());
                    grown.merge(look.getId(), 1, Integer::sum);
                    String bad = check(world, result.getSecond(), wx, y, wz, big, look, options.getTrees().containsKey(kind));
                    if(bad != null) {
                        wrong++;
                        if(problem == null) problem = look.getId() + " at " + wx + " " + y + " " + wz + ": " + bad;
                    }
                }
                before.forEach((at, state) -> world.setBlockState(at.getX(), at.getY(), at.getZ(), state, false));
                if(i % 3 != 0 && result != null) result.getSecond().forEach((at, state) -> {
                    if(at.getY() > world.minY && at.getY() < world.maxY) world.setBlockState(at.getX(), at.getY(), at.getZ(), state, false);
                });
            }
            String text = kind + (big ? " x4" : "") + ": " + (grown.isEmpty() ? "nothing" : grown) + (none > 0 ? ", no room " + none : "");
            notes.add(Main.note(wrong > 0 ? "FAIL" : grown.isEmpty() ? "WARN" : "OK", text + (problem == null ? "" : ", " + wrong + " wrong, such as " + problem)));
        }
        notes.add(Main.note("OK", "reading a place takes %.0f ms, growing at most %.0f ms".formatted(reading / 1e6 / places, slowest / 1e6)));
        var camera = scene.camera(models, world.size / 2, world.size / 2);
        Path file = out.resolve("saplings-" + x + "_" + z + ".png");
        Pictures.write(camera.top(1000, 1000), file);
        Tour.forget();
        return Map.of("notes", notes, "image", file.toAbsolutePath().toString());
    }

    /** What is wrong with a tree, from what a player would see. */
    private static String check(PreviewWorld world, Map<BlockPos, BlockState> tree, int x, int y, int z, boolean big, TreeLook look, boolean said) {
        if(!big && look.getGiant() && !said) return "a giant from one sapling";
        Set<BlockPos> wood = new HashSet<>();
        for(var entry : tree.entrySet()) {
            BlockPos at = entry.getKey();
            var there = PreviewWorld.game(world.getBlockState(at.getX(), at.getY(), at.getZ()));
            boolean ground = at.getY() < y && Placement.Companion.natural(world.getBlockState(at.getX(), at.getY(), at.getZ()));
            if(!there.isAir() && !there.canBeReplaced() && !StructureModel.Companion.isLeaf(world.getBlockState(at.getX(), at.getY(), at.getZ())) && !ground) return "it takes the place of " + there;
            if(there.liquid()) return "it takes the place of water";
            if(StructureModel.Companion.isWood(entry.getValue())) wood.add(at);
        }
        if(wood.isEmpty()) return "it has no wood";
        boolean stands = false;
        for(int dx = -1; dx <= 2; dx++) for(int dz = -1; dz <= 2; dz++) for(int dy = 0; dy <= 1; dy++) stands |= wood.contains(new BlockPos(x + dx, y + dy, z + dz));
        if(!stands) return "the trunk is not where the sapling was";
        // In one piece
        ArrayDeque<BlockPos> open = new ArrayDeque<>(List.of(wood.stream().min(java.util.Comparator.comparingDouble(p -> p.distSqr(new BlockPos(x, y, z)))).get()));
        Set<BlockPos> seen = new HashSet<>(open);
        while(!open.isEmpty()) {
            BlockPos at = open.poll();
            for(BlockPos next : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                if(tree.containsKey(next) && !tree.get(next).isAir() && seen.add(next.immutable())) open.add(next.immutable());
            }
        }
        long solid = tree.values().stream().filter(state -> !state.isAir()).count();
        if(seen.size() < solid * 0.97) return (solid - seen.size()) + " of " + solid + " blocks hang in the air";
        return null;
    }
}
