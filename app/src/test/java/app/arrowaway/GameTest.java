package app.arrowaway;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.widget.TextView;

import app.arrowaway.engine.Board;
import app.arrowaway.engine.Figure;
import app.arrowaway.engine.Levels;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowChoreographer;
import org.robolectric.shadows.ShadowLooper;

import java.time.Duration;
import java.util.Random;
import java.util.concurrent.TimeUnit;

/** Plays the real screen by touch. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w411dp-h891dp-xxhdpi")
public class GameTest {
    private static SharedPreferences saved() {
        return Player.saved();
    }

    @Test
    public void clearsALevelAndMovesOn() throws Exception {
        Player p = new Player();
        p.screenshot("flat1");
        p.clearLevel(new Random(1));
        p.press("Next level");
        assertNotNull(p.text("Level 2"));
        assertEquals(2, saved().getInt("unlocked", 0));
        p.press("Levels");
        p.screenshot("picker");
    }

    @Test
    public void clearsAFigureAndKeepsBothModesApart() throws Exception {
        Player p = new Player();
        p.tapArrow(p.freeArrows().get(0));
        p.settle();
        String flat = saved().getString("board", "");
        p.press("3D");
        assertNotNull(p.text("Level 1: Cube"));
        p.screenshot("figure1");
        p.clearLevel(new Random(1));
        p.press("Next level");
        assertNotNull(p.text("Level 2: Tower"));
        assertEquals(1, saved().getInt("unlocked", 1));
        p.press("Flat");
        assertNotNull(p.text("Level 1"));
        assertEquals(flat, p.board().saveState());
        assertEquals(2, saved().getInt("figure_unlocked", 0));
    }

    @Test
    public void modeIsRemembered() {
        new Player().press("3D");
        assertNotNull(new Player().text("Level 1: Cube"));
    }

    @Test
    public void threeBlockedTapsLoseAndTryAgainResets() throws Exception {
        for (Levels.Mode mode : Levels.Mode.values()) {
            Player.jumpTo(mode, 9);
            String hearts = mode == Levels.Mode.FIGURE ? "figure_hearts" : "hearts";
            Player p = new Player();
            for (int i = 0; i < 3; i++) {
                p.tapArrow(p.blockedArrow());
                p.settle();
            }
            assertEquals(0, saved().getInt(hearts, -1));
            p.screenshot("lost_" + mode);
            int before = p.board().remaining();
            p.tapArrow(p.freeArrowInSight());
            assertEquals("the board must be locked", before, p.board().remaining());
            p.press("Try again");
            assertEquals(3, saved().getInt(hearts, -1));
        }
    }

    @Test
    public void blockedArrowTurnsRedThenRecovers() {
        Player p = new Player();
        int red = p.activity.getColor(R.color.blocked);
        assertFalse(p.shows(red));
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16));
        p.tapArrow(p.blockedArrow());
        ShadowLooper.idleMainLooper(64, TimeUnit.MILLISECONDS);
        assertTrue(p.shows(red));
        p.settle();
        assertFalse(p.shows(red));
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    public void anArrowFliesStraightOffItsFace() throws Exception {
        Player.jumpTo(Levels.Mode.FIGURE, 9);
        Player p = new Player();
        int blue = p.activity.getColor(R.color.active);
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16));
        for (int i = 0; i < 4; i++) {
            int id = p.freeArrowInSight();
            p.tapArrow(id);
            for (int k = 0; k < 24; k++) ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
            assertTrue(p.shows(blue));
            p.screenshot("flying_" + id);
            p.settle();
            assertFalse(p.shows(blue));
        }
    }

    @Test
    public void draggingTurnsAFigureAndPlaysNothing() {
        Player.jumpTo(Levels.Mode.FIGURE, 7);
        Player p = new Player();
        int before = p.board().remaining();
        int[] seen = new int[2];
        for (int i = 0; i < 2; i++) {
            seen[i] = java.util.Arrays.hashCode(pixels(p));
            p.drag(p.puzzle().getWidth() / 2f, p.puzzle().getHeight() / 2f, 260, 90);
        }
        assertNotEquals(seen[0], seen[1]);
        assertEquals(before, p.board().remaining());
        assertEquals(3, saved().getInt("figure_hearts", 3));
    }

    private static int[] pixels(Player p) {
        android.graphics.Bitmap b = p.picture(p.puzzle());
        int[] out = new int[b.getWidth() * b.getHeight()];
        b.getPixels(out, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        return out;
    }

    @Test
    public void pinchZoomsAndTapsStillLand() throws Exception {
        for (Levels.Mode mode : Levels.Mode.values()) {
            Player.jumpTo(mode, 34);
            Player p = new Player();
            int before = p.board().remaining();
            pinch(p, 300, 900);
            assertTrue("zoomed to " + p.puzzle().zoom, p.puzzle().zoom > 1.5f);
            assertEquals("a pinch is not a tap", before, p.board().remaining());
            p.screenshot("zoomed_" + mode);
            p.drag(500, 700, -4000, -4000); // must stop at the edge
            p.drag(500, 700, 3000, 3000);
            float[] hit = null;
            for (float y = 5; y < p.puzzle().getHeight() && hit == null; y += 20) {
                for (float x = 5; x < p.puzzle().getWidth() && hit == null; x += 20) {
                    if (p.puzzle().arrowAt(x, y) != Board.EMPTY) hit = new float[] {x, y};
                }
            }
            assertNotNull("the board is out of sight", hit);
            pinch(p, 900, 450); // fingers can't get closer than about 27 mm, so do it twice
            pinch(p, 900, 450);
            assertEquals(1f, p.puzzle().zoom, 0.01f);
            p.tapArrow(p.freeArrows().get(0));
            assertEquals(before - 1, p.board().remaining());
        }
    }

    /** Moves two fingers apart or together around the middle of the puzzle. */
    private static void pinch(Player p, float from, float to) {
        PuzzleView v = p.puzzle();
        long start = SystemClock.uptimeMillis();
        for (int i = 0; i <= 12; i++) {
            float gap = from + (to - from) * i / 10f;
            if (i == 0) send(v, start, MotionEvent.ACTION_DOWN, 1, gap);
            if (i == 0) send(v, start, MotionEvent.ACTION_POINTER_DOWN | 1 << 8, 2, gap);
            if (i > 0 && i <= 10) send(v, start, MotionEvent.ACTION_MOVE, 2, gap);
            if (i == 11) send(v, start, MotionEvent.ACTION_POINTER_UP | 1 << 8, 2, to);
            if (i == 12) send(v, start, MotionEvent.ACTION_UP, 1, to);
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
        }
    }

    private static void send(PuzzleView v, long start, int action, int fingers, float gap) {
        MotionEvent.PointerProperties[] ids = new MotionEvent.PointerProperties[fingers];
        MotionEvent.PointerCoords[] at = new MotionEvent.PointerCoords[fingers];
        for (int i = 0; i < fingers; i++) {
            ids[i] = new MotionEvent.PointerProperties();
            ids[i].id = i;
            at[i] = new MotionEvent.PointerCoords();
            at[i].x = v.getWidth() / 2f + (i == 0 ? -gap / 2 : gap / 2);
            at[i].y = v.getHeight() / 2f;
            at[i].pressure = 1;
        }
        v.dispatchTouchEvent(MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, fingers,
                ids, at, 0, 0, 1, 1, 0, 0, 0, 0));
    }

    @Test
    public void gameIsKeptWhenTheAppIsClosed() {
        Player p = new Player();
        p.tapArrow(p.freeArrows().get(0));
        p.settle();
        String state = p.board().saveState();
        p.activity.finish();
        assertEquals(state, new Player().board().saveState());
    }

    @Test
    public void updatingFromTheOldLevelsKeepsUnlockedOnes() {
        saved().edit().putInt("unlocked", 23).putInt("level", 9).putInt("hearts", 1)
                .putString("board", "0110").commit();
        Player p = new Player();
        assertNotNull(p.text("Level 9"));
        assertEquals(23, saved().getInt("unlocked", 0));
        assertEquals(p.board().arrowCount(), p.board().remaining());
        p.tapArrow(p.blockedArrow());
        assertEquals("starts over with full hearts", 2, saved().getInt("hearts", -1));
    }

    @Test
    public void newFiguresKeepFlatGamesAndUnlockedFigures() {
        Player p = new Player();
        p.tapArrow(p.freeArrows().get(0));
        p.settle();
        String flat = p.board().saveState();
        saved().edit().putInt("levels_version", 2).putInt("figure_unlocked", 12)
                .putInt("figure_level", 5).putInt("figure_hearts", 1)
                .putString("figure_board", "0110").commit();
        p = new Player();
        assertEquals(flat, p.board().saveState());
        p.press("3D");
        assertNotNull(p.text("Level 5: Frame"));
        assertEquals(p.board().arrowCount(), p.board().remaining());
        assertEquals(12, saved().getInt("figure_unlocked", 0));
        assertFalse(saved().contains("figure_hearts"));
    }

    @Test
    public void touchesThroughAnOverlayAreIgnored() {
        Player p = new Player();
        float[] at = p.reach(p.freeArrows().get(0));
        int before = p.board().remaining();
        p.tap(at[0], at[1], MotionEvent.FLAG_WINDOW_IS_OBSCURED);
        assertEquals(before, p.board().remaining());
        p.tap(at[0], at[1], 0);
        assertEquals(before - 1, p.board().remaining());
    }

    @Test
    public void corruptProgressFallsBackSafely() {
        saved().edit().putInt("levels_version", Levels.VERSION).putString("unlocked", "lots")
                .putInt("level", 99_999).putInt("hearts", -8).putInt("hints", 4_000)
                .putInt("board", 7).putString("figures_mode", "?").commit();
        Player p = new Player();
        assertNotNull(p.text("Level 1"));
        assertNotNull(p.text("Try again"));
    }

    @Test
    public void appAsksForNoPermissions() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        assertNull(c.getPackageManager().getPackageInfo(
                c.getPackageName(), PackageManager.GET_PERMISSIONS).requestedPermissions);
    }

    @Test
    public void aHintTurnsTheFigureUntilTheArrowCanBeTapped() {
        for (int level = 25; level < 37; level++) { // each figure once
            Player.jumpTo(Levels.Mode.FIGURE, level);
            Player p = new Player();
            for (int id = 0; id < p.board().arrowCount(); id += 9) {
                p.puzzle().showHint(id);
                p.settle();
                assertTrue("level " + level + " arrow " + id, p.isInSight(id));
            }
        }
    }

    @Test
    public void hintsAreCounted() throws Exception {
        for (Levels.Mode mode : Levels.Mode.values()) {
            Player.jumpTo(mode, 45);
            Player p = new Player();
            p.screenshot("level45_" + mode);
            p.press("Hint (3)");
            assertNotNull(p.text("Hint (2)"));
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h533dp-hdpi", fontScale = 2f)
    public void buttonLabelsFitWithLargeTextOnASmallPhone() throws Exception {
        Player p = new Player();
        p.screenshot("small_large_text");
        for (String label : new String[] {"Flat", "3D", "Levels", "Hint (3)", "Restart"}) {
            TextView button = p.text(label);
            assertEquals(1, button.getLineCount());
            float room = button.getWidth() - button.getPaddingLeft() - button.getPaddingRight();
            assertTrue(label, button.getLayout().getLineWidth(0) <= room);
            assertTrue(label, button.getLayout().getHeight() <= button.getHeight());
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-night-xhdpi")
    public void picturesOfEveryFigure() throws Exception {
        for (Figure figure : Figure.values()) {
            Player.jumpTo(Levels.Mode.FIGURE, 25 + figure.ordinal());
            new Player().screenshot("figure_" + figure);
        }
    }
}
