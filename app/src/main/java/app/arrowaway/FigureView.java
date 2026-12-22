package app.arrowaway;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

import app.arrowaway.engine.Arrow;
import app.arrowaway.engine.Board;

import java.util.Arrays;

/**
 * A 3D figure built from arrows. Drag to turn it, pinch to zoom.
 *
 * <p>Arrows are drawn as shaded tubes with a cone for a head, one cell-long piece at a time, from
 * the farthest piece to the nearest.
 */
final class FigureView extends PuzzleView {
    private static final float CAMERA = 3.4f; // distance from the centre, in figure radii
    private static final float TUBE = 0.42f; // thickness, in cells
    private static final int RIM = 12; // points around the base of a cone

    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int background;

    /** Rows are the screen's right, down and towards-the-viewer directions, in figure space. */
    private final float[] turn = new float[9];
    private float radius; // of the figure, in cells
    private float scale; // pixels per cell at the centre, before zoom

    // The pieces of this frame. A piece is a stretch of tube, or a cone if its index says so.
    private int pieces;
    private float[] piece = new float[0]; // x, y, z of both ends, in view space
    private int[] pieceArrow = new int[0];
    private int[] pieceKind = new int[0];
    private long[] order = new long[0];

    private static final int TAIL = 0;
    private static final int MIDDLE = 1;
    private static final int CONE = 2;

    private final float[] from = new float[3];
    private final float[] to = new float[3];
    private final float[] rim = new float[2 * (RIM + 1)];
    private final float[] sorted = new float[2 * (RIM + 1)];
    private final float[] hull = new float[4 * (RIM + 1)];

    FigureView(Context context, Listener listener) {
        super(context, listener);
        background = context.getColor(R.color.background);
        stroke.setStyle(Paint.Style.STROKE);
    }

    @Override
    void onLayoutPuzzle() {
        double farthest = 1;
        int size = 0;
        for (int i = 0; i < board.arrowCount(); i++) {
            Arrow a = board.arrow(i);
            size += a.length() + 2;
            for (int k = 0; k < a.length(); k++) {
                double x = a.x(k) - (board.shape.width - 1) / 2.0;
                double y = a.y(k) - (board.shape.height - 1) / 2.0;
                double z = a.z(k) - (board.shape.depth - 1) / 2.0;
                farthest = Math.max(farthest, Math.sqrt(x * x + y * y + z * z));
            }
        }
        if (turn[8] == 0f && turn[6] == 0f && turn[7] == 0f) resetTurn();
        radius = (float) farthest + 0.6f;
        float room = Math.min(getWidth(), getHeight()) / 2f;
        // Allows for perspective making the near side look bigger. Only the very corners of a cube
        // can touch the edge of the view, and only at some angles.
        scale = 1.06f * room / radius * (float) Math.sqrt(1 - 1 / (CAMERA * CAMERA));
        if (pieceArrow.length < size) {
            piece = new float[size * 6];
            pieceArrow = new int[size];
            pieceKind = new int[size];
            order = new long[size];
        }
    }

    /** Back to the starting view: slightly from above and from the side. */
    void resetTurn() {
        Arrays.fill(turn, 0f);
        turn[0] = turn[4] = turn[8] = 1f;
        rotate(-0.45f, 0.35f);
        invalidate();
    }

    @Override
    void onDrag(float dx, float dy) {
        float perPixel = 3.4f / Math.max(1, Math.min(getWidth(), getHeight()));
        rotate(dx * perPixel, dy * perPixel);
    }

    @Override
    void onZoom(float focusX, float focusY, float factor) {
        // The figure stays centred, and turning it brings any side to the middle.
    }

    /** Turns the figure as if rolling it under a finger: yaw follows x and pitch follows y. */
    private void rotate(float yaw, float pitch) {
        mix(0, 2, yaw);
        mix(1, 2, pitch);
        // Tiny rounding errors add up over a long drag, so square the axes up again.
        normalize(0);
        float dot = turn[0] * turn[3] + turn[1] * turn[4] + turn[2] * turn[5];
        for (int i = 0; i < 3; i++) turn[3 + i] -= dot * turn[i];
        normalize(3);
        turn[6] = turn[1] * turn[5] - turn[2] * turn[4];
        turn[7] = turn[2] * turn[3] - turn[0] * turn[5];
        turn[8] = turn[0] * turn[4] - turn[1] * turn[3];
    }

    private void mix(int rowA, int rowB, float angle) {
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        for (int i = 0; i < 3; i++) {
            float a = turn[rowA * 3 + i];
            float b = turn[rowB * 3 + i];
            turn[rowA * 3 + i] = a * cos + b * sin;
            turn[rowB * 3 + i] = b * cos - a * sin;
        }
    }

    private void normalize(int at) {
        float length = (float) Math.sqrt(turn[at] * turn[at] + turn[at + 1] * turn[at + 1]
                + turn[at + 2] * turn[at + 2]);
        for (int i = 0; i < 3; i++) turn[at + i] /= length;
    }

    @Override
    float slideDistance(int id) {
        return board.arrow(id).length() + 2.2f * radius;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (board == null || radius == 0) return;
        collectPieces(true);
        for (int i = 0; i < pieces; i++) {
            float depth = (piece[i * 6 + 2] + piece[i * 6 + 5]) / 2;
            // Sorting whole numbers keeps the farthest first without creating objects.
            order[i] = ((long) ((depth + 100) * 10_000)) << 20 | i;
        }
        Arrays.sort(order, 0, pieces);
        for (int i = 0; i < pieces; i++) drawPiece(canvas, (int) (order[i] & 0xFFFFF));
    }

    /** Cuts every arrow into pieces and turns them into view space. */
    private void collectPieces(boolean withLeaving) {
        pieces = 0;
        for (int i = 0; i < board.arrowCount(); i++) {
            if (withLeaving ? !isShown(i) : board.isRemoved(i)) continue;
            Arrow a = board.arrow(i);
            float slide = withLeaving ? shiftOf(i) : 0f;
            int first = (int) slide;
            // Pieces run between whole cells along the track; the first starts part-way.
            float at = slide;
            float end = slide + a.length() - 1;
            boolean tail = true;
            while (at < end - 0.001f) {
                float next = Math.min(end, first + 1f);
                if (next - at > 0.001f) {
                    onTrack(a, at, from);
                    onTrack(a, next, to);
                    addPiece(i, tail ? TAIL : MIDDLE);
                    tail = false;
                }
                at = next;
                first++;
            }
            onTrack(a, end - 0.12f, from);
            onTrack(a, end + 0.46f, to);
            addPiece(i, CONE);
        }
    }

    /** The point a distance along the arrow's track: its own cells, then straight on out. */
    private void onTrack(Arrow a, float distance, float[] out) {
        int last = a.length() - 1;
        float x;
        float y;
        float z;
        if (distance >= last) {
            float past = distance - last;
            x = a.headX() + a.dx() * past;
            y = a.headY() + a.dy() * past;
            z = a.headZ() + a.dz() * past;
        } else {
            int k = (int) distance;
            float f = distance - k;
            x = a.x(k) + (a.x(k + 1) - a.x(k)) * f;
            y = a.y(k) + (a.y(k + 1) - a.y(k)) * f;
            z = a.z(k) + (a.z(k + 1) - a.z(k)) * f;
        }
        x -= (board.shape.width - 1) / 2f;
        y -= (board.shape.height - 1) / 2f;
        z -= (board.shape.depth - 1) / 2f;
        for (int r = 0; r < 3; r++) {
            out[r] = turn[r * 3] * x + turn[r * 3 + 1] * y + turn[r * 3 + 2] * z;
        }
    }

    private void addPiece(int arrow, int kind) {
        System.arraycopy(from, 0, piece, pieces * 6, 3);
        System.arraycopy(to, 0, piece, pieces * 6 + 3, 3);
        pieceArrow[pieces] = arrow;
        pieceKind[pieces] = kind;
        pieces++;
    }

    /** Pixels per cell at a depth. Capped so an arrow flying at the viewer doesn't fill the screen. */
    private float sizeAt(float z) {
        float camera = CAMERA * radius;
        return scale * zoom * camera / Math.max(camera * 0.45f, camera - z);
    }

    private float screenX(float x, float z) {
        return getWidth() / 2f + x * sizeAt(z);
    }

    private float screenY(float y, float z) {
        return getHeight() / 2f + y * sizeAt(z);
    }

    private void drawPiece(Canvas canvas, int p) {
        int id = pieceArrow[p];
        float ax = piece[p * 6];
        float ay = piece[p * 6 + 1];
        float az = piece[p * 6 + 2];
        float bx = piece[p * 6 + 3];
        float by = piece[p * 6 + 4];
        float bz = piece[p * 6 + 5];
        float depth = (az + bz) / 2;

        // Far pieces fade towards the background, which makes the near side stand out.
        float far = Math.max(0f, Math.min(1f, (radius - depth) / (2 * radius)));
        int base = blend(colorOf(id), background, 0.62f * far);
        int edge = blend(base, Color.BLACK, 0.42f);
        int shine = blend(base, Color.WHITE, 0.38f);
        int alpha = alphaOf(id);

        float size = sizeAt(depth);
        float width = TUBE * size * swell(id);
        float x1 = screenX(ax, az);
        float y1 = screenY(ay, az);
        float x2 = screenX(bx, bz);
        float y2 = screenY(by, bz);
        if (pieceKind[p] == CONE) {
            drawCone(canvas, p, size * swell(id), base, edge, shine, alpha);
            return;
        }
        // The edge has flat ends so it never shows across the joint with the next piece.
        if (pieceKind[p] == TAIL || Math.hypot(x2 - x1, y2 - y1) < width * 0.6) {
            paint(fill, edge, alpha);
            canvas.drawCircle(x1, y1, width / 2, fill);
        }
        paint(stroke, edge, alpha);
        stroke.setStrokeCap(Paint.Cap.BUTT);
        stroke.setStrokeWidth(width);
        canvas.drawLine(x1, y1, x2, y2, stroke);
        paint(stroke, base, alpha);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeWidth(width * 0.78f);
        canvas.drawLine(x1, y1, x2, y2, stroke);
        if (far > 0.6f) return; // too faint to see, and big figures have many far pieces
        paint(stroke, shine, alpha);
        stroke.setStrokeWidth(width * 0.22f);
        float lift = width * 0.15f;
        canvas.drawLine(x1 - lift, y1 - lift, x2 - lift, y2 - lift, stroke);
    }

    private void drawCone(Canvas canvas, int p, float size, int base, int edge, int shine,
            int alpha) {
        float bx = piece[p * 6];
        float by = piece[p * 6 + 1];
        float bz = piece[p * 6 + 2];
        float dx = piece[p * 6 + 3] - bx;
        float dy = piece[p * 6 + 4] - by;
        float dz = piece[p * 6 + 5] - bz;
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float flat = (float) Math.hypot(dx, dy);
        // Two directions across the cone: one in the screen, one leaning into it.
        float ux = flat < 0.01f ? 1 : -dy / flat;
        float uy = flat < 0.01f ? 0 : dx / flat;
        float vx = -uy * dz / length;
        float vy = ux * dz / length;
        float x0 = screenX(bx, bz);
        float y0 = screenY(by, bz);
        float r = 0.4f * size;
        for (int i = 0; i < RIM; i++) {
            double t = 2 * Math.PI * i / RIM;
            float c = (float) Math.cos(t) * r;
            float s = (float) Math.sin(t) * r;
            rim[2 * i] = x0 + ux * c + vx * s;
            rim[2 * i + 1] = y0 + uy * c + vy * s;
        }
        float tipX = screenX(piece[p * 6 + 3], piece[p * 6 + 5]);
        float tipY = screenY(piece[p * 6 + 4], piece[p * 6 + 5]);
        rim[2 * RIM] = tipX;
        rim[2 * RIM + 1] = tipY;

        outline();
        paint(fill, base, alpha);
        canvas.drawPath(path, fill);
        paint(stroke, edge, alpha);
        stroke.setStrokeWidth(size * 0.05f);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawPath(path, stroke);
        if (dz < 0) {
            // Pointing away: the flat base is what we see.
            path.rewind();
            for (int i = 0; i < RIM; i++) {
                if (i == 0) path.moveTo(rim[0], rim[1]);
                else path.lineTo(rim[2 * i], rim[2 * i + 1]);
            }
            path.close();
            paint(fill, edge, alpha);
            canvas.drawPath(path, fill);
        } else {
            // A glint on the tip, so an arrow coming at you still reads as pointed.
            paint(fill, shine, alpha);
            canvas.drawCircle(tipX - (tipX - x0) * 0.25f, tipY - (tipY - y0) * 0.25f,
                    size * 0.09f, fill);
        }
    }

    /** Puts the convex outline of the cone's rim and tip into the path. */
    private void outline() {
        int n = RIM + 1;
        System.arraycopy(rim, 0, sorted, 0, 2 * n);
        for (int i = 1; i < n; i++) {
            float x = sorted[2 * i];
            float y = sorted[2 * i + 1];
            int j = i - 1;
            while (j >= 0 && (sorted[2 * j] > x || sorted[2 * j] == x && sorted[2 * j + 1] > y)) {
                sorted[2 * j + 2] = sorted[2 * j];
                sorted[2 * j + 3] = sorted[2 * j + 1];
                j--;
            }
            sorted[2 * j + 2] = x;
            sorted[2 * j + 3] = y;
        }
        int size = 0;
        for (int i = 0; i < n; i++) size = extendHull(size, 0, i);
        int lower = size;
        for (int i = n - 2; i >= 0; i--) size = extendHull(size, lower - 1, i);
        path.rewind();
        path.moveTo(hull[0], hull[1]);
        for (int i = 1; i < size - 1; i++) path.lineTo(hull[2 * i], hull[2 * i + 1]);
        path.close();
    }

    /** Adds a sorted point to the hull, first dropping points that would make it turn inwards. */
    private int extendHull(int size, int keep, int point) {
        float x = sorted[2 * point];
        float y = sorted[2 * point + 1];
        while (size - keep >= 2) {
            float ax = hull[2 * size - 4];
            float ay = hull[2 * size - 3];
            float bx = hull[2 * size - 2];
            float by = hull[2 * size - 1];
            if ((bx - ax) * (y - ay) - (by - ay) * (x - ax) > 0) break;
            size--;
        }
        hull[2 * size] = x;
        hull[2 * size + 1] = y;
        return size + 1;
    }

    private static void paint(Paint paint, int color, int alpha) {
        paint.setColor(color);
        paint.setAlpha(alpha);
    }

    /** Arrows fade out over the second half of their way out. */
    private int alphaOf(int id) {
        if (!board.isRemoved(id)) return 255;
        float gone = shiftOf(id) / slideDistance(id);
        return Math.round(255 * Math.max(0f, Math.min(1f, 2f - 2f * gone)));
    }

    private static int blend(int a, int b, float share) {
        return Color.rgb(
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * share),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * share),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * share));
    }

    /** The nearest arrow under the finger, or else the closest one within a fingertip of it. */
    @Override
    int arrowAt(float px, float py) {
        collectPieces(false);
        int under = Board.EMPTY;
        float nearest = Float.NEGATIVE_INFINITY;
        int close = Board.EMPTY;
        double closest = Ui.dp(getContext(), 18);
        for (int p = 0; p < pieces; p++) {
            float az = piece[p * 6 + 2];
            float bz = piece[p * 6 + 5];
            float depth = (az + bz) / 2;
            double d = distance(px, py, screenX(piece[p * 6], az), screenY(piece[p * 6 + 1], az),
                    screenX(piece[p * 6 + 3], bz), screenY(piece[p * 6 + 4], bz));
            float reach = (pieceKind[p] == CONE ? 0.34f : TUBE / 2) * sizeAt(depth);
            if (d <= reach) {
                if (depth > nearest) {
                    nearest = depth;
                    under = pieceArrow[p];
                }
            } else if (d - reach < closest) {
                closest = d - reach;
                close = pieceArrow[p];
            }
        }
        return under != Board.EMPTY ? under : close;
    }

    private static double distance(float px, float py, float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float square = dx * dx + dy * dy;
        float t = square == 0 ? 0 : ((px - x1) * dx + (py - y1) * dy) / square;
        t = Math.max(0f, Math.min(1f, t));
        return Math.hypot(px - x1 - t * dx, py - y1 - t * dy);
    }
}
