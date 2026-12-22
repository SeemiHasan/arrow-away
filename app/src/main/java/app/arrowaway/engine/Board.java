package app.arrowaway.engine;

import java.util.List;

/** The rules of the game: which arrows are left, and which of them can leave. */
public final class Board {
    public static final int EMPTY = -1;

    public final int width;
    public final int height;
    private final Arrow[] arrows;
    private final boolean[] mask;
    private final boolean[] removed;
    private final int[] grid;
    private int remaining;

    Board(int width, int height, boolean[] mask, List<Arrow> arrows) {
        this.width = width;
        this.height = height;
        this.mask = mask;
        this.arrows = arrows.toArray(new Arrow[0]);
        this.removed = new boolean[this.arrows.length];
        this.grid = new int[width * height];
        reset();
    }

    public void reset() {
        java.util.Arrays.fill(grid, EMPTY);
        java.util.Arrays.fill(removed, false);
        for (Arrow a : arrows) {
            for (int c : a.cells) grid[c] = a.id;
        }
        remaining = arrows.length;
    }

    public int arrowCount() {
        return arrows.length;
    }

    public Arrow arrow(int id) {
        return arrows[id];
    }

    public int remaining() {
        return remaining;
    }

    public boolean isRemoved(int id) {
        return removed[id];
    }

    public boolean isCleared() {
        return remaining == 0;
    }

    /** True where the level's shape has a cell. */
    public boolean inShape(int x, int y) {
        return inside(x, y) && mask[y * width + x];
    }

    public int arrowAt(int x, int y) {
        return inside(x, y) ? grid[y * width + x] : EMPTY;
    }

    /** Free cells in front of the arrow before it hits another one, or -1 if the way out is clear. */
    public int distanceToBlocker(int id) {
        Arrow a = arrows[id];
        int x = a.headX() + a.dx();
        int y = a.headY() + a.dy();
        int free = 0;
        while (inside(x, y)) {
            if (grid[y * width + x] != EMPTY) return free;
            free++;
            x += a.dx();
            y += a.dy();
        }
        return -1;
    }

    public boolean canLeave(int id) {
        return !removed[id] && distanceToBlocker(id) < 0;
    }

    /** Takes the arrow off the board if its way out is clear. */
    public boolean remove(int id) {
        if (!canLeave(id)) return false;
        for (int c : arrows[id].cells) grid[c] = EMPTY;
        removed[id] = true;
        remaining--;
        return true;
    }

    /** An arrow that can leave now, or EMPTY when the board is clear. */
    public int findFree() {
        for (int i = arrows.length - 1; i >= 0; i--) {
            if (canLeave(i)) return i;
        }
        return EMPTY;
    }

    /** The removed arrows as one '0' or '1' per arrow. */
    public String saveState() {
        StringBuilder sb = new StringBuilder(arrows.length);
        for (boolean r : removed) sb.append(r ? '1' : '0');
        return sb.toString();
    }

    /**
     * Restores saveState() output. The text is untrusted: a wrong size or character is ignored
     * whole, and only moves the rules allow are replayed.
     */
    public void restoreState(String state) {
        reset();
        if (state == null || state.length() != arrows.length) return;
        for (int i = 0; i < state.length(); i++) {
            char c = state.charAt(i);
            if (c != '0' && c != '1') return;
        }
        boolean moved = true;
        while (moved) {
            moved = false;
            for (int i = 0; i < arrows.length; i++) {
                if (state.charAt(i) == '1' && remove(i)) moved = true;
            }
        }
    }

    private boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }
}
