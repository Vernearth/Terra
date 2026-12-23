package com.dfsek.terra.bukkit.structure;

import kotlin.Pair;
import org.bukkit.TreeType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;


class TreesTest {
    private static final Set<String> NOT_SAPLINGS = Set.of("RED_MUSHROOM", "BROWN_MUSHROOM", "CHORUS_PLANT", "CRIMSON_FUNGUS", "WARPED_FUNGUS");

    private static TreeLook tree(String id, String kind, int height, int trunk) {
        return new TreeLook(id, Map.of(kind, 1.0), height, trunk);
    }

    private static Trees.Choice<String> choice(TreeLook look) {
        return new Trees.Choice<>(look.getId(), look, 1);
    }

    private static List<String> names(List<Trees.Choice<String>> group) {
        return group.stream().map(Trees.Choice::getTree).toList();
    }

    @Test
    void everySaplingOfTheGameIsKnown() {
        for(TreeType type : TreeType.values()) assertEquals(NOT_SAPLINGS.contains(type.name()), Trees.INSTANCE.sapling(type) == null, type.name());
    }

    @Test
    void theKindComesFromTheNameOfTheBlock() {
        assertEquals("dark_oak", TreeLook.Companion.kind("stripped_dark_oak_wood"));
        assertEquals("pale_oak", TreeLook.Companion.kind("pale_oak_leaves"));
        assertEquals("oak", TreeLook.Companion.kind("oak_log"));
        assertEquals("poplar", TreeLook.Companion.kind("red_poplar_leaves"));
        assertEquals("azalea", TreeLook.Companion.kind("flowering_azalea_leaves"));
        assertNull(TreeLook.Companion.kind("oak_planks"));
        assertNull(TreeLook.Companion.kind("moss_carpet"));
    }

    private static TreeLook look(String wood, int trunk, int height, String leaves, int count, String other, int others) {
        List<Pair<String, Integer>> blocks = new ArrayList<>();
        for(int y = 0; y < height; y++) for(int i = 0; i < trunk; i++) blocks.add(new Pair<>(wood, y));
        for(int i = 0; i < count; i++) blocks.add(new Pair<>(leaves, height));
        for(int i = 0; i < others; i++) blocks.add(new Pair<>(other, 0));
        return TreeLook.Companion.of("ANY", blocks);
    }

    @Test
    void aTreeIsKnownByItsWoodAndItsLeaves() {
        TreeLook birch = look("birch_wood", 4, 10, "oak_leaves", 60, "acacia_leaves", 20);
        assertEquals(Map.of("birch", 1.0, "oak", 1.0, "acacia", 0.35), birch.getKinds());
        assertEquals(11, birch.getHeight());
        assertFalse(birch.getGiant());
        assertTrue(look("mangrove_wood", 40, 30, "spruce_leaves", 300, "spruce_leaves", 0).getGiant());
    }

    @Test
    void whatIsNotALivingTreeIsNotOne() {
        assertNull(look("oak_log", 1, 12, "oak_leaves", 0, "stone", 0), "dead");
        assertNull(look("oak_log", 1, 1, "oak_leaves", 20, "stone", 0), "a bush");
        assertNull(look("oak_log", 4, 8, "oak_leaves", 30, "oak_planks", 200), "a house with a garden");
    }

    @Test
    void oneSaplingNeverMakesAGiantAndFourLookForOne() {
        var small = choice(tree("SMALL", "spruce", 12, 1));
        var tall = choice(tree("TALL", "spruce", 24, 1));
        var giant = choice(tree("GIANT", "spruce", 60, 80));
        for(var group : Trees.INSTANCE.groups("spruce", false, List.of(small, giant), List.of(small, tall, giant))) assertFalse(names(group).contains("GIANT"));
        assertEquals(List.of("GIANT"), names(Trees.INSTANCE.groups("spruce", true, List.of(small, tall), List.of(small, tall, giant)).getFirst()));
        assertEquals(List.of("TALL"), names(Trees.INSTANCE.groups("spruce", true, List.of(small, tall), List.of(small, tall)).getFirst()));
    }

    @Test
    void thePlaceComesBeforeThePackAndAnotherWoodOnlyWithoutThisOne() {
        var here = choice(tree("HERE", "birch", 10, 1));
        var there = choice(tree("THERE", "birch", 10, 1));
        var maple = choice(tree("MAPLE", "dark_oak", 20, 10));
        var birch = Trees.INSTANCE.groups("birch", false, List.of(maple, here), List.of(maple, here, there));
        assertEquals(List.of("HERE"), names(birch.getFirst()));
        for(var group : birch) assertFalse(names(group).contains("MAPLE"));
        assertEquals(List.of(List.of("HERE", "MAPLE")), Trees.INSTANCE.groups("cherry", false, List.of(here, maple), List.of(here, there, maple)).stream().map(TreesTest::names).toList());
        assertTrue(Trees.INSTANCE.groups("cherry", false, List.of(), List.of(there)).isEmpty());
    }

    @Test
    void manyTreesAreOrderedToo() {
        TreeLook look = tree("ANY", "oak", 10, 1);
        List<Trees.Choice<Integer>> group = new ArrayList<>();
        for(int i = 0; i < 200; i++) group.add(new Trees.Choice<>(i, look, 1 + i % 7));
        for(int i = 0; i < 300; i++) assertEquals(4, Trees.INSTANCE.order(List.of(group), new Random(i), 4).size());
    }

    @Test
    void theCommonOnesGrowMoreOften() {
        TreeLook look = tree("ANY", "oak", 10, 1);
        var group = List.of(new Trees.Choice<>("RARE", look, 1), new Trees.Choice<>("COMMON", look, 9));
        Random random = new Random(1);
        int common = 0;
        for(int i = 0; i < 2000; i++) if(Trees.INSTANCE.order(List.of(group), random, 4).getFirst().equals("COMMON")) common++;
        assertEquals(0.9, common / 2000.0, 0.03);
    }
}
