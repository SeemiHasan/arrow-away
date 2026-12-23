package app.arrowaway.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Fills a shape with arrows that can always be cleared.
 *
 * <p>Arrows are placed in the reverse of a winning order: each new arrow has a clear way out past
 * everything already placed. Taking them off last-placed-first therefore always works, and since a
 * removal can only open paths, no legal move can ever make a board unwinnable.
 *
 * <p>To make a board hard, new arrows are put where they block the ones that could still leave. The
 * best of several boards is then tightened: arrows are turned end to end wherever that leaves fewer
 * free moves or longer chains, and only while the whole board can still be cleared.
 */
final class LevelBuilder {
    static final int COLORS = 5;

    private static final int BOARDS_TRIED = 8;
    private static final int CANDIDATES = 24;
    private static final int TIGHTENING_PASSES = 4;

    private final Shape shape;
    private final int directions;
    private final int longest;
    private final Random random;
    private final int[] grid;
    private final List<int[]> bodies = new ArrayList<>(); // head first
    private final List<Integer> dirs = new ArrayList<>();
    private final List<Boolean> free = new ArrayList<>();
    private final List<List<Integer>> waysOut; // for each cell, the arrows that leave through it
    private final int[] stamp;
    private int stampId;

    private LevelBuilder(Shape shape, int longest, Random random) {
        this.shape = shape;
        this.directions = shape.directions;
        this.longest = longest;
        this.random = random;
        this.grid = new int[shape.cells];
        this.stamp = new int[shape.cells];
        this.waysOut = new ArrayList<>(shape.cells);
        for (int c = 0; c < shape.cells; c++) waysOut.add(new ArrayList<>());
        Arrays.fill(grid, Board.EMPTY);
    }

    static Board build(Shape shape, int longest, long seed) {
        Board best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int attempt = 0; attempt < BOARDS_TRIED; attempt++) {
            LevelBuilder b = new LevelBuilder(shape, longest, new Random(seed + attempt * 7_919L));
            Board board = b.fill();
            double score = b.score(board);
            if (score > bestScore) {
                bestScore = score;
                best = board;
            }
        }
        tighten(best);
        return best;
    }

    private static void tighten(Board board) {
        double current = hardness(board);
        for (int pass = 0; pass < TIGHTENING_PASSES; pass++) {
            boolean changed = false;
            for (int i = 0; i < board.arrowCount(); i++) {
                Arrow original = board.arrow(i);
                Arrow turned = original.turned();
                if (turned == null) continue;
                board.replace(turned);
                double hardness = hardness(board);
                if (hardness > current) {
                    current = hardness;
                    changed = true;
                } else {
                    board.replace(original);
                }
            }
            if (!changed) return;
        }
    }

    /** Longer chains and fewer free arrows are harder. A board that can't be cleared is worthless. */
    private static double hardness(Board board) {
        int chain = board.longestChain();
        return chain < 0 ? Double.NEGATIVE_INFINITY : chain - 1.5 * board.freeCount();
    }

    private double score(Board board) {
        int cells = 0;
        int filled = 0;
        for (int c = 0; c < shape.cells; c++) {
            if (usable(c)) cells++;
            if (grid[c] != Board.EMPTY) filled++;
        }
        double n = board.arrowCount();
        return 3.0 * filled / cells + 2.0 * board.longestChain() / n - 2.0 * board.freeCount() / n;
    }

    private Board fill() {
        while (placeOne()) {
            // keep going until no arrow fits
        }
        extendTails();
        List<Arrow> arrows = new ArrayList<>();
        for (int i = 0; i < bodies.size(); i++) {
            int[] body = bodies.get(i);
            int[] cells = new int[body.length];
            for (int k = 0; k < cells.length; k++) cells[k] = body[cells.length - 1 - k];
            arrows.add(new Arrow(i, dirs.get(i), pickColor(body, arrows), cells, shape));
        }
        return new Board(shape, arrows);
    }

    private boolean placeOne() {
        int[] starts = new int[shape.cells * directions];
        int count = 0;
        for (int c = 0; c < shape.cells; c++) {
            if (!isOpen(c)) continue;
            for (int d = 0; d < directions; d++) {
                int back = shape.step(c, d ^ 1);
                if (back >= 0 && isOpen(back) && wayOutIsClear(c, d)) {
                    starts[count++] = c * directions + d;
                }
            }
        }
        if (count == 0) return false;
        int[] best = null;
        int bestDir = 0;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < CANDIDATES; i++) {
            int start = starts[random.nextInt(count)];
            int dir = start % directions;
            int[] body = grow(start / directions, dir);
            double score = 0.3 * body.length + 3.0 * newlyBlocked(body)
                    + 0.4 * shape.wayOut(body[0], dir).length - 2.0 * strandedAround(body)
                    + meanInset(body)
                    + random.nextDouble();
            if (score > bestScore) {
                bestScore = score;
                best = body;
                bestDir = dir;
            }
        }
        int id = bodies.size();
        for (int c : best) {
            grid[c] = id;
            for (int other : waysOut.get(c)) free.set(other, false);
        }
        for (int over : shape.wayOut(best[0], bestDir)) waysOut.get(Shape.cellOf(over)).add(id);
        bodies.add(best);
        dirs.add(bestDir);
        free.add(true);
        return true;
    }

    /** Walks backwards from the head through open cells, never crossing the arrow's own way out. */
    private int[] grow(int head, int dir) {
        stampId++;
        stamp[head] = stampId;
        for (int over : shape.wayOut(head, dir)) stamp[Shape.cellOf(over)] = stampId;
        int target = 2 + random.nextInt(longest - 1);
        int[] body = new int[target];
        int current = shape.step(head, dir ^ 1);
        int heading = headingAfter(head, current);
        body[0] = head;
        body[1] = current;
        stamp[current] = stampId;
        int n = 2;
        while (n < target) {
            int next = -1;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (int d = 0; d < directions; d++) {
                int c = shape.step(current, d);
                if (c < 0 || !isOpen(c) || stamp[c] == stampId) continue;
                double score = -openNeighbours(c) + (d == heading ? 0.6 : 0)
                        + random.nextDouble() * 2.5;
                if (score > bestScore) {
                    bestScore = score;
                    next = c;
                }
            }
            if (next < 0) break;
            heading = headingAfter(current, next);
            current = next;
            stamp[current] = stampId;
            body[n++] = current;
        }
        return Arrays.copyOf(body, n);
    }

    /** Which way is straight on after stepping between two cells, even around an edge. */
    private int headingAfter(int from, int to) {
        for (int d = 0; d < directions; d++) {
            if (shape.step(to, d) == from) return d ^ 1;
        }
        return 0;
    }

    /** Fills leftover gaps by lengthening tails where that keeps the winning order intact. */
    private void extendTails() {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < bodies.size(); i++) {
                int[] body = bodies.get(i);
                if (body.length >= longest + 2) continue;
                for (int d = 0; d < directions; d++) {
                    int c = shape.step(body[body.length - 1], d);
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
        List<Integer> through = waysOut.get(cell);
        return !through.isEmpty() && through.get(through.size() - 1) >= i;
    }

    /** Arrows that could leave until this body was put in their way. */
    private int newlyBlocked(int[] body) {
        List<Integer> hit = new ArrayList<>();
        for (int c : body) {
            for (int other : waysOut.get(c)) {
                if (free.get(other) && !hit.contains(other)) hit.add(other);
            }
        }
        return hit.size();
    }

    /** Open cells next to the body that would be left with no open neighbour. */
    private int strandedAround(int[] body) {
        stampId++;
        for (int c : body) stamp[c] = stampId;
        int stranded = 0;
        for (int b : body) {
            for (int d = 0; d < directions; d++) {
                int c = shape.step(b, d);
                if (c >= 0 && isOpen(c) && stamp[c] != stampId && openNeighbours(c) == 0) stranded++;
            }
        }
        return stranded;
    }

    private int openNeighbours(int c) {
        int n = 0;
        for (int d = 0; d < directions; d++) {
            int s = shape.step(c, d);
            if (s >= 0 && isOpen(s) && stamp[s] != stampId) n++;
        }
        return n;
    }

    private boolean wayOutIsClear(int cell, int d) {
        int[] way = shape.wayOut(cell, d);
        if (way == null) return false;
        for (int over : way) {
            if (grid[Shape.cellOf(over)] != Board.EMPTY) return false;
        }
        return true;
    }

    /** How far inside its board or face the body lies. Inner cells must be filled first. */
    private double meanInset(int[] body) {
        int total = 0;
        for (int c : body) {
            int inset = Integer.MAX_VALUE;
            for (int d = 0; d < directions; d++) {
                int[] way = shape.wayOut(c, d);
                if (way != null) inset = Math.min(inset, way.length);
            }
            total += inset == Integer.MAX_VALUE ? 0 : inset;
        }
        return (double) total / body.length;
    }

    private boolean isOpen(int c) {
        return usable(c) && grid[c] == Board.EMPTY;
    }

    private boolean usable(int c) {
        return !(shape instanceof FlatShape) || ((FlatShape) shape).inOutline(c);
    }

    /** The colour least used by the arrows it touches, so neighbours are easy to tell apart. */
    private int pickColor(int[] body, List<Arrow> placed) {
        int[] uses = new int[COLORS];
        for (int b : body) {
            for (int d = 0; d < directions; d++) {
                int c = shape.step(b, d);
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
