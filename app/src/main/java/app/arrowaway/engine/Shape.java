package app.arrowaway.engine;

/** The cells a puzzle is made of, inside a width x height x depth box. Flat boards have depth 1. */
public final class Shape {
    interface Test {
        /** u, v and w run from -1 to 1 across the box; y points down. */
        boolean contains(double u, double v, double w);
    }

    static final Test FULL = (u, v, w) -> true;

    public final int width;
    public final int height;
    public final int depth;
    final int cells;
    final boolean[] mask;

    Shape(int width, int height, int depth, Test test) {
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.cells = width * height * depth;
        this.mask = new boolean[cells];
        for (int c = 0; c < cells; c++) {
            mask[c] = test.contains(across(x(c), width), across(y(c), height), across(z(c), depth));
        }
    }

    private static double across(int i, int size) {
        return (2.0 * i + 1 - size) / size;
    }

    int directions() {
        return depth == 1 ? 4 : 6;
    }

    int x(int c) {
        return c % width;
    }

    int y(int c) {
        return c / width % height;
    }

    int z(int c) {
        return c / (width * height);
    }

    /** The cell's index, or -1 outside the box. */
    int cell(int x, int y, int z) {
        return x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= depth
                ? -1 : (z * height + y) * width + x;
    }

    /** The next cell in a direction, or -1 past the edge of the box. */
    int step(int c, int d) {
        return cell(x(c) + Arrow.DX[d], y(c) + Arrow.DY[d], z(c) + Arrow.DZ[d]);
    }
}
