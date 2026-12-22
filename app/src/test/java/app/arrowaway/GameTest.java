package app.arrowaway;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import app.arrowaway.engine.Arrow;
import app.arrowaway.engine.Board;
import app.arrowaway.engine.Levels;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowChoreographer;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** Plays the real screen by touch. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w411dp-h891dp-xxhdpi")
public class GameTest {
    private static MainActivity open() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get();
        settle();
        return a;
    }

    private static void settle() {
        ShadowLooper.idleMainLooper(1500, TimeUnit.MILLISECONDS);
    }

    private static <T extends View> T find(View v, Class<T> type) {
        if (type.isInstance(v)) return type.cast(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                T hit = find(g.getChildAt(i), type);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static View withText(View v, String text) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof TextView && ((TextView) v).getText().toString().equals(text)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View hit = withText(g.getChildAt(i), text);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static View root(Activity a) {
        return a.findViewById(android.R.id.content);
    }

    private static void tapCell(Activity a, Board board, int x, int y, int flags) {
        BoardView v = find(root(a), BoardView.class);
        float d = a.getResources().getDisplayMetrics().density;
        float pad = Math.round(14 * d);
        float cell = Math.min(Math.round(58 * d), Math.min(
                (v.getWidth() - 2 * pad) / board.width, (v.getHeight() - 2 * pad) / board.height));
        int[] at = new int[2];
        v.getLocationInWindow(at);
        float px = at[0] + (v.getWidth() - cell * board.width) / 2 + (x + 0.5f) * cell;
        float py = at[1] + (v.getHeight() - cell * board.height) / 2 + (y + 0.5f) * cell;
        long t = SystemClock.uptimeMillis();
        for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent.PointerProperties p = new MotionEvent.PointerProperties();
            MotionEvent.PointerCoords c = new MotionEvent.PointerCoords();
            c.x = px;
            c.y = py;
            c.pressure = 1;
            a.getWindow().getDecorView().dispatchTouchEvent(MotionEvent.obtain(t, t, action, 1,
                    new MotionEvent.PointerProperties[] {p}, new MotionEvent.PointerCoords[] {c},
                    0, 0, 1, 1, 0, 0, 0, flags));
        }
    }

    private static void tapArrow(Activity a, Board board, int id) {
        Arrow arrow = board.arrow(id);
        tapCell(a, board, arrow.x(0), arrow.y(0), 0);
    }

    private static int blocked(Board b) {
        for (int i = 0; i < b.arrowCount(); i++) if (!b.isRemoved(i) && !b.canLeave(i)) return i;
        return -1;
    }

    private static SharedPreferences prefs() {
        return RuntimeEnvironment.getApplication()
                .getSharedPreferences("progress", Context.MODE_PRIVATE);
    }

    private static void shot(Activity a, String name) throws Exception {
        String dir = System.getenv("SCREENSHOT_DIR");
        if (dir == null) return;
        View v = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    @Test
    public void clearsALevelByTouchAndMovesOn() throws Exception {
        MainActivity a = open();
        shot(a, "level1");
        Board model = Levels.create(1);
        while (!model.isCleared()) {
            int id = model.findFree();
            tapArrow(a, model, id);
            model.remove(id);
        }
        settle();
        shot(a, "cleared");
        withText(root(a), "Next level").performClick();
        assertTrue(withText(root(a), "Level 2") != null);
        assertEquals(2, prefs().getInt("unlocked", 0));
        withText(root(a), "Levels").performClick();
        settle();
        shot(a, "picker");
    }

    @Test
    public void threeBlockedTapsLoseAndTryAgainResets() throws Exception {
        MainActivity a = open();
        Board model = Levels.create(1);
        for (int i = 0; i < 3; i++) {
            tapArrow(a, model, blocked(model));
            if (i == 0) {
                ShadowLooper.idleMainLooper(120, TimeUnit.MILLISECONDS);
                shot(a, "blocked");
            }
            settle();
        }
        shot(a, "lost");
        assertEquals(0, prefs().getInt("hearts", -1));
        tapArrow(a, model, model.findFree());
        settle();
        assertFalse("board must be locked", prefs().getString("board", "").contains("1"));
        withText(root(a), "Try again").performClick();
        assertEquals(3, prefs().getInt("hearts", -1));
    }

    @Test
    public void blockedArrowTurnsRedThenRecovers() {
        MainActivity a = open();
        Board model = Levels.create(1);
        BoardView v = find(root(a), BoardView.class);
        int red = a.getColor(R.color.blocked);
        assertFalse(shows(v, red));
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16));
        tapArrow(a, model, blocked(model));
        ShadowLooper.idleMainLooper(64, TimeUnit.MILLISECONDS);
        assertTrue(shows(v, red));
        settle();
        assertFalse(shows(v, red));
    }

    private static boolean shows(View v, int color) {
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        int[] pixels = new int[b.getWidth() * b.getHeight()];
        b.getPixels(pixels, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        for (int p : pixels) if (p == color) return true;
        return false;
    }

    @Test
    public void gameIsKeptWhenTheAppIsClosed() {
        MainActivity a = open();
        Board model = Levels.create(1);
        int id = model.findFree();
        tapArrow(a, model, id);
        settle();
        a.finish();
        MainActivity again = open();
        String expected = "Board with " + (model.arrowCount() - 1) + " arrows left";
        assertEquals(expected, find(root(again), BoardView.class).getContentDescription());
    }

    @Test
    public void touchesThroughAnOverlayAreIgnored() {
        MainActivity a = open();
        Board model = Levels.create(1);
        Arrow free = model.arrow(model.findFree());
        tapCell(a, model, free.x(0), free.y(0), MotionEvent.FLAG_WINDOW_IS_OBSCURED);
        settle();
        assertFalse(prefs().getString("board", "").contains("1"));
    }

    @Test
    public void corruptProgressFallsBackSafely() {
        prefs().edit().putString("unlocked", "lots").putInt("level", 99_999)
                .putInt("hearts", -8).putInt("hints", 4_000).putInt("board", 7).commit();
        MainActivity a = open();
        assertTrue(withText(root(a), "Level 1") != null);
        assertTrue(withText(root(a), "Try again") != null);
    }

    @Test
    public void appAsksForNoPermissions() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        PackageInfo info = c.getPackageManager()
                .getPackageInfo(c.getPackageName(), PackageManager.GET_PERMISSIONS);
        assertNull(info.requestedPermissions);
    }

    @Test
    public void bigBoardWithHintDraws() throws Exception {
        prefs().edit().putInt("unlocked", 60).putInt("level", 45).commit();
        MainActivity a = open();
        shot(a, "level45");
        withText(root(a), "Hint (3)").performClick();
        ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS);
        shot(a, "hint");
        assertTrue(withText(root(a), "Hint (2)") != null);
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-night-xhdpi")
    public void smallDarkPhoneDraws() throws Exception {
        prefs().edit().putInt("unlocked", 60).putInt("level", 50).commit();
        shot(open(), "dark_small");
    }

    @Test
    @Config(qualifiers = "w320dp-h533dp-hdpi", fontScale = 2f)
    public void buttonLabelsFitWithLargeTextOnASmallPhone() {
        MainActivity a = open();
        for (String label : new String[] {"Levels", "Hint (3)", "Restart"}) {
            TextView button = (TextView) withText(root(a), label);
            assertEquals(1, button.getLineCount());
            float room = button.getWidth() - button.getPaddingLeft() - button.getPaddingRight();
            assertTrue(label, button.getLayout().getLineWidth(0) <= room);
            assertTrue(label, button.getLayout().getHeight() <= button.getHeight());
        }
    }
}
