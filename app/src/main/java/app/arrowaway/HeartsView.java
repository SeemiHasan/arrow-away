package app.arrowaway;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** The hearts left on this level. */
final class HeartsView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path heart = new Path();
    private final int full;
    private final int spent;
    private final int size;
    private final int gap;
    private int hearts = Progress.MAX_HEARTS;

    HeartsView(Context context) {
        super(context);
        full = context.getColor(R.color.blocked);
        spent = context.getColor(R.color.dot);
        size = Ui.dp(context, 22);
        gap = Ui.dp(context, 6);
        float s = size;
        heart.moveTo(s * 0.5f, s * 0.9f);
        heart.cubicTo(s * -0.15f, s * 0.45f, s * 0.1f, s * 0.02f, s * 0.5f, s * 0.3f);
        heart.cubicTo(s * 0.9f, s * 0.02f, s * 1.15f, s * 0.45f, s * 0.5f, s * 0.9f);
        heart.close();
    }

    void setHearts(int hearts) {
        this.hearts = hearts;
        setContentDescription(getResources().getQuantityString(
                R.plurals.hearts_description, hearts, hearts));
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int n = Progress.MAX_HEARTS;
        setMeasuredDimension(n * size + (n - 1) * gap, size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        for (int i = 0; i < Progress.MAX_HEARTS; i++) {
            paint.setColor(i < hearts ? full : spent);
            canvas.drawPath(heart, paint);
            canvas.translate(size + gap, 0);
        }
    }
}
