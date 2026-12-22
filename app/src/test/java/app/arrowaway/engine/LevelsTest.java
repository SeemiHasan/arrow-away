package app.arrowaway.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.BeforeClass;
import org.junit.Test;

import java.util.Random;
import java.util.stream.IntStream;

public class LevelsTest {
    /** Building all the boards is the slow part, so the tests that walk every level share them. */
    private static final Board[] BOARDS = new Board[Levels.LAST + 1];

    @BeforeClass
    public static void buildEveryLevel() {
        IntStream.rangeClosed(1, Levels.LAST).parallel().forEach(i -> BOARDS[i] = Levels.create(i));
    }

    @Test
    public void everyLevelCanBeClearedInAnyLegalOrder() {
        for (int level = 1; level <= Levels.LAST; level++) {
            Board board = BOARDS[level];
            for (int run = 0; run < 3; run++) {
                board.reset();
                Random random = new Random(run);
                while (!board.isCleared()) {
                    int n = board.arrowCount();
                    int offset = random.nextInt(n);
                    boolean moved = false;
                    for (int i = 0; i < n && !moved; i++) moved = board.remove((offset + i) % n);
                    assertTrue("stuck on level " + level, moved);
                }
            }
        }
    }

    @Test
    public void arrowsAreConnectedPointForwardAndDoNotShareCells() {
        for (int level = 1; level <= Levels.LAST; level++) {
            Board board = BOARDS[level];
            board.reset();
            boolean[] seen = new boolean[board.width * board.height];
            boolean anyBlocked = false;
            for (int id = 0; id < board.arrowCount(); id++) {
                Arrow a = board.arrow(id);
                assertTrue(a.length() >= 2);
                for (int k = 0; k < a.length(); k++) {
                    assertTrue(board.inShape(a.x(k), a.y(k)));
                    int c = a.y(k) * board.width + a.x(k);
                    assertFalse("shared cell on level " + level, seen[c]);
                    seen[c] = true;
                    if (k > 0) {
                        assertEquals(1, Math.abs(a.x(k) - a.x(k - 1)) + Math.abs(a.y(k) - a.y(k - 1)));
                    }
                }
                int n = a.length();
                assertEquals(a.dx(), a.x(n - 1) - a.x(n - 2));
                assertEquals(a.dy(), a.y(n - 1) - a.y(n - 2));
                anyBlocked |= !board.canLeave(id);
            }
            assertTrue("no puzzle on level " + level, anyBlocked);
        }
    }

    @Test
    public void sameLevelIsAlwaysTheSame() {
        Board a = Levels.create(37);
        Board b = Levels.create(37);
        assertEquals(a.arrowCount(), b.arrowCount());
        for (int y = 0; y < a.height; y++) {
            for (int x = 0; x < a.width; x++) assertEquals(a.arrowAt(x, y), b.arrowAt(x, y));
        }
    }

    @Test
    public void blockedArrowStaysOnTheBoard() {
        Board board = Levels.create(5);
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
        Board board = Levels.create(12);
        for (int i = 0; i < 4; i++) board.remove(board.findFree());
        Board restored = Levels.create(12);
        restored.restoreState(board.saveState());
        assertEquals(board.saveState(), restored.saveState());
    }

    @Test
    public void tamperedSavesCannotBreakTheRules() {
        Board board = Levels.create(12);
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
        assertEquals(1, Levels.clamp(Integer.MIN_VALUE));
        assertEquals(Levels.LAST, Levels.clamp(Integer.MAX_VALUE));
        Levels.create(-5);
        Levels.create(999_999);
    }
}
