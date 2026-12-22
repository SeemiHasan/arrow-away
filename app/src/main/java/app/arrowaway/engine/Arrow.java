package app.arrowaway.engine;

/** An arrow lying on the grid. Cells run from tail to head; the head points along (dx, dy). */
public final class Arrow {
    public static final int[] DX = {0, 1, 0, -1};
    public static final int[] DY = {-1, 0, 1, 0};

    public final int id;
    public final int dir;
    public final int color;
    final int[] cells;
    final int width;

    Arrow(int id, int dir, int color, int[] cells, int width) {
        this.id = id;
        this.dir = dir;
        this.color = color;
        this.cells = cells;
        this.width = width;
    }

    public int length() {
        return cells.length;
    }

    public int x(int i) {
        return cells[i] % width;
    }

    public int y(int i) {
        return cells[i] / width;
    }

    public int headX() {
        return x(cells.length - 1);
    }

    public int headY() {
        return y(cells.length - 1);
    }

    public int dx() {
        return DX[dir];
    }

    public int dy() {
        return DY[dir];
    }
}
