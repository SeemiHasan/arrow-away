package app.arrowaway;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.CornerPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.LinearInterpolator;

import app.arrowaway.engine.Arrow;
import app.arrowaway.engine.Board;

/** Draws the board and turns taps into moves. */
final class BoardView extends View {
    interface Listener {
        void onArrowLeft();

        void onArrowBlocked();

        /** The last arrow has finished sliding off. */
        void onCleared();
    }

    private static final int[] PALETTE = {
        R.color.arrow_1, R.color.arrow_2, R.color.arrow_3, R.color.arrow_4, R.color.arrow_5
    };

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path track = new Path();
    private final Path segment = new Path();
    private final Path triangle = new Path();
    private final PathMeasure measure = new PathMeasure();
    private final int[] colors = new int[PALETTE.length];
    private final int blockedColor;
    private final int maxCell;

    private Board board;
    private Listener listener;
    private float[] shift = new float[0]; // how far each arrow has slid, in cells
    private ValueAnimator[] running = new ValueAnimator[0];
    private boolean[] bumping = new boolean[0];
    private int leaving;
    private int hinted = Board.EMPTY;
    private float hintPulse;
    private ValueAnimator hintAnimator;
    private boolean locked;
    private float cell;
    private float left;
    private float top;

    BoardView(Context context) {
        super(context);
        for (int i = 0; i < PALETTE.length; i++) colors[i] = context.getColor(PALETTE[i]);
        blockedColor = context.getColor(R.color.blocked);
        maxCell = Ui.dp(context, 58);
        dot.setColor(context.getColor(R.color.dot));
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        head.setStyle(Paint.Style.FILL_AND_STROKE);
        head.setStrokeJoin(Paint.Join.ROUND);
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setBoard(Board board) {
        stopAnimations();
        this.board = board;
        shift = new float[board.arrowCount()];
        running = new ValueAnimator[board.arrowCount()];
        bumping = new boolean[board.arrowCount()];
        leaving = 0;
        layoutBoard();
        describe();
        invalidate();
    }

    void setLocked(boolean locked) {
        this.locked = locked;
        setAlpha(locked ? 0.35f : 1f);
    }

    void showHint(int id) {
        clearHint();
        hinted = id;
        hintAnimator = ValueAnimator.ofFloat(0f, 1f);
        hintAnimator.setDuration(420);
        hintAnimator.setRepeatMode(ValueAnimator.REVERSE);
        hintAnimator.setRepeatCount(ValueAnimator.INFINITE);
        hintAnimator.addUpdateListener(a -> {
            hintPulse = (float) a.getAnimatedValue();
            invalidate();
        });
        hintAnimator.start();
    }

    private void clearHint() {
        hinted = Board.EMPTY;
        if (hintAnimator != null) hintAnimator.cancel();
        hintAnimator = null;
        hintPulse = 0f;
    }

    private void stopAnimations() {
        clearHint();
        for (ValueAnimator a : running) {
            if (a != null) {
                a.removeAllListeners();
                a.cancel();
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimations();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        layoutBoard();
    }

    private void layoutBoard() {
        if (board == null || getWidth() == 0) return;
        int pad = Ui.dp(getContext(), 14);
        cell = Math.min(maxCell, Math.min(
                (getWidth() - 2f * pad) / board.width, (getHeight() - 2f * pad) / board.height));
        left = (getWidth() - cell * board.width) / 2f;
        top = (getHeight() - cell * board.height) / 2f;
        line.setStrokeWidth(cell * 0.27f);
        line.setPathEffect(new CornerPathEffect(cell * 0.4f));
        head.setStrokeWidth(cell * 0.12f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (board == null || cell <= 0) return;
        for (int y = 0; y < board.height; y++) {
            for (int x = 0; x < board.width; x++) {
                if (board.inShape(x, y) && board.arrowAt(x, y) == Board.EMPTY) {
                    canvas.drawCircle(centerX(x), centerY(y), cell * 0.06f, dot);
                }
            }
        }
        for (int i = 0; i < board.arrowCount(); i++) {
            if (!board.isRemoved(i) || running[i] != null) drawArrow(canvas, i);
        }
    }

    private void drawArrow(Canvas canvas, int id) {
        Arrow a = board.arrow(id);
        int color = bumping[id] ? blockedColor : colors[a.color];
        line.setColor(color);
        head.setColor(color);
        float grow = id == hinted ? 1f + 0.45f * hintPulse : 1f;
        line.setStrokeWidth(cell * 0.27f * grow);

        float slide = shift[id] * cell;
        float hx = centerX(a.headX());
        float hy = centerY(a.headY());
        track.rewind();
        track.moveTo(centerX(a.x(0)), centerY(a.y(0)));
        for (int k = 1; k < a.length(); k++) track.lineTo(centerX(a.x(k)), centerY(a.y(k)));
        if (slide > 0) track.lineTo(hx + a.dx() * slide, hy + a.dy() * slide);
        measure.setPath(track, false);
        segment.rewind();
        // Stop short of the tip so the round end stays hidden under the head.
        measure.getSegment(slide, measure.getLength() - cell * 0.1f, segment, true);
        canvas.drawPath(segment, line);

        float x = hx + a.dx() * slide;
        float y = hy + a.dy() * slide;
        float reach = cell * 0.32f * grow;
        float half = cell * 0.27f * grow;
        float back = cell * 0.08f;
        triangle.rewind();
        triangle.moveTo(x + a.dx() * reach, y + a.dy() * reach);
        triangle.lineTo(x - a.dx() * back - a.dy() * half, y - a.dy() * back + a.dx() * half);
        triangle.lineTo(x - a.dx() * back + a.dy() * half, y - a.dy() * back - a.dx() * half);
        triangle.close();
        canvas.drawPath(triangle, head);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (board == null || locked) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            int id = arrowNear(event.getX(), event.getY());
            if (id != Board.EMPTY) {
                performClick();
                tap(id);
            }
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    /** The arrow under the finger, or the closest one within a cell of it. */
    private int arrowNear(float px, float py) {
        int cx = (int) Math.floor((px - left) / cell);
        int cy = (int) Math.floor((py - top) / cell);
        int exact = board.arrowAt(cx, cy);
        if (exact != Board.EMPTY) return exact;
        int best = Board.EMPTY;
        double bestDistance = cell * 0.95;
        for (int y = cy - 1; y <= cy + 1; y++) {
            for (int x = cx - 1; x <= cx + 1; x++) {
                int id = board.arrowAt(x, y);
                double d = Math.hypot(centerX(x) - px, centerY(y) - py);
                if (id != Board.EMPTY && d < bestDistance) {
                    bestDistance = d;
                    best = id;
                }
            }
        }
        return best;
    }

    private void tap(int id) {
        if (running[id] != null) return;
        int free = board.distanceToBlocker(id);
        if (free < 0) {
            clearHint();
            board.remove(id);
            describe();
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            slideOff(id);
            listener.onArrowLeft();
        } else {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            bump(id, free);
            listener.onArrowBlocked();
        }
    }

    private void slideOff(int id) {
        Arrow a = board.arrow(id);
        // Far enough for the tail to clear the edge of the screen from anywhere on it.
        float distance = a.length() + Math.max(getWidth(), getHeight()) / cell;
        leaving++;
        ValueAnimator anim = ValueAnimator.ofFloat(0f, distance);
        anim.setDuration(620);
        anim.setInterpolator(new AccelerateInterpolator(1.4f));
        start(id, anim, () -> {
            leaving--;
            if (leaving == 0 && board.isCleared()) listener.onCleared();
        });
    }

    private void bump(int id, int free) {
        bumping[id] = true;
        ValueAnimator anim = ValueAnimator.ofFloat(0f, free + 0.25f, 0f);
        anim.setDuration(260 + 40L * free);
        anim.setInterpolator(new LinearInterpolator());
        start(id, anim, () -> {
            shift[id] = 0f;
            bumping[id] = false;
        });
    }

    private void start(int id, ValueAnimator anim, Runnable end) {
        running[id] = anim;
        anim.addUpdateListener(a -> {
            shift[id] = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                running[id] = null;
                end.run();
                invalidate();
            }
        });
        anim.start();
    }

    private void describe() {
        setContentDescription(getResources().getQuantityString(
                R.plurals.board_description, board.remaining(), board.remaining()));
    }

    private float centerX(int x) {
        return left + (x + 0.5f) * cell;
    }

    private float centerY(int y) {
        return top + (y + 0.5f) * cell;
    }
}
