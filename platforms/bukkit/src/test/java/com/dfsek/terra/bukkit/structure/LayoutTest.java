package com.dfsek.terra.bukkit.structure;

import com.dfsek.terra.bukkit.memory.Box;
import kotlin.ranges.IntRange;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;


class LayoutTest {
    private static final IntRange ANY = new IntRange(0, 100000);

    private static Door door(int x, int y, int z, Side side) {
        return new Door(x, y, z, side, "hall", "hall");
    }

    private static PieceRule rule(String id, int weight, IntRange count, IntRange depth, boolean end, int width, int height, int length, Door... doors) {
        return new PieceRule(id, List.of(new PieceFile(width, height, length, List.of(doors))), weight, count, depth, end, false);
    }

    private static final PieceRule HALL = rule("HALL", 1, new IntRange(0, 1), ANY, false, 11, 6, 11,
        door(5, 1, 0, Side.NORTH), door(5, 1, 10, Side.SOUTH), door(0, 1, 5, Side.WEST), door(10, 1, 5, Side.EAST));
    private static final PieceRule WAY = rule("WAY", 6, ANY, ANY, false, 5, 5, 9, door(2, 1, 0, Side.NORTH), door(2, 1, 8, Side.SOUTH));
    private static final PieceRule BEND = rule("BEND", 3, ANY, ANY, false, 5, 5, 5, door(2, 1, 0, Side.NORTH), door(4, 1, 2, Side.EAST));
    private static final PieceRule STAIR = rule("STAIR", 2, ANY, ANY, false, 5, 10, 9, door(2, 6, 0, Side.NORTH), door(2, 1, 8, Side.SOUTH));
    private static final PieceRule ROOM = rule("ROOM", 4, ANY, ANY, false, 9, 6, 13, door(4, 1, 0, Side.NORTH), door(0, 1, 6, Side.WEST), door(4, 1, 12, Side.SOUTH));
    private static final PieceRule THRONE = rule("THRONE", 1, new IntRange(1, 1), new IntRange(4, 1000), false, 15, 9, 15, door(7, 1, 0, Side.NORTH));
    private static final PieceRule WALL = rule("WALL", 1, ANY, ANY, true, 5, 5, 1, door(2, 1, 0, Side.NORTH));

    private static Layout dungeon() {
        return new Layout(List.of(HALL), List.of(HALL, WAY, BEND, STAIR, ROOM, THRONE, WALL), new IntRange(12, 24), 90, 0, 0);
    }

    private static List<PlacedPiece> normal(List<PlacedPiece> pieces) {
        return pieces.stream().filter(piece -> !piece.getRule().getEnd()).toList();
    }

    @Test
    void nothingStandsInAnotherPiece() {
        for(int seed = 0; seed < 400; seed++) {
            List<PlacedPiece> pieces = dungeon().build(seed, 100, 40, -300, null, null, 0);
            for(int i = 0; i < pieces.size(); i++) for(int j = 0; j < i; j++) {
                Box a = pieces.get(i).getBox(), b = pieces.get(j).getBox();
                boolean apart = a.getMaxX() < b.getMinX() || b.getMaxX() < a.getMinX() || a.getMaxZ() < b.getMinZ() || b.getMaxZ() < a.getMinZ()
                                || a.getMaxY() < b.getMinY() || b.getMaxY() < a.getMinY();
                assertTrue(apart, "seed " + seed + ": " + a + " and " + b);
            }
            for(PlacedPiece piece : pieces) {
                Box box = piece.getBox();
                assertTrue(box.getMinX() >= 10 && box.getMaxX() <= 190 && box.getMinZ() >= -390 && box.getMaxZ() <= -210, "out of reach: " + box);
            }
        }
    }

    @Test
    void everyDoorLeadsSomewhereOrIsKnownAsOpen() {
        int all = 0, open = 0;
        for(int seed = 0; seed < 400; seed++) {
            List<PlacedPiece> pieces = dungeon().build(seed, 0, 40, 0, null, null, 0);
            Set<List<Integer>> doors = new HashSet<>();
            for(PlacedPiece piece : pieces) for(Door door : piece.getRule().getFiles().getFirst().getDoors()) {
                Door there = piece.door(door);
                doors.add(List.of(there.getX(), there.getY(), there.getZ(), there.getSide().ordinal()));
                assertTrue(piece.getBox().has(there.getX(), there.getY(), there.getZ(), 0));
                assertFalse(piece.getBox().has(there.getX() + there.getSide().getDx(), there.getY(), there.getZ() + there.getSide().getDz(), 0), "a door that looks into its own piece");
            }
            for(PlacedPiece piece : pieces) for(Door door : piece.getRule().getFiles().getFirst().getDoors()) {
                Door there = piece.door(door);
                Side side = there.getSide();
                boolean joined = doors.contains(List.of(there.getX() + side.getDx(), there.getY() + side.getDy(), there.getZ() + side.getDz(), side.getOpposite().ordinal()));
                assertEquals(!joined, piece.getOpen().contains(there), "seed " + seed);
                all++;
                if(!joined) open++;
            }
        }
        assertTrue(open < all / 20, open + " of " + all + " doors have no room for a wall");
    }

    @Test
    void allPiecesHangTogether() {
        for(int seed = 0; seed < 200; seed++) {
            List<PlacedPiece> pieces = dungeon().build(seed, 0, 40, 0, null, null, 0);
            List<PlacedPiece> open = new ArrayList<>(List.of(pieces.getFirst()));
            Set<PlacedPiece> seen = new HashSet<>(open);
            while(!open.isEmpty()) {
                PlacedPiece piece = open.removeLast();
                for(Door own : piece.getRule().getFiles().getFirst().getDoors()) {
                    Door door = piece.door(own);
                    int x = door.getX() + door.getSide().getDx(), z = door.getZ() + door.getSide().getDz();
                    for(PlacedPiece next : pieces) if(next.getBox().has(x, door.getY(), z, 0) && seen.add(next)) open.add(next);
                }
            }
            assertEquals(pieces.size(), seen.size());
        }
    }

    @Test
    void whatIsAskedForIsThere() {
        Set<Integer> sizes = new HashSet<>();
        Set<List<String>> kinds = new HashSet<>();
        for(int seed = 0; seed < 400; seed++) {
            List<PlacedPiece> pieces = dungeon().build(seed, 0, 40, 0, null, null, 0);
            int size = normal(pieces).size();
            assertTrue(size >= 12 && size <= 25, "seed " + seed + " has " + size);
            assertEquals(1, pieces.stream().filter(piece -> piece.getRule() == THRONE).count(), "seed " + seed);
            assertEquals(1, pieces.stream().filter(piece -> piece.getRule() == HALL).count(), "seed " + seed);
            assertTrue(pieces.stream().filter(piece -> piece.getRule() == THRONE).allMatch(piece -> piece.getDepth() >= 4));
            sizes.add(size);
            kinds.add(pieces.stream().map(piece -> piece.getRule().getId() + piece.getX() + "," + piece.getZ()).sorted().toList());
        }
        assertTrue(sizes.size() > 8, "sizes " + sizes);
        assertTrue(kinds.size() > 390, "only " + kinds.size() + " different ones of 400");
    }

    @Test
    void theSameSeedMakesTheSameOne() {
        for(int seed = 0; seed < 50; seed++) {
            List<Box> one = dungeon().build(seed, 7, 40, 9, null, null, 0).stream().map(PlacedPiece::getBox).toList();
            assertEquals(one, dungeon().build(seed, 7, 40, 9, null, null, 0).stream().map(PlacedPiece::getBox).toList());
        }
    }

    @Test
    void turnedDoorsAgreeWithTurnedModels() {
        var turns = List.of(com.dfsek.terra.api.util.Rotation.NONE, com.dfsek.terra.api.util.Rotation.CW_90, com.dfsek.terra.api.util.Rotation.CW_180, com.dfsek.terra.api.util.Rotation.CCW_90);
        for(int turn = 0; turn < 4; turn++) for(int x = 0; x < 5; x++) for(int z = 0; z < 9; z++) {
            assertEquals(StructureModel.Companion.turned(x, z, 5, 9, turns.get(turn), false), PlacedPiece.Companion.turned(x, z, 5, 9, turn));
        }
    }

    /** Hills, with a lake to the east. */
    private static final Land HILLS = new Land() {
        @Override
        public int height(int x, int z) {
            return (int) (80 + 9 * Math.sin(x / 40.0) + 7 * Math.cos(z / 33.0));
        }

        @Override
        public boolean isWet(int x, int z) {
            return x > 35;
        }
    };

    private static Layout village() {
        Door west = new Door(0, 1, 6, Side.WEST, "house", "yard"), east = new Door(4, 1, 6, Side.EAST, "house", "yard");
        PieceRule road = new PieceRule("ROAD", List.of(new PieceFile(5, 2, 13, List.of(door(2, 1, 0, Side.NORTH), door(2, 1, 12, Side.SOUTH), west, east))), 4, ANY, ANY, false, true);
        PieceRule cross = new PieceRule("CROSS", List.of(new PieceFile(5, 2, 5, List.of(door(2, 1, 0, Side.NORTH), door(2, 1, 4, Side.SOUTH), door(0, 1, 2, Side.WEST), door(4, 1, 2, Side.EAST)))), 1, ANY, ANY, false, true);
        PieceRule house = rule("HOUSE", 8, ANY, ANY, false, 9, 9, 7, new Door(4, 1, 6, Side.SOUTH, "yard", "house"));
        return new Layout(List.of(cross), List.of(cross, road, house), new IntRange(10, 22), 80, 1, 3);
    }

    @Test
    void aVillageStandsOnItsLand() {
        int houses = 0;
        for(int seed = 0; seed < 200; seed++) {
            List<PlacedPiece> pieces = village().build(seed, 0, 90, 0, HILLS, null, 0);
            assertTrue(pieces.size() >= 8, "seed " + seed + " has " + pieces.size());
            for(PlacedPiece piece : pieces) {
                Box box = piece.getBox();
                assertTrue(box.getMaxX() <= 35, "in the lake");
                if(piece.getRule().getLay()) continue;
                houses++;
                int middle = HILLS.height((box.getMinX() + box.getMaxX()) / 2, (box.getMinZ() + box.getMaxZ()) / 2);
                assertTrue(Math.abs(box.getMinY() - middle) <= 3, box + " and the land is at " + middle);
                for(PlacedPiece other : pieces) {
                    if(other == piece || other.getRule().getLay()) continue;
                    Box there = other.getBox();
                    assertTrue(box.getMinX() - 1 > there.getMaxX() || box.getMaxX() + 1 < there.getMinX() || box.getMinZ() - 1 > there.getMaxZ() || box.getMaxZ() + 1 < there.getMinZ(), "too near");
                }
            }
        }
        assertTrue(houses > 800, "only " + houses + " houses in 200 villages");
    }

    @Test
    void noRoomLooksOutOfAHill() {
        int rooms = 0;
        for(int seed = 0; seed < 200; seed++) {
            // 58 at its lowest: the land goes from 64 to 96
            for(PlacedPiece piece : dungeon().build(seed, 0, 58, 0, null, HILLS, 3)) {
                if(piece.getDepth() == 0) continue;
                rooms++;
                Box box = piece.getBox();
                for(int x = box.getMinX(); x <= box.getMaxX(); x++) for(int z = box.getMinZ(); z <= box.getMaxZ(); z++) {
                    assertTrue(HILLS.height(x, z) >= box.getMaxY() + 2, box + " and the land is at " + HILLS.height(x, z));
                }
            }
        }
        assertTrue(rooms > 2400, "only " + rooms);
    }
}
