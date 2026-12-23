package app.arrowaway;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.CornerPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;

import app.arrowaway.engine.Arrow;
import app.arrowaway.engine.Board;
import app.arrowaway.engine.FlatShape;

/** The flat board. Pinch to zoom in, then drag to move around. */
final class BoardView extends PuzzleView {
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path track = new Path();
    private final Path segment = new Path();
    private final Path triangle = new Path();
    private final PathMeasure measure = new PathMeasure();
    private final int maxCell;

    private FlatShape grid;
    private float cell;
    private float left;
    private float top;
    private float panX;
    private float panY;

    BoardView(Context context, Listener listener) {
        super(context, listener);
        maxCell = Ui.dp(context, 58);
        dot.setColor(context.getColor(R.color.dot));
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        head.setStyle(Paint.Style.FILL_AND_STROKE);
        head.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    void onLayoutPuzzle() {
        int pad = Ui.dp(getContext(), 14);
        grid = (FlatShape) board.shape;
        int columns = grid.width;
        int rows = grid.height;
        cell = Math.max(1f, Math.min(maxCell, Math.min(
                (getWidth() - 2f * pad) / columns, (getHeight() - 2f * pad) / rows)));
        left = (getWidth() - cell * columns) / 2f;
        top = (getHeight() - cell * rows) / 2f;
        line.setPathEffect(new CornerPathEffect(cell * 0.4f));
        head.setStrokeWidth(cell * 0.12f);
        keepInView();
    }

    @Override
    void onDrag(float dx, float dy) {
        panX += dx;
        panY += dy;
        keepInView();
    }

    @Override
    void onZoom(float focusX, float focusY, float factor) {
        panX = focusX - (focusX - panX) * factor;
        panY = focusY - (focusY - panY) * factor;
        keepInView();
    }

    /** The zoomed board always covers the view, so it can't be dragged out of sight. */
    private void keepInView() {
        panX = Math.min(0, Math.max(getWidth() * (1 - zoom), panX));
        panY = Math.min(0, Math.max(getHeight() * (1 - zoom), panY));
    }

    @Override
    float slideDistance(int id) {
        // Far enough for the tail to clear the edge of the screen from anywhere on it.
        return board.arrow(id).length() + Math.max(getWidth(), getHeight()) / cell;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (board == null || cell <= 0) return;
        canvas.save();
        canvas.translate(panX, panY);
        canvas.scale(zoom, zoom);
        for (int c = 0; c < grid.cells; c++) {
            if (grid.inOutline(c) && board.arrowAt(c) == Board.EMPTY) {
                canvas.drawCircle(centerX(grid.x(c)), centerY(grid.y(c)), cell * 0.06f, dot);
            }
        }
        for (int i = 0; i < board.arrowCount(); i++) {
            if (isShown(i)) drawArrow(canvas, i);
        }
        canvas.restore();
    }

    private void drawArrow(Canvas canvas, int id) {
        Arrow a = board.arrow(id);
        int color = isBumping(id) ? blockedColor : colors[a.color];
        line.setColor(color);
        head.setColor(color);
        float grow = swell(id);
        line.setStrokeWidth(cell * 0.27f * grow);

        float slide = shiftOf(id) * cell;
        int end = a.cell(a.length() - 1);
        int dx = FlatShape.dx(a.dir);
        int dy = FlatShape.dy(a.dir);
        float hx = centerX(grid.x(end));
        float hy = centerY(grid.y(end));
        track.rewind();
        track.moveTo(centerX(grid.x(a.cell(0))), centerY(grid.y(a.cell(0))));
        for (int k = 1; k < a.length(); k++) {
            track.lineTo(centerX(grid.x(a.cell(k))), centerY(grid.y(a.cell(k))));
        }
        if (slide > 0) track.lineTo(hx + dx * slide, hy + dy * slide);
        measure.setPath(track, false);
        segment.rewind();
        // Stop short of the tip so the round end stays hidden under the head.
        measure.getSegment(slide, measure.getLength() - cell * 0.1f, segment, true);
        canvas.drawPath(segment, line);

        float x = hx + dx * slide;
        float y = hy + dy * slide;
        float reach = cell * 0.32f * grow;
        float half = cell * 0.27f * grow;
        float back = cell * 0.08f;
        triangle.rewind();
        triangle.moveTo(x + dx * reach, y + dy * reach);
        triangle.lineTo(x - dx * back - dy * half, y - dy * back + dx * half);
        triangle.lineTo(x - dx * back + dy * half, y - dy * back - dx * half);
        triangle.close();
        canvas.drawPath(triangle, head);
    }

    /** The arrow under the finger, or the closest one within a cell of it. */
    @Override
    int arrowAt(float viewX, float viewY) {
        float px = (viewX - panX) / zoom;
        float py = (viewY - panY) / zoom;
        int cx = (int) Math.floor((px - left) / cell);
        int cy = (int) Math.floor((py - top) / cell);
        int exact = arrowIn(cx, cy);
        if (exact != Board.EMPTY) return exact;
        int best = Board.EMPTY;
        double bestDistance = cell * 0.95;
        for (int y = cy - 1; y <= cy + 1; y++) {
            for (int x = cx - 1; x <= cx + 1; x++) {
                int id = arrowIn(x, y);
                double d = Math.hypot(centerX(x) - px, centerY(y) - py);
                if (id != Board.EMPTY && d < bestDistance) {
                    bestDistance = d;
                    best = id;
                }
            }
        }
        return best;
    }

    private int arrowIn(int x, int y) {
        int c = grid.cell(x, y);
        return c < 0 ? Board.EMPTY : board.arrowAt(c);
    }

    private float centerX(int x) {
        return left + (x + 0.5f) * cell;
    }

    private float centerY(int y) {
        return top + (y + 0.5f) * cell;
    }
}
