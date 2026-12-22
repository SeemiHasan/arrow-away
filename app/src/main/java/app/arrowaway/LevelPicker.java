package app.arrowaway;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen list of levels. Levels past the furthest one reached stay locked. */
final class LevelPicker extends LinearLayout {
    interface Listener {
        void onLevelPicked(int level);

        void onClosed();
    }

    private final GridView grid;
    private final Adapter adapter = new Adapter();
    private int count;
    private int unlocked = 1;
    private int current = 1;

    LevelPicker(Context context, Listener listener) {
        super(context);
        setOrientation(VERTICAL);
        setBackgroundColor(context.getColor(R.color.background));
        setClickable(true); // keep taps off the board underneath
        int side = Ui.dp(context, 20);

        TextView title = Ui.text(context, 28, R.color.ink, true);
        title.setText(R.string.levels);
        title.setPadding(side, side, side, Ui.dp(context, 12));
        addView(title);

        grid = new GridView(context);
        grid.setNumColumns(5);
        grid.setHorizontalSpacing(Ui.dp(context, 10));
        grid.setVerticalSpacing(Ui.dp(context, 10));
        grid.setPadding(side, Ui.dp(context, 4), side, side);
        grid.setClipToPadding(false);
        grid.setSelector(android.R.color.transparent);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) ->
                listener.onLevelPicked(position + 1));
        addView(grid, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        Button close = Ui.button(context, false);
        close.setText(R.string.back_to_game);
        close.setOnClickListener(v -> listener.onClosed());
        LayoutParams lp = new LayoutParams(
                LayoutParams.MATCH_PARENT, Ui.dp(context, Ui.BUTTON_HEIGHT_DP));
        lp.setMargins(side, Ui.dp(context, 8), side, side);
        addView(close, lp);
    }

    void show(int count, int unlocked, int current) {
        this.count = count;
        this.unlocked = unlocked;
        this.current = current;
        adapter.notifyDataSetChanged();
        grid.setSelection(Math.max(0, current - 11));
        setVisibility(VISIBLE);
    }

    private final class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return count;
        }

        @Override
        public Object getItem(int position) {
            return position + 1;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public boolean areAllItemsEnabled() {
            return false;
        }

        @Override
        public boolean isEnabled(int position) {
            return position < unlocked;
        }

        @Override
        public View getView(int position, View recycled, ViewGroup parent) {
            Context context = parent.getContext();
            TextView view = (TextView) recycled;
            if (view == null) {
                view = Ui.text(context, 17, R.color.ink, true);
                view.setGravity(Gravity.CENTER);
                view.setLayoutParams(new AbsListView.LayoutParams(
                        AbsListView.LayoutParams.MATCH_PARENT, Ui.dp(context, 56)));
            }
            int level = position + 1;
            boolean open = level <= unlocked;
            boolean here = level == current;
            view.setText(String.valueOf(level));
            view.setTextColor(context.getColor(here ? R.color.on_primary : R.color.ink));
            view.setBackground(Ui.surface(context, here ? R.color.primary : R.color.surface, 14));
            view.setAlpha(open ? 1f : 0.35f);
            view.setContentDescription(context.getString(
                    open ? R.string.level_open : R.string.level_locked, level));
            return view;
        }
    }
}
