package app.arrowaway.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Builds level N, always the same way for the same N, so no level data has to be stored or
 * downloaded.
 *
 * <p>Arrows are placed in the reverse of a winning order: each new arrow has a clear way out past
 * everything already on the board. Taking them off last-placed-first therefore always works, and
 * since a removal can only open paths, no legal move can ever make a board unwinnable.
 */
public final class Levels {
    public static final int LAST = 500;
    public static final int COLORS = 5;

    private static final int BOARDS_TRIED = 24;
    private static final int CANDIDATES = 14;

    private Levels() {}

    public static int clamp(int level) {
        return Math.max(1, Math.min(LAST, level));
    }

    public static Board create(int requested) {
        int level = clamp(requested);
        int step = Math.min(level - 1, 40);
        int width = Math.min(11, 5 + step / 4);
        int height = Math.min(16, 6 + step / 3);
        int maxLength = Math.min(9, 4 + step / 6);
        boolean[] mask = shape(level, width, height);

        Board best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int attempt = 0; attempt < BOARDS_TRIED; attempt++) {
            Builder b = new Builder(width, height, mask, maxLength,
                    new Random(level * 1_000_003L + attempt * 7_919L));
            Board board = b.build();
            double score = score(board, b.filledShare());
            if (score > bestScore) {
                bestScore = score;
                best = board;
            }
        }
        return best;
    }

    /** Prefers full boards where few arrows can leave at the start. */
    private static double score(Board board, double filled) {
        int free = 0;
        for (int i = 0; i < board.arrowCount(); i++) {
            if (board.canLeave(i)) free++;
        }
        return filled * 2.0 - (double) free / board.arrowCount();
    }

    /** Every fifth level from 10 on is cut to a shape; the rest are full rectangles. */
    private static boolean[] shape(int level, int width, int height) {
        boolean[] mask = new boolean[width * height];
        int kind = level >= 10 && level % 5 == 0 ? (level / 5) % 4 : -1;
        double cx = (width - 1) / 2.0;
        double cy = (height - 1) / 2.0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double u = (x - cx) / (width / 2.0);
                double v = (y - cy) / (height / 2.0);
                boolean in;
                switch (kind) {
                    case 0: // oval
                        in = u * u + v * v <= 1.0;
                        break;
                    case 1: // diamond
                        in = Math.abs(u) + Math.abs(v) <= 1.08;
                        break;
                    case 2: // heart
                        double hx = u * 1.18;
                        double hy = -v * 1.18 + 0.12;
                        double q = hx * hx + hy * hy - 1.0;
                        in = q * q * q - hx * hx * hy * hy * hy <= 0.02;
                        break;
                    case 3: // hourglass
                        in = Math.abs(u) <= 0.42 + 0.62 * Math.abs(v);
                        break;
                    default:
                        in = true;
                }
                mask[y * width + x] = in;
            }
        }
        return mask;
    }

    private static final class Builder {
        final int w;
        final int h;
        final boolean[] mask;
        final int maxLength;
        final Random random;
        final int[] grid;
        final List<int[]> bodies = new ArrayList<>(); // head first while building
        final List<Integer> dirs = new ArrayList<>();
        final int[] stamp;
        int stampId;

        Builder(int w, int h, boolean[] mask, int maxLength, Random random) {
            this.w = w;
            this.h = h;
            this.mask = mask;
            this.maxLength = maxLength;
            this.random = random;
            this.grid = new int[w * h];
            this.stamp = new int[w * h];
            Arrays.fill(grid, Board.EMPTY);
        }

        Board build() {
            while (placeOne()) {
                // keep going until no arrow fits
            }
            extendTails();
            List<Arrow> arrows = new ArrayList<>();
            for (int i = 0; i < bodies.size(); i++) {
                int[] headFirst = bodies.get(i);
                int n = headFirst.length;
                int[] cells = new int[n];
                for (int k = 0; k < n; k++) cells[k] = headFirst[n - 1 - k];
                arrows.add(new Arrow(i, dirs.get(i), pickColor(headFirst, arrows), cells, w));
            }
            return new Board(w, h, mask, arrows);
        }

        double filledShare() {
            int cells = 0;
            int filled = 0;
            for (int i = 0; i < mask.length; i++) {
                if (mask[i]) cells++;
                if (grid[i] != Board.EMPTY) filled++;
            }
            return (double) filled / cells;
        }

        private boolean placeOne() {
            int[] starts = new int[w * h * 4];
            int count = 0;
            for (int c = 0; c < w * h; c++) {
                if (!isOpen(c)) continue;
                for (int d = 0; d < 4; d++) {
                    int back = step(c, (d + 2) % 4);
                    if (back >= 0 && isOpen(back) && rayClear(c, d)) starts[count++] = c * 4 + d;
                }
            }
            if (count == 0) return false;
            int[] best = null;
            int bestDir = 0;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < CANDIDATES; i++) {
                int s = starts[random.nextInt(count)];
                int dir = s % 4;
                int[] body = grow(s / 4, dir);
                double score = 0.3 * body.length + 1.5 * newlyBlocked(body)
                        + 0.5 * rayLength(s / 4, dir) - 2.0 * strandedAround(body)
                        + random.nextDouble();
                if (score > bestScore) {
                    bestScore = score;
                    best = body;
                    bestDir = dir;
                }
            }
            int id = bodies.size();
            for (int c : best) grid[c] = id;
            bodies.add(best);
            dirs.add(bestDir);
            return true;
        }

        /** Walks backwards from the head through open cells, never crossing the arrow's own way out. */
        private int[] grow(int head, int dir) {
            stampId++;
            for (int c = head; c >= 0; c = step(c, dir)) stamp[c] = stampId;
            int target = 2 + random.nextInt(maxLength - 1);
            int[] body = new int[target];
            body[0] = head;
            int cur = step(head, (dir + 2) % 4);
            int heading = (dir + 2) % 4;
            body[1] = cur;
            stamp[cur] = stampId;
            int n = 2;
            while (n < target) {
                int next = -1;
                int nextDir = 0;
                double bestScore = Double.NEGATIVE_INFINITY;
                for (int d = 0; d < 4; d++) {
                    int c = step(cur, d);
                    if (c < 0 || !isOpen(c) || stamp[c] == stampId) continue;
                    double score = -openNeighbours(c) + (d == heading ? 0.6 : 0)
                            + random.nextDouble() * 2.5;
                    if (score > bestScore) {
                        bestScore = score;
                        next = c;
                        nextDir = d;
                    }
                }
                if (next < 0) break;
                cur = next;
                heading = nextDir;
                stamp[cur] = stampId;
                body[n++] = cur;
            }
            return Arrays.copyOf(body, n);
        }

        /** Fills leftover gaps by lengthening tails where that keeps the winning order intact. */
        private void extendTails() {
            boolean changed = true;
            while (changed) {
                changed = false;
                for (int i = 0; i < bodies.size(); i++) {
                    int[] body = bodies.get(i);
                    if (body.length >= maxLength + 2) continue;
                    for (int d = 0; d < 4; d++) {
                        int c = step(body[body.length - 1], d);
                        if (c < 0 || !isOpen(c) || onLaterWayOut(c, i)) continue;
                        int[] longer = Arrays.copyOf(body, body.length + 1);
                        longer[body.length] = c;
                        grid[c] = i;
                        bodies.set(i, longer);
                        changed = true;
                        break;
                    }
                }
            }
        }

        /** Arrow i itself, and those placed after it, must still get out while i is on the board. */
        private boolean onLaterWayOut(int cell, int i) {
            for (int j = i; j < bodies.size(); j++) {
                if (onWayOut(cell, j)) return true;
            }
            return false;
        }

        private boolean onWayOut(int cell, int arrow) {
            int d = dirs.get(arrow);
            for (int c = step(bodies.get(arrow)[0], d); c >= 0; c = step(c, d)) {
                if (c == cell) return true;
            }
            return false;
        }

        private int newlyBlocked(int[] body) {
            int blocked = 0;
            for (int j = 0; j < bodies.size(); j++) {
                if (!rayClear(bodies.get(j)[0], dirs.get(j))) continue;
                for (int c : body) {
                    if (onWayOut(c, j)) {
                        blocked++;
                        break;
                    }
                }
            }
            return blocked;
        }

        /** Open cells next to the body that would be left with no open neighbour. */
        private int strandedAround(int[] body) {
            stampId++;
            for (int c : body) stamp[c] = stampId;
            int stranded = 0;
            for (int b : body) {
                for (int d = 0; d < 4; d++) {
                    int c = step(b, d);
                    if (c < 0 || !isOpen(c) || stamp[c] == stampId) continue;
                    boolean alone = true;
                    for (int e = 0; e < 4; e++) {
                        int n = step(c, e);
                        if (n >= 0 && isOpen(n) && stamp[n] != stampId) alone = false;
                    }
                    if (alone) stranded++;
                }
            }
            return stranded;
        }

        private int openNeighbours(int c) {
            int n = 0;
            for (int d = 0; d < 4; d++) {
                int s = step(c, d);
                if (s >= 0 && isOpen(s) && stamp[s] != stampId) n++;
            }
            return n;
        }

        private boolean rayClear(int cell, int d) {
            for (int c = step(cell, d); c >= 0; c = step(c, d)) {
                if (grid[c] != Board.EMPTY) return false;
            }
            return true;
        }

        private int rayLength(int cell, int d) {
            int n = 0;
            for (int c = step(cell, d); c >= 0; c = step(c, d)) n++;
            return n;
        }

        private boolean isOpen(int c) {
            return mask[c] && grid[c] == Board.EMPTY;
        }

        private int step(int c, int d) {
            int x = c % w + Arrow.DX[d];
            int y = c / w + Arrow.DY[d];
            return x < 0 || y < 0 || x >= w || y >= h ? -1 : y * w + x;
        }

        /** The colour least used by the arrows it touches, so neighbours are easy to tell apart. */
        private int pickColor(int[] body, List<Arrow> placed) {
            int[] uses = new int[COLORS];
            for (int b : body) {
                for (int d = 0; d < 4; d++) {
                    int c = step(b, d);
                    if (c >= 0 && grid[c] != Board.EMPTY && grid[c] < placed.size()) {
                        uses[placed.get(grid[c]).color]++;
                    }
                }
            }
            int offset = random.nextInt(COLORS);
            int best = offset;
            for (int i = 0; i < COLORS; i++) {
                int color = (offset + i) % COLORS;
                if (uses[color] < uses[best]) best = color;
            }
            return best;
        }
    }
}
