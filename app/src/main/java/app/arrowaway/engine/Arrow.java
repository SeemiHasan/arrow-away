package app.arrowaway.engine;

/** An arrow in the grid. Cells run from tail to head; the head points along (dx, dy, dz). */
public final class Arrow {
    /** Directions come in opposite pairs: d and d ^ 1. The first four stay in a flat board. */
    static final int[] DX = {0, 0, 1, -1, 0, 0};
    static final int[] DY = {-1, 1, 0, 0, 0, 0};
    static final int[] DZ = {0, 0, 0, 0, 1, -1};

    public final int id;
    public final int color;
    final int dir;
    final int[] cells;
    private final Shape shape;

    Arrow(int id, int dir, int color, int[] cells, Shape shape) {
        this.id = id;
        this.dir = dir;
        this.color = color;
        this.cells = cells;
        this.shape = shape;
    }

    /** The same arrow with its head at the other end, or null if it would then run into itself. */
    Arrow turned() {
        int n = cells.length;
        int[] reversed = new int[n];
        for (int i = 0; i < n; i++) reversed[i] = cells[n - 1 - i];
        int d = 0;
        while (shape.step(cells[1], d) != cells[0]) d++;
        for (int c = shape.step(cells[0], d); c >= 0; c = shape.step(c, d)) {
            for (int own : cells) {
                if (own == c) return null;
            }
        }
        return new Arrow(id, d, color, reversed, shape);
    }

    public int length() {
        return cells.length;
    }

    public int x(int i) {
        return shape.x(cells[i]);
    }

    public int y(int i) {
        return shape.y(cells[i]);
    }

    public int z(int i) {
        return shape.z(cells[i]);
    }

    public int headX() {
        return x(cells.length - 1);
    }

    public int headY() {
        return y(cells.length - 1);
    }

    public int headZ() {
        return z(cells.length - 1);
    }

    public int dx() {
        return DX[dir];
    }

    public int dy() {
        return DY[dir];
    }

    public int dz() {
        return DZ[dir];
    }
}
