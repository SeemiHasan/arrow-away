package app.arrowaway.engine;

/**
 * The cells arrows lie on, how they connect, and the straight way out from each one. Directions are
 * numbered 0 to 5 in opposite pairs, d and d ^ 1; see DX, DY and DZ.
 */
public abstract class Shape {
    static final int[] DX = {0, 0, 1, -1, 0, 0};
    static final int[] DY = {-1, 1, 0, 0, 0, 0};
    static final int[] DZ = {0, 0, 0, 0, 1, -1};

    public final int cells;
    final int directions;
    private final int[] next;
    private final int[][] waysOut;

    Shape(int cells, int directions) {
        this.cells = cells;
        this.directions = directions;
        this.next = new int[cells * directions];
        this.waysOut = new int[cells * directions][];
    }

    /** Works out all connections once. Subclasses call this when they are ready to answer. */
    final void connect() {
        for (int c = 0; c < cells; c++) {
            for (int d = 0; d < directions; d++) {
                next[c * directions + d] = findNext(c, d);
                waysOut[c * directions + d] = findWayOut(c, d);
            }
        }
    }

    public static int dx(int d) {
        return DX[d];
    }

    public static int dy(int d) {
        return DY[d];
    }

    public static int dz(int d) {
        return DZ[d];
    }

    abstract int findNext(int c, int d);

    abstract int[] findWayOut(int c, int d);

    /** The neighbouring cell on that side, or -1. On a solid it may lie around an edge. */
    public final int step(int c, int d) {
        return next[c * directions + d];
    }

    /**
     * What an arrow leaving this cell passes over, nearest first, each packed as a cell and its
     * distance. Null if arrows can't leave this way at all.
     */
    final int[] wayOut(int c, int d) {
        return waysOut[c * directions + d];
    }

    static int pack(int cell, int distance) {
        return distance << 16 | cell;
    }

    static int cellOf(int packed) {
        return packed & 0xFFFF;
    }

    static int distanceOf(int packed) {
        return packed >>> 16;
    }

    static int[] trim(int[] list, int n) {
        return java.util.Arrays.copyOf(list, n);
    }
}
