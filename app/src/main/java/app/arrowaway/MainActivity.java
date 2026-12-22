package app.arrowaway;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import app.arrowaway.engine.Board;
import app.arrowaway.engine.Levels;

/** The only screen. It reads nothing from the intent that starts it. */
public final class MainActivity extends Activity
        implements BoardView.Listener, LevelPicker.Listener {
    private Progress progress;
    private Board board;

    private TextView title;
    private TextView message;
    private HeartsView heartsView;
    private BoardView boardView;
    private LinearLayout tools;
    private Button hintButton;
    private Button mainButton;
    private LevelPicker picker;
    private OnBackInvokedCallback backCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        progress = new Progress(this);
        setContentView(buildContent());
        load();
    }

    private View buildContent() {
        int side = Ui.dp(this, 20);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(side, Ui.dp(this, 16), side, 0);
        title = Ui.text(this, 28, R.color.ink, true);
        header.addView(title, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        heartsView = new HeartsView(this);
        header.addView(heartsView);
        column.addView(header);

        message = Ui.text(this, 16, R.color.ink_soft, false);
        message.setPadding(side, Ui.dp(this, 4), side, 0);
        message.setMinLines(2);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        column.addView(message);

        boardView = new BoardView(this);
        boardView.setListener(this);
        column.addView(boardView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        FrameLayout footer = new FrameLayout(this);
        footer.setPadding(side, Ui.dp(this, 8), side, side);
        tools = new LinearLayout(this);
        Button levels = Ui.button(this, false);
        levels.setText(R.string.levels);
        levels.setOnClickListener(v -> openPicker());
        hintButton = Ui.button(this, false);
        hintButton.setOnClickListener(v -> useHint());
        Button restart = Ui.button(this, false);
        restart.setText(R.string.restart);
        restart.setOnClickListener(v -> play(progress.level));
        addTool(levels, 0);
        addTool(hintButton, 10);
        addTool(restart, 10);
        footer.addView(tools);
        mainButton = Ui.button(this, true);
        footer.addView(mainButton, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        column.addView(footer);

        picker = new LevelPicker(this, this);
        picker.setVisibility(View.GONE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(getColor(R.color.background));
        // Tapjacking defence: ignore touches that arrive through another app's overlay.
        root.setFilterTouchesWhenObscured(true);
        root.addView(column);
        root.addView(picker);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            applyInsets(v, insets);
            return insets;
        });
        return root;
    }

    private void addTool(Button button, int gapDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginStart(Ui.dp(this, gapDp));
        tools.addView(button, lp);
    }

    @SuppressWarnings("deprecation") // the old inset getters are the only ones before API 30
    private static void applyInsets(View view, WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
        } else {
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
        }
    }

    private void play(int level) {
        progress.startLevel(level);
        load();
    }

    private void load() {
        board = Levels.create(progress.level);
        board.restoreState(progress.board);
        boardView.setBoard(board);
        refresh();
    }

    private void refresh() {
        boolean cleared = board.isCleared();
        boolean lost = !cleared && progress.hearts == 0;
        title.setText(getString(R.string.level_title, progress.level));
        heartsView.setHearts(progress.hearts);
        hintButton.setText(getString(R.string.hint, progress.hints));
        hintButton.setEnabled(progress.hints > 0);
        hintButton.setAlpha(progress.hints > 0 ? 1f : 0.4f);
        boardView.setLocked(lost);
        tools.setVisibility(cleared || lost ? View.INVISIBLE : View.VISIBLE);
        mainButton.setVisibility(cleared || lost ? View.VISIBLE : View.GONE);
        if (cleared) {
            boolean last = progress.level == Levels.LAST;
            message.setText(last ? R.string.cleared_all : R.string.cleared);
            mainButton.setText(last ? R.string.play_again : R.string.next_level);
            mainButton.setOnClickListener(v -> play(last ? progress.level : progress.level + 1));
        } else if (lost) {
            message.setText(R.string.out_of_hearts);
            mainButton.setText(R.string.try_again);
            mainButton.setOnClickListener(v -> play(progress.level));
        } else {
            message.setText(progress.level <= 2
                    ? getString(R.string.how_to_play)
                    : getResources().getQuantityString(
                            R.plurals.arrows_left, board.remaining(), board.remaining()));
        }
    }

    private void useHint() {
        int id = board.findFree();
        if (progress.hints == 0 || id == Board.EMPTY) return;
        progress.hints--;
        progress.save();
        boardView.showHint(id);
        refresh();
    }

    @Override
    public void onArrowLeft() {
        progress.board = board.saveState();
        if (board.isCleared()) {
            tools.setVisibility(View.INVISIBLE);
            progress.unlockNext();
        } else {
            progress.save();
            refresh();
        }
    }

    @Override
    public void onArrowBlocked() {
        progress.hearts = Math.max(0, progress.hearts - 1);
        progress.save();
        refresh();
    }

    @Override
    public void onCleared() {
        refresh();
    }

    private void openPicker() {
        picker.show(progress.unlocked, progress.level);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backCallback == null) {
            backCallback = this::onClosed;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
    }

    @Override
    public void onLevelPicked(int level) {
        onClosed();
        if (level != progress.level) play(level);
    }

    @Override
    public void onClosed() {
        picker.setVisibility(View.GONE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
            backCallback = null;
        }
    }

    @Override
    @SuppressLint("GestureBackNavigation") // newer versions use the callback in openPicker()
    @SuppressWarnings("deprecation") // still how Back arrives before API 33
    public void onBackPressed() {
        if (picker.getVisibility() == View.VISIBLE) {
            onClosed();
        } else {
            super.onBackPressed();
        }
    }
}
