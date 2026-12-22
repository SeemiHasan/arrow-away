package app.arrowaway;

import android.content.Context;
import android.content.SharedPreferences;

import app.arrowaway.engine.Levels;

/**
 * The player's progress, in the app's private storage. Every value is treated as untrusted when
 * read back: wrong types fall back to defaults and numbers are clamped to their range.
 */
final class Progress {
    static final int MAX_HEARTS = 3;
    static final int MAX_HINTS = 3;

    private static final String KEY_UNLOCKED = "unlocked";
    private static final String KEY_LEVEL = "level";
    private static final String KEY_HEARTS = "hearts";
    private static final String KEY_HINTS = "hints";
    private static final String KEY_BOARD = "board";

    private final SharedPreferences prefs;

    int unlocked;
    int level;
    int hearts;
    int hints;
    String board;

    Progress(Context context) {
        prefs = context.getSharedPreferences("progress", Context.MODE_PRIVATE);
        unlocked = readInt(KEY_UNLOCKED, 1, 1, Levels.LAST);
        level = readInt(KEY_LEVEL, 1, 1, unlocked);
        hearts = readInt(KEY_HEARTS, MAX_HEARTS, 0, MAX_HEARTS);
        hints = readInt(KEY_HINTS, MAX_HINTS, 0, MAX_HINTS);
        board = readString(KEY_BOARD);
    }

    void startLevel(int newLevel) {
        level = Math.max(1, Math.min(unlocked, newLevel));
        hearts = MAX_HEARTS;
        hints = MAX_HINTS;
        board = "";
        save();
    }

    void unlockNext() {
        unlocked = Math.max(unlocked, Levels.clamp(level + 1));
        save();
    }

    void save() {
        prefs.edit()
                .putInt(KEY_UNLOCKED, unlocked)
                .putInt(KEY_LEVEL, level)
                .putInt(KEY_HEARTS, hearts)
                .putInt(KEY_HINTS, hints)
                .putString(KEY_BOARD, board)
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
