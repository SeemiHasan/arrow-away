package app.arrowaway.engine;

/** A flat board, possibly cut to an outline. Cells outside the outline exist but hold no arrows. */
public final class FlatShape extends Shape {
    interface Outline {
        /** u and v run from -1 to 1 across the board; v points down. */
        boolean contains(double u, double v);
    }

    static final Outline FULL = (u, v) -> true;

    public final int width;
    public final int height;
    private final boolean[] inside;

    FlatShape(int width, int height, Outline outline) {
        super(width * height, 4);
        this.width = width;
        this.height = height;
        this.inside = new boolean[cells];
        for (int c = 0; c < cells; c++) {
            inside[c] = outline.contains(
                    (2.0 * x(c) + 1 - width) / width, (2.0 * y(c) + 1 - height) / height);
        }
        connect();
    }

    public int x(int c) {
        return c % width;
    }

    public int y(int c) {
        return c / width;
    }

    /** The cell's index, or -1 off the board. */
    public int cell(int x, int y) {
        return x < 0 || y < 0 || x >= width || y >= height ? -1 : y * width + x;
    }

    public boolean inOutline(int c) {
        return inside[c];
    }

    @Override
    int findNext(int c, int d) {
        int n = cell(x(c) + DX[d], y(c) + DY[d]);
        return n >= 0 && inside[n] ? n : -1;
    }

    @Override
    int[] findWayOut(int c, int d) {
        int[] way = new int[Math.max(width, height)];
        int n = 0;
        for (int k = 1; ; k++) {
            int over = cell(x(c) + k * DX[d], y(c) + k * DY[d]);
            if (over < 0) return trim(way, n);
            way[n++] = pack(over, k);
        }
    }
}
