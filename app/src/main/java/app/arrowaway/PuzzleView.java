package app.arrowaway;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.LinearInterpolator;

import app.arrowaway.engine.Board;

/**
 * What the flat board and the 3D figure share: telling taps from drags and pinches, turning taps
 * into moves, and timing the animations. Subclasses draw, and say which arrow is under a finger.
 */
abstract class PuzzleView extends View {
    interface Listener {
        void onArrowLeft();

        void onArrowBlocked();

        /** The last arrow has finished sliding off. */
        void onCleared();
    }

    private static final int[] PALETTE = {
        R.color.arrow_1, R.color.arrow_2, R.color.arrow_3, R.color.arrow_4, R.color.arrow_5
    };
    private static final float MAX_ZOOM = 4f;

    final int[] colors = new int[PALETTE.length];
    final int blockedColor;
    Board board;
    float zoom = 1f;

    private final Listener listener;
    private final int touchSlop;
    private final ScaleGestureDetector pinch;
    private float[] shift = new float[0]; // how far each arrow has slid, in cells
    private ValueAnimator[] running = new ValueAnimator[0];
    private boolean[] bumping = new boolean[0];
    private int leaving;
    private int hinted = Board.EMPTY;
    private float hintPulse;
    private ValueAnimator hintAnimator;
    private boolean locked;
    private boolean moved;
    private float downX;
    private float downY;
    private float lastX;
    private float lastY;

    PuzzleView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        for (int i = 0; i < PALETTE.length; i++) colors[i] = context.getColor(PALETTE[i]);
        blockedColor = context.getColor(R.color.blocked);
        pinch = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector d) {
                        float before = zoom;
                        zoom = Math.max(1f, Math.min(MAX_ZOOM, zoom * d.getScaleFactor()));
                        onZoom(d.getFocusX(), d.getFocusY(), zoom / before);
                        invalidate();
                        return true;
                    }
                });
    }

    /** The arrow to play for a tap at this point, or Board.EMPTY. */
    abstract int arrowAt(float px, float py);

    abstract void onDrag(float dx, float dy);

    abstract void onZoom(float focusX, float focusY, float factor);

    /** Called when the view gets a new size or a new puzzle. */
    abstract void onLayoutPuzzle();

    /** How far an arrow slides, in cells, before it is out of sight. */
    abstract float slideDistance(int id);

    final void setBoard(Board newBoard) {
        stopAnimations();
        board = newBoard;
        int n = board == null ? 0 : board.arrowCount();
        shift = new float[n];
        running = new ValueAnimator[n];
        bumping = new boolean[n];
        leaving = 0;
        zoom = 1f;
        if (board != null) {
            if (getWidth() > 0) onLayoutPuzzle();
            describe();
        }
        invalidate();
    }

    final void setLocked(boolean locked) {
        this.locked = locked;
        setAlpha(locked ? 0.35f : 1f);
    }

    final boolean isShown(int id) {
        return !board.isRemoved(id) || running[id] != null;
    }

    final float shiftOf(int id) {
        return shift[id];
    }

    final boolean isBumping(int id) {
        return bumping[id];
    }

    final boolean isHinted(int id) {
        return id == hinted;
    }

    /** How much thicker than normal to draw an arrow: more than 1 only for the hinted one. */
    final float swell(int id) {
        return id == hinted ? 1f + 0.45f * hintPulse : 1f;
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
        if (board != null && w > 0) onLayoutPuzzle();
    }

    @Override
    @SuppressLint("ClickableViewAccessibility") // performClick() is called for every tap on an arrow
    public boolean onTouchEvent(MotionEvent event) {
        if (board == null || locked) return false;
        pinch.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                moved = false;
                downX = lastX = event.getX();
                downY = lastY = event.getY();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                moved = true;
                break;
            case MotionEvent.ACTION_POINTER_UP:
                // Carry on from the finger that stays, so the puzzle doesn't jump.
                int stays = event.getActionIndex() == 0 ? 1 : 0;
                lastX = event.getX(stays);
                lastY = event.getY(stays);
                break;
            case MotionEvent.ACTION_MOVE:
                float x = event.getX();
                float y = event.getY();
                if (!moved && Math.hypot(x - downX, y - downY) > touchSlop) moved = true;
                if (moved && event.getPointerCount() == 1) {
                    onDrag(x - lastX, y - lastY);
                    invalidate();
                }
                lastX = x;
                lastY = y;
                break;
            case MotionEvent.ACTION_UP:
                int id = moved ? Board.EMPTY : arrowAt(downX, downY);
                if (id != Board.EMPTY) {
                    performClick();
                    tap(id);
                }
                break;
            default:
                break;
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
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
        leaving++;
        ValueAnimator anim = ValueAnimator.ofFloat(0f, slideDistance(id));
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
        anim.setDuration(Math.min(700, 260 + 40L * free));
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
}
