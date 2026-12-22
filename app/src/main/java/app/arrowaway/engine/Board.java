package app.arrowaway.engine;

import java.util.List;

/** The rules of the game: which arrows are left, and which of them can leave. */
public final class Board {
    public static final int EMPTY = -1;

    public final Shape shape;
    private final Arrow[] arrows;
    private final boolean[] removed;
    private final int[] grid;
    private int remaining;

    Board(Shape shape, List<Arrow> arrows) {
        this.shape = shape;
        this.arrows = arrows.toArray(new Arrow[0]);
        this.removed = new boolean[this.arrows.length];
        this.grid = new int[shape.cells];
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

    /** True where the puzzle's shape has a cell. */
    public boolean inShape(int x, int y, int z) {
        int c = shape.cell(x, y, z);
        return c >= 0 && shape.mask[c];
    }

    public int arrowAt(int x, int y, int z) {
        int c = shape.cell(x, y, z);
        return c >= 0 ? grid[c] : EMPTY;
    }

    /** Free cells in front of the arrow before it hits another one, or -1 if the way out is clear. */
    public int distanceToBlocker(int id) {
        Arrow a = arrows[id];
        int free = 0;
        int c = shape.step(a.cells[a.cells.length - 1], a.dir);
        while (c >= 0) {
            if (grid[c] != EMPTY) return free;
            free++;
            c = shape.step(c, a.dir);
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

    /** Swaps in an arrow that covers the same cells. For building boards only. */
    void replace(Arrow arrow) {
        arrows[arrow.id] = arrow;
    }

    int freeCount() {
        int free = 0;
        for (int i = 0; i < arrows.length; i++) {
            if (canLeave(i)) free++;
        }
        return free;
    }

    /**
     * How many rounds it takes to clear a fresh board when every free arrow leaves in each round:
     * the length of the longest chain of arrows waiting for each other. -1 if it can't be cleared.
     */
    int longestChain() {
        reset();
        int rounds = 0;
        boolean[] free = new boolean[arrows.length];
        while (!isCleared()) {
            int before = remaining;
            for (int i = 0; i < arrows.length; i++) free[i] = canLeave(i);
            for (int i = 0; i < arrows.length; i++) {
                if (free[i]) remove(i);
            }
            if (remaining == before) {
                rounds = -1;
                break;
            }
            rounds++;
        }
        reset();
        return rounds;
    }
}
