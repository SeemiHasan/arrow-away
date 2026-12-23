package app.arrowaway.engine;

/**
 * The solids of the 3D mode, in the order they come up. Each is a few boxes on a small grid, given
 * as x, y, z, width, height, depth with y pointing down, and is blown up to make bigger levels.
 */
public enum Figure {
    CUBE(new int[][] {{0, 0, 0, 1, 1, 1}}),
    TOWER(new int[][] {{0, 0, 0, 1, 2, 1}}),
    STEPS(new int[][] {{0, 0, 0, 1, 1, 2}, {0, 1, 0, 2, 1, 2}}),
    CROSS(new int[][] {{1, 0, 0, 1, 3, 1}, {0, 1, 0, 3, 1, 1}}),
    FRAME(new int[][] {{0, 0, 0, 4, 1, 1}, {0, 3, 0, 4, 1, 1}, {0, 0, 0, 1, 4, 1}, {3, 0, 0, 1, 4, 1}}),
    PYRAMID(new int[][] {{2, 0, 2, 1, 1, 1}, {1, 1, 1, 3, 1, 3}, {0, 2, 0, 5, 1, 5}}),
    HEART(new int[][] {{1, 0, 0, 2, 1, 2}, {4, 0, 0, 2, 1, 2}, {0, 1, 0, 7, 2, 2}, {1, 3, 0, 5, 1, 2},
            {2, 4, 0, 3, 1, 2}, {3, 5, 0, 1, 1, 2}}),
    HOUSE(new int[][] {{1, 2, 1, 4, 3, 3}, {0, 1, 0, 6, 1, 5}, {1, 0, 1, 4, 1, 3}}),
    ARCH(new int[][] {{0, 0, 0, 5, 2, 2}, {0, 2, 0, 1, 3, 2}, {4, 2, 0, 1, 3, 2}}),
    DOG(new int[][] {{0, 1, 0, 3, 3, 3}, {0, 0, 0, 1, 1, 1}, {0, 0, 2, 1, 1, 1}, {2, 3, 0, 4, 2, 3},
            {2, 5, 0, 1, 2, 1}, {2, 5, 2, 1, 2, 1}, {5, 5, 0, 1, 2, 1}, {5, 5, 2, 1, 2, 1},
            {6, 2, 1, 1, 2, 1}}),
    CASTLE(new int[][] {{0, 2, 0, 6, 3, 6}, {0, 0, 0, 2, 2, 2}, {4, 0, 0, 2, 2, 2}, {0, 0, 4, 2, 2, 2},
            {4, 0, 4, 2, 2, 2}}),
    ROBOT(new int[][] {{1, 0, 0, 3, 2, 2}, {0, 2, 0, 5, 3, 2}, {1, 5, 0, 1, 2, 2}, {3, 5, 0, 1, 2, 2}});

    private final int[][] boxes;

    Figure(int[][] boxes) {
        this.boxes = boxes;
    }

    private SolidShape at(int scale) {
        int[] size = new int[3];
        for (int[] b : boxes) {
            for (int i = 0; i < 3; i++) size[i] = Math.max(size[i], b[i] + b[i + 3]);
        }
        return SolidShape.of(size[0] * scale, size[1] * scale, size[2] * scale, (x, y, z) -> {
            for (int[] b : boxes) {
                if (within(x / scale, b, 0) && within(y / scale, b, 1) && within(z / scale, b, 2)) {
                    return true;
                }
            }
            return false;
        });
    }

    private static boolean within(int at, int[] box, int axis) {
        return at >= box[axis] && at < box[axis] + box[axis + 3];
    }

    /** The scale whose outside comes closest to this many cells. */
    SolidShape withAbout(int cells) {
        SolidShape best = at(1);
        for (int scale = 2; ; scale++) {
            SolidShape bigger = at(scale);
            if (Math.abs(bigger.cells - cells) > Math.abs(best.cells - cells)) return best;
            best = bigger;
        }
    }
}
