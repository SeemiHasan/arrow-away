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

    /** Raised whenever the same level number starts to give a different board. */
    public static final int VERSION = 3;

    private static final int FIRST_FIGURE_CELLS = 96;
    private static final int LARGEST_FIGURE_CELLS = 900;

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
        Shape shape = new FlatShape(width, height, outline(level));
        return LevelBuilder.build(shape, longest, level * 1_000_003L);
    }

    /** Every fifth level from 10 on is cut to an outline; the rest are full rectangles. */
    private static FlatShape.Outline outline(int level) {
        if (level < 10 || level % 5 != 0) return FlatShape.FULL;
        switch (level / 5 % 4) {
            case 0: // oval
                return (u, v) -> u * u + v * v <= 1.0;
            case 1: // diamond
                return (u, v) -> Math.abs(u) + Math.abs(v) <= 1.08;
            case 2: // heart
                return (u, v) -> {
                    double x = u * 1.18;
                    double y = 0.12 - v * 1.18;
                    double q = x * x + y * y - 1;
                    return q * q * q - x * x * y * y * y <= 0.02;
                };
            default: // hourglass
                return (u, v) -> Math.abs(u) <= 0.42 + 0.62 * Math.abs(v);
        }
    }

    /** Figures grow from about 96 cells to about 900 at level 35, and then stay that big. */
    private static Board figure(int level) {
        double grown = Math.min(1, (level - 1) / 34.0);
        int cells = (int) (FIRST_FIGURE_CELLS + grown * (LARGEST_FIGURE_CELLS - FIRST_FIGURE_CELLS));
        int longest = (int) Math.round(6 + 4 * grown);
        return LevelBuilder.build(
                figureOf(level).withAbout(cells), longest, 7_777_777L + level * 1_000_003L);
    }
}
