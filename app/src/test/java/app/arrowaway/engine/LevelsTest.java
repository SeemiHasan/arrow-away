package app.arrowaway.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.BeforeClass;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public class LevelsTest {
    /** Building all the boards is the slow part, so the tests that walk every level share them. */
    private static final List<Board> BOARDS = new ArrayList<>();

    @BeforeClass
    public static void buildEveryLevel() {
        for (Levels.Mode mode : Levels.Mode.values()) {
            BOARDS.addAll(IntStream.rangeClosed(1, mode.last).parallel()
                    .mapToObj(i -> Levels.create(mode, i)).collect(Collectors.toList()));
        }
    }

    @Test
    public void everyLevelCanBeClearedInAnyLegalOrder() {
        for (Board board : BOARDS) {
            for (int run = 0; run < 3; run++) {
                board.reset();
                Random random = new Random(run);
                while (!board.isCleared()) {
                    int n = board.arrowCount();
                    int offset = random.nextInt(n);
                    boolean moved = false;
                    for (int i = 0; i < n && !moved; i++) moved = board.remove((offset + i) % n);
                    assertTrue("stuck on level " + (BOARDS.indexOf(board) + 1), moved);
                }
            }
        }
    }

    @Test
    public void arrowsAreConnectedPointForwardAndDoNotShareCells() {
        for (Board board : BOARDS) {
            board.reset();
            boolean[] seen = new boolean[board.shape.cells];
            for (int id = 0; id < board.arrowCount(); id++) {
                Arrow a = board.arrow(id);
                int n = a.length();
                assertTrue(n >= 2);
                for (int k = 0; k < n; k++) {
                    assertTrue(board.inShape(a.x(k), a.y(k), a.z(k)));
                    int c = board.shape.cell(a.x(k), a.y(k), a.z(k));
                    assertFalse("shared cell", seen[c]);
                    seen[c] = true;
                    assertTrue(k == 0 || Math.abs(a.x(k) - a.x(k - 1)) + Math.abs(a.y(k) - a.y(k - 1))
                            + Math.abs(a.z(k) - a.z(k - 1)) == 1);
                }
                assertEquals(a.dx(), a.x(n - 1) - a.x(n - 2));
                assertEquals(a.dy(), a.y(n - 1) - a.y(n - 2));
                assertEquals(a.dz(), a.z(n - 1) - a.z(n - 2));
            }
        }
    }

    @Test
    public void levelsGetHard() {
        for (int i = 0; i < BOARDS.size(); i++) {
            int level = i < Levels.Mode.FLAT.last ? i + 1 : i + 1 - Levels.Mode.FLAT.last;
            Board board = BOARDS.get(i);
            int chain = board.longestChain();
            assertTrue("level " + level + " has a chain of " + chain, chain >= (level < 30 ? 4 : 6));
            assertTrue("level " + level + " is too open", board.freeCount() * 5 < board.arrowCount() * 3);
            if (level >= 30) assertTrue("level " + level, board.arrowCount() >= 25);
        }
    }

    @Test
    public void sameLevelIsAlwaysTheSame() {
        Board a = Levels.create(Levels.Mode.FLAT, 37);
        Board b = Levels.create(Levels.Mode.FLAT, 37);
        assertEquals(a.arrowCount(), b.arrowCount());
        for (int y = 0; y < a.shape.height; y++) {
            for (int x = 0; x < a.shape.width; x++) {
                assertEquals(a.arrowAt(x, y, 0), b.arrowAt(x, y, 0));
            }
        }
    }

    @Test
    public void blockedArrowStaysOnTheBoard() {
        Board board = Levels.create(Levels.Mode.FLAT, 5);
        int before = board.remaining();
        for (int id = 0; id < board.arrowCount(); id++) {
            if (!board.canLeave(id)) {
                assertFalse(board.remove(id));
                assertEquals(before, board.remaining());
                return;
            }
        }
    }

    @Test
    public void savedGameComesBack() {
        Board board = Levels.create(Levels.Mode.FLAT, 12);
        for (int i = 0; i < 4; i++) board.remove(board.findFree());
        Board restored = Levels.create(Levels.Mode.FLAT, 12);
        restored.restoreState(board.saveState());
        assertEquals(board.saveState(), restored.saveState());
    }

    @Test
    public void tamperedSavesCannotBreakTheRules() {
        Board board = Levels.create(Levels.Mode.FLAT, 12);
        int all = board.arrowCount();
        String zeros = "0".repeat(all);
        for (String bad : new String[] {null, "", "1", "x".repeat(all), "1".repeat(all + 1),
                "1".repeat(all - 1) + "é"}) {
            board.restoreState(bad);
            assertEquals(all, board.remaining());
        }
        for (int id = 0; id < all; id++) {
            board.reset();
            if (board.canLeave(id)) continue;
            board.restoreState(zeros.substring(0, id) + "1" + zeros.substring(id + 1));
            assertEquals("blocked arrow removed by a save", all, board.remaining());
        }
    }

    @Test
    public void outOfRangeLevelsAreClamped() {
        for (Levels.Mode mode : Levels.Mode.values()) {
            assertEquals(1, mode.clamp(Integer.MIN_VALUE));
            assertEquals(mode.last, mode.clamp(Integer.MAX_VALUE));
        }
        Levels.create(Levels.Mode.FLAT, -5);
        Levels.create(Levels.Mode.FLAT, 999_999);
    }
}
