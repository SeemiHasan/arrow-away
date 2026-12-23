package app.arrowaway;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import app.arrowaway.engine.Board;
import app.arrowaway.engine.Levels;

import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;

/** Drives the real screen the way a player would: by looking at it and touching it. */
final class Player {
    final MainActivity activity;

    Player() {
        activity = Robolectric.buildActivity(MainActivity.class).setup().visible().get();
        settle();
    }

    static SharedPreferences saved() {
        return RuntimeEnvironment.getApplication()
                .getSharedPreferences("progress", Context.MODE_PRIVATE);
    }

    /** Starts the next Player on this level, with everything up to it unlocked. */
    static void jumpTo(Levels.Mode mode, int level) {
        boolean figure = mode == Levels.Mode.FIGURE;
        String prefix = figure ? "figure_" : "";
        saved().edit().clear().putInt("levels_version", Levels.VERSION)
                .putInt("figures_mode", figure ? 1 : 0)
                .putInt(prefix + "unlocked", level).putInt(prefix + "level", level).commit();
    }

    /** Lets animations finish and waits for a level that is being built in the background. */
    void settle() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        do {
            ShadowLooper.idleMainLooper(1500, TimeUnit.MILLISECONDS);
            if (puzzle().board != null) return;
            Thread.yield();
        } while (System.nanoTime() < deadline);
        throw new AssertionError("the level never appeared");
    }

    View root() {
        return activity.findViewById(android.R.id.content);
    }

    PuzzleView puzzle() {
        FigureView figure = find(root(), FigureView.class);
        return figure.getVisibility() == View.VISIBLE ? figure : find(root(), BoardView.class);
    }

    Board board() {
        return puzzle().board;
    }

    static <T extends View> T find(View v, Class<T> type) {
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

    /** The visible view showing this text, or null. */
    TextView text(String text) {
        return text(root(), text);
    }

    private static TextView text(View v, String text) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof TextView && ((TextView) v).getText().toString().equals(text)) {
            return (TextView) v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView hit = text(g.getChildAt(i), text);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    void press(String label) {
        TextView button = text(label);
        assertNotNull("no button " + label, button);
        button.performClick();
        settle();
    }

    /** Sends one finger event at a point in the puzzle view. */
    void touch(int action, float x, float y, int flags) {
        View v = puzzle();
        int[] at = new int[2];
        v.getLocationInWindow(at);
        MotionEvent.PointerProperties p = new MotionEvent.PointerProperties();
        MotionEvent.PointerCoords c = new MotionEvent.PointerCoords();
        c.x = at[0] + x;
        c.y = at[1] + y;
        c.pressure = 1;
        long t = SystemClock.uptimeMillis();
        activity.getWindow().getDecorView().dispatchTouchEvent(MotionEvent.obtain(t, t, action, 1,
                new MotionEvent.PointerProperties[] {p}, new MotionEvent.PointerCoords[] {c},
                0, 0, 1, 1, 0, 0, 0, flags));
    }

    void tap(float x, float y, int flags) {
        touch(MotionEvent.ACTION_DOWN, x, y, flags);
        touch(MotionEvent.ACTION_UP, x, y, flags);
    }

    void drag(float x, float y, float dx, float dy) {
        touch(MotionEvent.ACTION_DOWN, x, y, 0);
        for (int i = 1; i <= 4; i++) {
            touch(MotionEvent.ACTION_MOVE, x + dx * i / 4, y + dy * i / 4, 0);
        }
        touch(MotionEvent.ACTION_UP, x + dx, y + dy, 0);
    }

    /** For every arrow that can be tapped from this angle, a point where a tap plays it. */
    private Map<Integer, float[]> inReach() {
        PuzzleView v = puzzle();
        float step = v.getResources().getDisplayMetrics().density * 9;
        Map<Integer, float[]> points = new HashMap<>();
        for (float y = step / 2; y < v.getHeight(); y += step) {
            for (float x = step / 2; x < v.getWidth(); x += step) {
                points.putIfAbsent(v.arrowAt(x, y), new float[] {x, y});
            }
        }
        return points;
    }

    private void turnFigure(int step) {
        float far = puzzle().getWidth() * 0.35f;
        boolean sideways = step % 11 < 5; // once around, then once over the top
        drag(puzzle().getWidth() / 2f, puzzle().getHeight() / 2f, sideways ? far : 0, sideways ? 0 : far);
    }

    /** A point where a tap plays this arrow, turning a figure until the arrow can be reached. */
    float[] reach(int id) {
        for (int turn = 0; turn < 22; turn++) {
            float[] at = inReach().get(id);
            if (at != null) return at;
            turnFigure(turn);
        }
        throw new AssertionError("arrow " + id + " can't be reached");
    }

    void tapArrow(int id) {
        float[] at = reach(id);
        tap(at[0], at[1], 0);
    }

    boolean isInSight(int id) {
        return inReach().containsKey(id);
    }

    /** A free arrow that can be tapped without turning the figure. */
    int freeArrowInSight() {
        Map<Integer, float[]> points = inReach();
        for (int id : freeArrows()) {
            if (points.containsKey(id)) return id;
        }
        throw new AssertionError("nothing free in sight");
    }

    int blockedArrow() {
        Board b = board();
        for (int i = 0; i < b.arrowCount(); i++) {
            if (!b.isRemoved(i) && !b.canLeave(i)) return i;
        }
        throw new AssertionError("nothing is blocked");
    }

    List<Integer> freeArrows() {
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < board().arrowCount(); i++) {
            if (board().canLeave(i)) free.add(i);
        }
        return free;
    }

    /** Clears the level by touch, in a random legal order, turning a figure when needed. */
    void clearLevel(Random random) {
        Board b = board();
        Map<Integer, float[]> points = inReach();
        int turns = 0;
        while (!b.isCleared()) {
            List<Integer> choices = new ArrayList<>();
            for (int id : freeArrows()) {
                float[] at = points.get(id);
                if (at != null && puzzle().arrowAt(at[0], at[1]) == id) choices.add(id);
            }
            if (choices.isEmpty()) {
                assertTrue("no free arrow can be reached from any side", turns < 22);
                if (turns > 0) turnFigure(turns);
                turns++;
                points = inReach();
                continue;
            }
            turns = 0;
            int before = b.remaining();
            int id = choices.get(random.nextInt(choices.size()));
            tap(points.get(id)[0], points.get(id)[1], 0);
            assertTrue("arrow " + id + " did not leave", b.isRemoved(id));
            assertEquals(before - 1, b.remaining());
        }
        settle();
    }

    Bitmap picture(View v) {
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        return b;
    }

    boolean shows(int color) {
        Bitmap b = picture(puzzle());
        int[] pixels = new int[b.getWidth() * b.getHeight()];
        b.getPixels(pixels, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        for (int p : pixels) {
            if (p == color) return true;
        }
        return false;
    }

    /** Saves the screen as a picture when SCREENSHOT_DIR is set. */
    void screenshot(String name) throws Exception {
        String dir = System.getenv("SCREENSHOT_DIR");
        if (dir == null) return;
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            picture(activity.getWindow().getDecorView())
                    .compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
