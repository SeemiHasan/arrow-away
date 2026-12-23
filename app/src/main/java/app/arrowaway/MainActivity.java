package app.arrowaway;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The only screen. It reads nothing from the intent that starts it. */
public final class MainActivity extends Activity
        implements PuzzleView.Listener, LevelPicker.Listener {
    private Progress progress;
    private Board board; // null while a level is being built

    /** Large levels take a moment to build, so that happens off the main thread. */
    private final ExecutorService builder = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private int request;

    private TextView title;
    private TextView message;
    private HeartsView heartsView;
    private BoardView boardView;
    private FigureView figureView;
    private Button flatTab;
    private Button figureTab;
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

    @Override
    protected void onDestroy() {
        request++; // drop a level that is still being built
        builder.shutdownNow();
        super.onDestroy();
    }

    private View buildContent() {
        int side = Ui.dp(this, 20);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setPadding(side, Ui.dp(this, 12), side, 0);
        flatTab = addTab(tabs, R.string.mode_flat, Levels.Mode.FLAT);
        figureTab = addTab(tabs, R.string.mode_figure, Levels.Mode.FIGURE);
        column.addView(tabs);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(side, Ui.dp(this, 12), side, 0);
        title = Ui.text(this, 28, R.color.ink, true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        Ui.fitOneLine(title, 28);
        header.addView(title, new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1f));
        heartsView = new HeartsView(this);
        header.addView(heartsView);
        column.addView(header);

        message = Ui.text(this, 16, R.color.ink_soft, false);
        message.setPadding(side, Ui.dp(this, 4), side, 0);
        message.setMinLines(2);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        column.addView(message);

        boardView = new BoardView(this, this);
        figureView = new FigureView(this, this);
        FrameLayout stage = new FrameLayout(this);
        stage.addView(boardView);
        stage.addView(figureView);
        column.addView(stage, new LinearLayout.LayoutParams(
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
                FrameLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, Ui.BUTTON_HEIGHT_DP)));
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

    private Button addTab(LinearLayout tabs, int text, Levels.Mode mode) {
        Button tab = Ui.button(this, false);
        tab.setText(text);
        tab.setOnClickListener(v -> switchTo(mode));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1f);
        lp.setMarginStart(tabs.getChildCount() == 0 ? 0 : Ui.dp(this, 10));
        tabs.addView(tab, lp);
        return tab;
    }

    private void addTool(Button button, int gapDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, Ui.dp(this, Ui.BUTTON_HEIGHT_DP), 1f);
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

    private void switchTo(Levels.Mode mode) {
        if (mode == progress.mode) return;
        progress.switchTo(mode);
        load();
    }

    private PuzzleView puzzleView() {
        return progress.mode == Levels.Mode.FIGURE ? figureView : boardView;
    }

    private void load() {
        int mine = ++request;
        Levels.Mode mode = progress.mode;
        int level = progress.level;
        board = null;
        boardView.setBoard(null);
        figureView.setBoard(null);
        boardView.setVisibility(mode == Levels.Mode.FLAT ? View.VISIBLE : View.GONE);
        figureView.setVisibility(mode == Levels.Mode.FIGURE ? View.VISIBLE : View.GONE);
        refresh();
        builder.execute(() -> {
            Board built = Levels.create(mode, level);
            main.post(() -> {
                if (mine == request) show(built);
            });
        });
    }

    private void show(Board built) {
        board = built;
        board.restoreState(progress.board);
        figureView.setTone(Levels.figureOf(progress.level).ordinal());
        figureView.resetTurn();
        puzzleView().setBoard(board);
        refresh();
    }

    private void refresh() {
        boolean building = board == null;
        boolean cleared = !building && board.isCleared();
        boolean lost = !building && !cleared && progress.hearts == 0;
        boolean figures = progress.mode == Levels.Mode.FIGURE;
        Ui.select(flatTab, !figures);
        Ui.select(figureTab, figures);
        title.setText(figures
                ? getString(R.string.figure_title, progress.level, getResources().getStringArray(
                        R.array.figures)[Levels.figureOf(progress.level).ordinal()])
                : getString(R.string.level_title, progress.level));
        heartsView.setHearts(progress.hearts);
        hintButton.setText(getString(R.string.hint, progress.hints));
        hintButton.setEnabled(progress.hints > 0);
        hintButton.setAlpha(progress.hints > 0 ? 1f : 0.4f);
        puzzleView().setLocked(lost);
        tools.setVisibility(cleared || lost ? View.INVISIBLE : View.VISIBLE);
        mainButton.setVisibility(cleared || lost ? View.VISIBLE : View.GONE);
        if (building) {
            message.setText(R.string.building);
        } else if (cleared) {
            boolean last = progress.level == progress.mode.last;
            message.setText(last ? R.string.cleared_all : R.string.cleared);
            mainButton.setText(last ? R.string.play_again : R.string.next_level);
            mainButton.setOnClickListener(v -> play(last ? progress.level : progress.level + 1));
        } else if (lost) {
            message.setText(R.string.out_of_hearts);
            mainButton.setText(R.string.try_again);
            mainButton.setOnClickListener(v -> play(progress.level));
        } else {
            message.setText(progress.level <= 2
                    ? getString(figures ? R.string.how_to_play_figure : R.string.how_to_play)
                    : getResources().getQuantityString(
                            R.plurals.arrows_left, board.remaining(), board.remaining()));
        }
    }

    private void useHint() {
        int id = board == null ? Board.EMPTY : board.findFree();
        if (progress.hints == 0 || id == Board.EMPTY) return;
        progress.hints--;
        progress.save();
        puzzleView().showHint(id);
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
        picker.show(progress.mode.last, progress.unlocked, progress.level);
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
