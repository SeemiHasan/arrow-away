package app.arrowaway.engine;

import java.util.Arrays;

/**
 * The outside of a solid made of unit blocks. Each cell is one outer face of one block. Arrows bend
 * around the edges from face to face, but always leave in a straight line along the face their head
 * is on, out into the air.
 */
public final class SolidShape extends Shape {
    interface Blocks {
        boolean contains(int x, int y, int z);
    }

    public final int width;
    public final int height;
    public final int depth;
    private final int[] block; // which block each cell belongs to
    private final int[] normal; // the direction each cell faces
    private final int[] cellAt; // block * 6 + direction -> cell, or -1
    private final boolean[] solid;

    static SolidShape of(int width, int height, int depth, Blocks blocks) {
        boolean[] solid = new boolean[width * height * depth];
        for (int b = 0; b < solid.length; b++) {
            solid[b] = blocks.contains(b % width, b / width % height, b / (width * height));
        }
        int faces = 0;
        for (int b = 0; b < solid.length; b++) {
            for (int d = 0; d < 6; d++) {
                if (solid[b] && !filled(solid, width, height, depth, b, d)) faces++;
            }
        }
        return new SolidShape(width, height, depth, solid, faces);
    }

    private SolidShape(int width, int height, int depth, boolean[] solid, int faces) {
        super(faces, 6);
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.solid = solid;
        this.block = new int[faces];
        this.normal = new int[faces];
        this.cellAt = new int[solid.length * 6];
        Arrays.fill(cellAt, -1);
        int c = 0;
        for (int b = 0; b < solid.length; b++) {
            for (int d = 0; d < 6; d++) {
                if (!solid[b] || filled(solid, width, height, depth, b, d)) continue;
                block[c] = b;
                normal[c] = d;
                cellAt[b * 6 + d] = c++;
            }
        }
        connect();
    }

    private static boolean filled(boolean[] solid, int w, int h, int depth, int b, int d) {
        int x = b % w + DX[d];
        int y = b / w % h + DY[d];
        int z = b / (w * h) + DZ[d];
        return x >= 0 && y >= 0 && z >= 0 && x < w && y < h && z < depth
                && solid[(z * h + y) * w + x];
    }

    public int x(int c) {
        return block[c] % width;
    }

    public int y(int c) {
        return block[c] / width % height;
    }

    public int z(int c) {
        return block[c] / (width * height);
    }

    /** The direction the cell faces. */
    public int normal(int c) {
        return normal[c];
    }

    /** The cell of the block at this place that faces this way, or -1. */
    public int cellAt(int x, int y, int z, int facing) {
        return cellAt[((z * height + y) * width + x) * 6 + facing];
    }

    /** True if the neighbour on that side lies in the same plane, so there is no edge between. */
    public boolean flatTowards(int c, int d) {
        int n = step(c, d);
        return n >= 0 && normal[n] == normal[c] && block[n] != block[c];
    }

    private boolean isSolid(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < width && y < height && z < depth
                && solid[(z * height + y) * width + x];
    }

    @Override
    int findNext(int c, int d) {
        int n = normal[c];
        if (d == n || d == (n ^ 1)) return -1;
        int x = x(c) + DX[d];
        int y = y(c) + DY[d];
        int z = z(c) + DZ[d];
        if (isSolid(x + DX[n], y + DY[n], z + DZ[n])) {
            // A wall rises here: carry on up it.
            return cellAt(x + DX[n], y + DY[n], z + DZ[n], d ^ 1);
        }
        if (isSolid(x, y, z)) return cellAt(x, y, z, n);
        // The block ends here: carry on around its edge.
        return cellAt(x(c), y(c), z(c), d);
    }

    @Override
    int[] findWayOut(int c, int d) {
        int n = normal[c];
        if (d == n || d == (n ^ 1)) return null;
        int longest = Math.max(width, Math.max(height, depth));
        int[] way = new int[longest];
        int count = 0;
        for (int k = 1; k <= longest; k++) {
            int x = x(c) + k * DX[d];
            int y = y(c) + k * DY[d];
            int z = z(c) + k * DZ[d];
            if (isSolid(x + DX[n], y + DY[n], z + DZ[n])) return null; // straight into a wall
            if (isSolid(x, y, z)) way[count++] = pack(cellAt(x, y, z, n), k);
        }
        return trim(way, count);
    }
}
