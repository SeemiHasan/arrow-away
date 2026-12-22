package app.arrowaway;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.TextView;

/** Small helpers for building views in code. */
final class Ui {
    static final int BUTTON_HEIGHT_DP = 54;

    private Ui() {}

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context context, int sp, int colorRes, boolean bold) {
        TextView view = new TextView(context);
        view.setTextSize(sp);
        view.setTextColor(context.getColor(colorRes));
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    /** Shrinks the text to fit one line, so large system text never wraps or cuts it off. */
    static void fitOneLine(TextView view, int largestSp) {
        view.setMaxLines(1);
        view.setAutoSizeTextTypeUniformWithConfiguration(
                10, largestSp, 1, TypedValue.COMPLEX_UNIT_SP);
    }

    static Button button(Context context, boolean primary) {
        Button button = new Button(context);
        button.setAllCaps(false);
        fitOneLine(button, 16);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setTextColor(context.getColor(primary ? R.color.on_primary : R.color.ink));
        button.setGravity(Gravity.CENTER);
        button.setStateListAnimator(null);
        int side = dp(context, 8);
        button.setPadding(side, 0, side, 0);
        button.setBackground(surface(context, primary ? R.color.primary : R.color.surface, 16));
        return button;
    }

    /** Shows which of a row of tab buttons is the current one. */
    static void select(Button tab, boolean selected) {
        Context context = tab.getContext();
        tab.setSelected(selected);
        tab.setTextColor(context.getColor(selected ? R.color.on_primary : R.color.ink));
        tab.setBackground(surface(context, selected ? R.color.primary : R.color.surface, 16));
    }

    static RippleDrawable surface(Context context, int colorRes, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(context.getColor(colorRes));
        shape.setCornerRadius(dp(context, radius));
        return new RippleDrawable(
                ColorStateList.valueOf(context.getColor(R.color.ripple)), shape, null);
    }
}
