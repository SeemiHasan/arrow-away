package app.arrowaway.engine;

/**
 * The list of levels in each mode. Level N is always built the same way, so no level data has to be
 * stored or downloaded.
 */
public final class Levels {
    public enum Mode {
        FLAT(500),
        FIGURE(200);

        public final int last;

        Mode(int last) {
            this.last = last;
        }

        public int clamp(int level) {
            return Math.max(1, Math.min(last, level));
        }
    }

    /** The 3D figures, in the order they come up. */
    public enum Figure {
        CUBE(3, Shape.FULL),
        PYRAMID(5, (u, v, w) -> Math.max(Math.abs(u), Math.abs(w)) <= (v + 1) / 2 + 0.12),
        BALL(5, (u, v, w) -> u * u + v * v + w * w <= 1.05),
        CROSS(5, (u, v, w) -> (Math.abs(u) < 0.42 ? 1 : 0) + (Math.abs(v) < 0.42 ? 1 : 0)
                + (Math.abs(w) < 0.42 ? 1 : 0) >= 2),
        DIAMOND(6, (u, v, w) -> Math.abs(u) + Math.abs(v) + Math.abs(w) <= 1.25),
        RING(7, (u, v, w) -> {
            double fromRing = Math.hypot(u, v) - 0.72;
            return fromRing * fromRing + 0.35 * w * w <= 0.085;
        }),
        HEART(7, (u, v, w) -> {
            double x = u * 1.2;
            double y = 0.12 - v * 1.2;
            double q = x * x + y * y + 1.5 * w * w - 1;
            return q * q * q - x * x * y * y * y <= 0.02;
        }),
        HOURGLASS(6, (u, v, w) -> Math.max(Math.abs(u), Math.abs(w)) <= 0.3 + 0.75 * Math.abs(v)),
        STAIRS(5, (u, v, w) -> v >= u - 0.05);

        final int smallest;
        final Shape.Test test;

        Figure(int smallest, Shape.Test test) {
            this.smallest = smallest;
            this.test = test;
        }
    }

    /** Raised whenever the same level number starts to give a different board. */
    public static final int VERSION = 2;

    private static final int LARGEST_CUBE = 8;
    private static final int LARGEST_FIGURE = 9;

    private Levels() {}

    public static Board create(Mode mode, int requested) {
        int level = mode.clamp(requested);
        return mode == Mode.FLAT ? flat(level) : figure(level);
    }

    public static Figure figureOf(int level) {
        return Figure.values()[(Mode.FIGURE.clamp(level) - 1) % Figure.values().length];
    }

    /** Grows quickly from a small first board to 18 x 27 at level 30, then slowly to 24 x 36. */
    private static Board flat(int level) {
        double grown = Math.min(1, Math.sqrt((level - 1) / 29.0));
        double later = Math.max(0, Math.min(1, (level - 30) / 120.0));
        int width = (int) Math.round(5 + 13 * grown + 6 * later);
        int height = (int) Math.round(6 + 21 * grown + 9 * later);
        int longest = (int) Math.round(5 + 4 * grown);
        Shape shape = new Shape(width, height, 1, outline(level));
        return LevelBuilder.build(shape, longest, level * 1_000_003L);
    }

    /** Every fifth level from 10 on is cut to an outline; the rest are full rectangles. */
    private static Shape.Test outline(int level) {
        if (level < 10 || level % 5 != 0) return Shape.FULL;
        switch (level / 5 % 4) {
            case 0: // oval
                return (u, v, w) -> u * u + v * v <= 1.0;
            case 1: // diamond
                return (u, v, w) -> Math.abs(u) + Math.abs(v) <= 1.08;
            case 2: // heart
                return (u, v, w) -> {
                    double x = u * 1.18;
                    double y = 0.12 - v * 1.18;
                    double q = x * x + y * y - 1;
                    return q * q * q - x * x * y * y * y <= 0.02;
                };
            default: // hourglass
                return (u, v, w) -> Math.abs(u) <= 0.42 + 0.62 * Math.abs(v);
        }
    }

    private static Board figure(int level) {
        Figure figure = figureOf(level);
        int round = (level - 1) / Figure.values().length;
        int largest = figure == Figure.CUBE ? LARGEST_CUBE : LARGEST_FIGURE;
        int size = Math.min(largest, figure.smallest + round);
        int longest = Math.min(9, 3 + size / 2 + round / 2);
        Shape shape = new Shape(size, size, size, figure.test);
        return LevelBuilder.build(shape, longest, 7_777_777L + level * 1_000_003L);
    }
}
