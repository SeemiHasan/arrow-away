package app.arrowaway.engine;

/** An arrow lying on a shape. Its cells run from tail to head. */
public final class Arrow {
    public final int id;
    public final int color;
    /** The direction the head points in. */
    public final int dir;
    final int[] cells;
    private final Shape shape;

    Arrow(int id, int dir, int color, int[] cells, Shape shape) {
        this.id = id;
        this.dir = dir;
        this.color = color;
        this.cells = cells;
        this.shape = shape;
    }

    public int length() {
        return cells.length;
    }

    public int cell(int i) {
        return cells[i];
    }

    int head() {
        return cells[cells.length - 1];
    }

    /** The side of cell i that the arrow leaves by on its way to the head. */
    public int exit(int i) {
        return i == cells.length - 1 ? dir : side(cells[i], cells[i + 1]);
    }

    /** The side of cell i that the arrow comes in by, or -1 at the tail. */
    public int entry(int i) {
        return i == 0 ? -1 : side(cells[i], cells[i - 1]);
    }

    private int side(int from, int to) {
        for (int d = 0; d < shape.directions; d++) {
            if (shape.step(from, d) == to) return d;
        }
        throw new IllegalStateException("cells don't touch");
    }

    /**
     * The same arrow with its head at the other end, or null if it could then never leave: it would
     * run into itself or into the shape.
     */
    Arrow turned() {
        int n = cells.length;
        int[] reversed = new int[n];
        for (int i = 0; i < n; i++) reversed[i] = cells[n - 1 - i];
        int d = side(cells[0], cells[1]) ^ 1;
        int[] way = shape.wayOut(cells[0], d);
        if (way == null) return null;
        for (int over : way) {
            for (int own : cells) {
                if (own == Shape.cellOf(over)) return null;
            }
        }
        return new Arrow(id, d, color, reversed, shape);
    }
}
