package app.arrowaway;

import android.content.Context;
import android.content.SharedPreferences;

import app.arrowaway.engine.Levels;

/**
 * The player's progress in both modes, in the app's private storage. Every value is treated as
 * untrusted when read back: wrong types fall back to defaults and numbers are clamped to range.
 */
final class Progress {
    static final int MAX_HEARTS = 3;
    static final int MAX_HINTS = 3;

    private static final String KEY_FIGURES = "figures_mode";
    private static final String KEY_VERSION = "levels_version";
    private static final String KEY_UNLOCKED = "unlocked";
    private static final String KEY_LEVEL = "level";
    private static final String KEY_HEARTS = "hearts";
    private static final String KEY_HINTS = "hints";
    private static final String KEY_BOARD = "board";

    private final SharedPreferences prefs;

    Levels.Mode mode;
    int unlocked;
    int level;
    int hearts;
    int hints;
    String board;

    Progress(Context context) {
        prefs = context.getSharedPreferences("progress", Context.MODE_PRIVATE);
        if (readInt(KEY_VERSION, 1, 1, Levels.VERSION) != Levels.VERSION) {
            // The levels changed, so half-played boards no longer fit. Unlocked levels stay.
            prefs.edit()
                    .remove(KEY_BOARD).remove(KEY_HEARTS).remove(KEY_HINTS)
                    .putInt(KEY_VERSION, Levels.VERSION)
                    .apply();
        }
        read(readInt(KEY_FIGURES, 0, 0, 1) == 1 ? Levels.Mode.FIGURE : Levels.Mode.FLAT);
    }

    void switchTo(Levels.Mode newMode) {
        read(newMode);
        prefs.edit().putInt(KEY_FIGURES, newMode == Levels.Mode.FIGURE ? 1 : 0).apply();
    }

    private void read(Levels.Mode newMode) {
        mode = newMode;
        unlocked = readInt(key(KEY_UNLOCKED), 1, 1, mode.last);
        level = readInt(key(KEY_LEVEL), 1, 1, unlocked);
        hearts = readInt(key(KEY_HEARTS), MAX_HEARTS, 0, MAX_HEARTS);
        hints = readInt(key(KEY_HINTS), MAX_HINTS, 0, MAX_HINTS);
        board = readString(key(KEY_BOARD));
    }

    /** The flat mode keeps the names it had before there were two modes. */
    private String key(String name) {
        return mode == Levels.Mode.FIGURE ? "figure_" + name : name;
    }

    void startLevel(int newLevel) {
        level = Math.max(1, Math.min(unlocked, newLevel));
        hearts = MAX_HEARTS;
        hints = MAX_HINTS;
        board = "";
        save();
    }

    void unlockNext() {
        unlocked = Math.max(unlocked, mode.clamp(level + 1));
        save();
    }

    void save() {
        prefs.edit()
                .putInt(key(KEY_UNLOCKED), unlocked)
                .putInt(key(KEY_LEVEL), level)
                .putInt(key(KEY_HEARTS), hearts)
                .putInt(key(KEY_HINTS), hints)
                .putString(key(KEY_BOARD), board)
                .apply();
    }

    private int readInt(String key, int fallback, int min, int max) {
        try {
            return Math.max(min, Math.min(max, prefs.getInt(key, fallback)));
        } catch (ClassCastException e) {
            return fallback;
        }
    }

    private String readString(String key) {
        try {
            return prefs.getString(key, "");
        } catch (ClassCastException e) {
            return "";
        }
    }
}
