package com.dfsek.terra.bukkit.structure;

import com.dfsek.terra.bukkit.memory.Box;
import com.dfsek.terra.bukkit.memory.Memory;
import com.dfsek.terra.bukkit.memory.Refill;
import com.dfsek.terra.bukkit.memory.StructureBook;
import com.dfsek.terra.bukkit.memory.StructureRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;


class StructureBookTest {
    @TempDir
    Path folder;

    private final List<String> problems = new ArrayList<>();

    private StructureBook book() {
        return new StructureBook(folder, (text, error) -> {
            problems.add(text);
            return kotlin.Unit.INSTANCE;
        });
    }

    private static StructureRecord tower(int x, int z) {
        return new StructureRecord("TOWER", x, 70, z, 42, List.of(new Box(x - 5, 68, z - 5, x + 5, 90, z + 5)), 1000);
    }

    private long lines() throws Exception {
        try(var files = Files.list(folder)) {
            return files.mapToLong(file -> {
                try {
                    return Files.readAllLines(file).stream().filter(line -> !line.isBlank()).count();
                } catch(Exception e) {
                    throw new IllegalStateException(e);
                }
            }).sum();
        }
    }

    @Test
    void whatHappenedIsThereAfterARestart() {
        StructureBook book = book();
        StructureRecord tower = tower(100, -700);
        tower.getMissing().addAll(List.of(StructureBook.Companion.chunk(7, -44), StructureBook.Companion.chunk(-7, 44)));
        assertTrue(book.add(tower));
        assertFalse(book.add(tower(100, -700)), "the same one again");
        UUID one = UUID.randomUUID(), two = UUID.randomUUID();
        assertTrue(book.found(tower, one));
        assertFalse(book.found(tower, one));
        book.found(tower, two);
        book.filled(tower, 123456789012L, 5000);
        book.filled(tower, 123456789012L, 9000);
        book.bossDied(tower, 7777);
        book.placed(tower, StructureBook.Companion.chunk(7, -44));
        book.saved(null);

        StructureRecord again = book().at(100, 80, -700, 0).getFirst();
        assertEquals("TOWER,100,70,-700", again.getKey());
        assertEquals(42, again.getSeed());
        assertEquals(1000, again.getSince());
        assertEquals(java.util.Set.of(one, two), again.getFound());
        assertEquals(9000, again.getFilled().get(123456789012L));
        assertEquals(7777, again.getBossDied());
        assertEquals(java.util.Set.of(StructureBook.Companion.chunk(-7, 44)), again.getMissing());
        assertTrue(problems.isEmpty(), problems.toString());
    }

    @Test
    void aPartCountsOnlyWhenItsChunkIsSaved() {
        StructureBook book = book();
        long one = StructureBook.Companion.chunk(7, -44), two = StructureBook.Companion.chunk(8, -44);
        StructureRecord tower = tower(100, -700);
        tower.getMissing().addAll(List.of(one, two));
        book.add(tower);
        book.placed(tower, one);
        book.placed(tower, two);
        assertTrue(tower.getMissing().isEmpty());
        assertEquals(java.util.Set.of(one, two), book().at(100, 80, -700, 0).getFirst().getMissing(), "the server stopped before it saved them");
        book.saved(one);
        assertEquals(java.util.Set.of(two), book().at(100, 80, -700, 0).getFirst().getMissing());
        book.saved(null);
        assertTrue(book().at(100, 80, -700, 0).getFirst().getMissing().isEmpty());
    }

    @Test
    void theSameOneMadeAgainIsNew() {
        StructureBook book = book();
        StructureRecord tower = tower(100, -700); // since 1000
        book.add(tower);
        UUID one = UUID.randomUUID();
        book.found(tower, one);
        book.filled(tower, 5, 5);
        book.bossDied(tower, 7);
        StructureRecord fresh = new StructureRecord("TOWER", 100, 70, -700, 42, tower.getBoxes(), 3000);
        assertFalse(book.add(fresh));
        book.renew(tower, 2000);
        for(StructureBook each : List.of(book, book())) {
            StructureRecord now = each.at(100, 80, -700, 0).getFirst();
            assertEquals(1, each.at(100, 80, -700, 0).size());
            assertEquals(3000, now.getSince());
            assertEquals(java.util.Set.of(one), now.getFound());
            assertTrue(now.getFilled().isEmpty());
            assertEquals(0, now.getBossDied());
        }
        // Another time, and nothing comes back there
        book.renew(fresh, 4000);
        assertTrue(book.at(100, 80, -700, 0).isEmpty());
        assertTrue(book().at(100, 80, -700, 0).isEmpty());
    }

    @Test
    void aPlaceIsInsideOnlyWhereTheBoxesAre() {
        StructureBook book = book();
        // Two rooms with a gap between them, on both sides of a border of files
        StructureRecord rooms = new StructureRecord("ROOMS", 511, 50, 0, 1, List.of(new Box(500, 50, 0, 508, 55, 8), new Box(520, 50, 0, 530, 55, 8)), 0);
        book.add(rooms);
        assertEquals(1, book.at(508, 55, 8, 0).size());
        assertEquals(1, book.at(530, 50, 0, 0).size());
        assertEquals(0, book.at(514, 52, 4, 0).size(), "between the rooms");
        assertEquals(1, book.at(510, 52, 4, 2).size(), "near the first");
        assertEquals(0, book.at(508, 56, 8, 0).size(), "above");
        assertEquals(1, book().at(525, 51, 4, 0).size(), "from the other file, without having read the first");
        assertEquals(1, book.inChunk(32, 0).size());
        assertEquals(0, book.inChunk(34, 0).size());
    }

    @Test
    void theNearestOnesComeInOrder() {
        StructureBook book = book();
        for(int x : new int[]{ 900, -300, 40, 2000 }) book.add(tower(x, 0));
        assertEquals(List.of(40, -300, 900), book.around(0, 0, 1000).stream().map(StructureRecord::getX).toList());
        assertEquals(List.of(40), book.around(0, 0, 100).stream().map(StructureRecord::getX).toList());
        assertEquals(List.of(40, -300, 900, 2000), book().around(0, 0, 3000).stream().map(StructureRecord::getX).toList());
    }

    @Test
    void aLineThatWasCutCostsOnlyItself() throws Exception {
        StructureBook book = book();
        StructureRecord tower = tower(10, 10);
        book.add(tower);
        Path file;
        try(var files = Files.list(folder)) {
            file = files.findFirst().orElseThrow();
        }
        Files.writeString(file, "F\tTOWER,10,70,10\t1234-", StandardOpenOption.APPEND);
        book.bossDied(tower, 55);
        StructureRecord again = book().at(10, 70, 10, 0).getFirst();
        assertEquals(55, again.getBossDied());
        assertEquals(1, problems.size());
    }

    @Test
    void oldNewsAreTidiedUp() throws Exception {
        StructureBook book = book();
        StructureRecord tower = tower(10, 10);
        book.add(tower);
        for(int i = 1; i <= 500; i++) book.filled(tower, 77, i);
        assertEquals(501, lines());
        assertEquals(500, book().at(10, 70, 10, 0).getFirst().getFilled().get(77L));
        assertEquals(2, lines());
        assertEquals(500, book().at(10, 70, 10, 0).getFirst().getFilled().get(77L));
    }

    @Test
    void aStructureThatIsGoneStaysGone() {
        StructureBook book = book();
        StructureRecord tower = tower(10, 10);
        book.add(tower);
        book.remove(tower);
        book.bossDied(tower, 5);
        assertTrue(book.at(10, 70, 10, 0).isEmpty());
        assertTrue(book().at(10, 70, 10, 0).isEmpty());
        assertTrue(book.add(tower(10, 10)), "and can come back");
        assertEquals(1, book().at(10, 70, 10, 0).size());
    }

    @Test
    void manyThreadsCanWriteAtOnce() {
        StructureBook book = book();
        long added = IntStream.range(0, 4000).parallel().filter(i -> book.add(tower(i % 2000 * 13 - 9000, i % 2000 * 7 - 5000))).count();
        assertEquals(2000, added);
        assertEquals(2000, book().around(0, 0, 40000).size());
        assertTrue(problems.isEmpty());
    }

    @Test
    void timesAreRead() {
        assertEquals(90_000L, Memory.Companion.millis("90s"));
        assertEquals(129_600_000L, Memory.Companion.millis("1d 12h"));
        for(String wrong : List.of("", "3", "h", "3x", "3h4", "-3h", "0m")) assertNull(Memory.Companion.millis(wrong), wrong);
    }

    @Test
    void anEmptyChestFillsWhenItsTimeComes() {
        assertEquals(Refill.START, Refill.Companion.of(null, 100, 50, true));
        assertEquals(Refill.NOTHING, Refill.Companion.of(80L, 100, 50, true));
        assertEquals(Refill.FILL, Refill.Companion.of(50L, 100, 50, true));
        assertEquals(Refill.NOTHING, Refill.Companion.of(50L, 100, 50, false), "someone keeps things in it");
    }
}
