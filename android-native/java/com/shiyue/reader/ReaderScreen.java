package com.shiyue.reader;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Immersive native reader: paper, serif text, four themes, no pagination chrome. */
public final class ReaderScreen extends FrameLayout {
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final MainActivity app;
    private final AppState state;
    private final Book book;
    private final ReaderSettings settings;
    private final int stableTopInset;
    private final int stableBottomInset;
    private int safeTop, safeBottom, safeLeft, safeRight;
    private final Map<Integer, String> chapterCache = new LinkedHashMap<Integer, String>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, String> eldest) {
            return size() > 8;
        }
    };

    private int chapterIndex;
    private float pendingFraction;
    private String chapterText;
    private boolean loading;
    private boolean error;
    private String errorMessage;
    private long sessionStarted;
    private boolean sessionActive;

    private ScrollView scroll;
    private LinearLayout article;
    private FrameLayout topChrome;
    private FrameLayout bottomChrome;
    private LinearLayout bottomRow;
    private TextView chapterLabel;
    private TextView percentLabel;
    private ProgressLine progressLine;
    private Glyph.IconView bookmarkIcon;
    private TextView topTitle;
    private boolean chromeVisible = true;
    private final Runnable autoHideChrome = () -> setChromeVisible(false);
    private final Runnable savePositionTask = this::savePositionNow;
    private final Runnable refreshProgressTask = this::refreshBottomChrome;

    private FrameLayout drawerRoot;
    private View drawerScrim;
    private LinearLayout drawerPanel;
    private boolean drawerOpen;

    private FrameLayout settingsRoot;
    private View settingsScrim;
    private LinearLayout settingsPanel;
    private boolean settingsOpen;
    private android.view.GestureDetector gestureDetector;
    private float touchStartX, touchStartY;
    private boolean readingGesture, horizontalGesture, verticalGesture, multiplePointers;
    private boolean startedAtBottom, startedAtTop;
    private boolean restoringPosition;
    private int chapterRequest;
    private final List<CharSequence> readingPages = new ArrayList<>();
    private int readingPage;
    private TextView readingHeader, readingFooter, readingClock;
    private final Runnable clockTick = new Runnable() {
        public void run() { updateReadingFooter(); if (isAttachedToWindow()) postDelayed(this, 30000); }
    };

    public ReaderScreen(MainActivity app, Book book, int chapterIndex, float initialFraction) {
        super(app);
        this.app = app;
        this.state = app.state;
        this.book = book;
        this.settings = state.readerSettings();
        this.chapterIndex = Math.max(0, Math.min(Math.max(0, book.chapters.size() - 1), chapterIndex));
        this.pendingFraction = Math.max(0f, Math.min(1f, initialFraction));
        this.stableTopInset = app.topInset;
        this.stableBottomInset = app.bottomInset;
        safeTop = stableTopInset;
        safeBottom = stableBottomInset;
        safeLeft = app.leftInset;
        safeRight = app.rightInset;
        setBackgroundColor(settings.background());
        setClickable(true);
    }

    public String bookKey() {
        return book == null ? "" : book.key;
    }

    public int currentChapterIndex() {
        return chapterIndex;
    }

    public float chapterFraction() {
        return computeFraction();
    }

    public boolean isNight() {
        return settings.isNight();
    }

    public void create() {
        buildShell();
        loadChapter(chapterIndex, pendingFraction);
    }

    private void buildShell() {
        scroll = new ScrollView(app) {
            @Override public boolean onInterceptTouchEvent(MotionEvent event) {
                return !settings.horizontalPaging() && super.onInterceptTouchEvent(event);
            }
            @Override public boolean onTouchEvent(MotionEvent event) {
                return settings.horizontalPaging() || super.onTouchEvent(event);
            }
            @Override public boolean onGenericMotionEvent(MotionEvent event) {
                return !settings.horizontalPaging() && super.onGenericMotionEvent(event);
            }
        };
        scroll.setFillViewport(true);
        scroll.setClipToPadding(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setBackgroundColor(settings.background());
        scroll.setClickable(true);
        scroll.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
            scheduleSavePosition();
            MAIN.removeCallbacks(refreshProgressTask);
            MAIN.postDelayed(refreshProgressTask, 180);
        });
        addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        gestureDetector = new android.view.GestureDetector(app,
                new android.view.GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onSingleTapUp(MotionEvent event) {
                        if (drawerOpen || settingsOpen) return false;
                        if (chromeVisible && topChrome != null && bottomChrome != null) {
                            if (event.getY() <= topChrome.getBottom()
                                    || event.getY() >= bottomChrome.getTop()) {
                                return false;
                            }
                        }
                        toggleChrome();
                        return true;
                    }
                });

        article = Ui.column(app);
        article.setClipToPadding(false);
        scroll.addView(article, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        article.post(() -> applyArticlePadding());

        readingHeader = Ui.sans(app, "‹  " + book.title, 13f, settings.secondaryInk());
        readingHeader.setSingleLine(true);
        readingHeader.setEllipsize(TextUtils.TruncateAt.END);
        readingHeader.setGravity(Gravity.CENTER_VERTICAL);
        readingHeader.setOnClickListener(v -> closeReader());
        readingHeader.setContentDescription("返回书架：" + book.title);
        addView(readingHeader, new FrameLayout.LayoutParams(-1, Ui.dp(app, 44), Gravity.TOP));
        readingFooter = Ui.sans(app, "", 12f, settings.secondaryInk());
        readingFooter.setGravity(Gravity.CENTER_VERTICAL);
        addView(readingFooter, new FrameLayout.LayoutParams(-1, Ui.dp(app, 36), Gravity.BOTTOM));
        readingClock = Ui.sans(app, "", 12f, settings.secondaryInk());
        readingClock.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        addView(readingClock, new FrameLayout.LayoutParams(-2, Ui.dp(app, 36), Gravity.BOTTOM | Gravity.END));
        post(clockTick);
        buildTopChrome();
        buildBottomChrome();
        buildDrawer();
        buildSettingsPanel();
        applyArticlePadding();
        updateBookmarkIcon();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            touchStartX = event.getX();
            touchStartY = event.getY();
            horizontalGesture = verticalGesture = multiplePointers = false;
            readingGesture = !drawerOpen && !settingsOpen && !loading && !error && !restoringPosition
                    && chapterText != null
                    && (!chromeVisible || (event.getY() > topChrome.getBottom()
                    && event.getY() < bottomChrome.getTop()));
            startedAtBottom = scroll != null && !scroll.canScrollVertically(1);
            startedAtTop = scroll != null && !scroll.canScrollVertically(-1);
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN) multiplePointers = true;
        float dx = event.getX() - touchStartX;
        float dy = event.getY() - touchStartY;
        if (readingGesture && !multiplePointers && action == MotionEvent.ACTION_MOVE
                && !horizontalGesture && !verticalGesture) {
            int slop = android.view.ViewConfiguration.get(app).getScaledTouchSlop();
            if (Math.max(Math.abs(dx), Math.abs(dy)) > slop) {
                horizontalGesture = Math.abs(dx) > Math.abs(dy) * 1.2f;
                verticalGesture = !horizontalGesture;
                if (horizontalGesture) {
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    if (gestureDetector != null) gestureDetector.onTouchEvent(cancel);
                    cancel.recycle();
                }
            }
        }
        if (horizontalGesture) {
            if (action == MotionEvent.ACTION_UP) {
                if (settings.horizontalPaging() && !multiplePointers && Math.abs(dx) >= Ui.dp(app, 48))
                    turnPage(dx < 0 ? 1 : -1);
                horizontalGesture = false;
                readingGesture = false;
            } else if (action == MotionEvent.ACTION_CANCEL) {
                horizontalGesture = false;
                readingGesture = false;
            }
            return true;
        }
        if (gestureDetector != null) gestureDetector.onTouchEvent(event);
        boolean edgeTurn = !settings.horizontalPaging() && action == MotionEvent.ACTION_UP && readingGesture && !multiplePointers && verticalGesture
                && Math.abs(dy) >= Ui.dp(app, 56) && ((startedAtBottom && dy < 0) || (startedAtTop && dy > 0));
        boolean handled;
        if (edgeTurn) {
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            handled = super.dispatchTouchEvent(cancel);
            cancel.recycle();
            // A fresh drag at the edge advances; reaching the bottom never skips unread text.
            if (startedAtBottom && dy < 0) turnChapter(1);
            else if (startedAtTop && dy > 0) turnChapter(-1);
        } else handled = super.dispatchTouchEvent(event);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) readingGesture = false;
        return handled;
    }

    private void turnPage(int direction) {
        if (loading || error || restoringPosition || drawerOpen || settingsOpen) return;
        if (settings.horizontalPaging() && !readingPages.isEmpty()) {
            int columns = twoColumnsActive() ? 2 : 1;
            int next = readingPage + direction * columns;
            if (next < 0 || next >= readingPages.size()) turnChapter(direction);
            else { readingPage = next; showReadingPage(); animatePage(direction); savePositionNow(); }
            return;
        }
        int max = Math.max(0, article.getHeight() - scroll.getHeight());
        int current = scroll.getScrollY();
        int overlap = Math.round(settings.fontSizeSp * getResources().getDisplayMetrics().scaledDensity
                * settings.lineHeight * 2);
        int step = Math.max(Ui.dp(app, 80), scroll.getHeight() - article.getPaddingTop()
                - article.getPaddingBottom() - overlap);
        int target = ReaderPaging.target(current, max, step, direction);
        if (target == current) {
            turnChapter(direction);
            return;
        }
        // Overlap keeps lines near either viewport edge readable in both chrome states.
        scroll.scrollTo(0, target);
        animatePage(direction);
        scheduleSavePosition();
        refreshBottomChrome();
    }

    private void turnChapter(int direction) {
        if (loading || error || restoringPosition) return;
        if (chapterIndex + direction < 0 || chapterIndex + direction >= book.chapters.size()) {
            app.showSnackbar(direction > 0 ? "已读至全书末尾" : "已经是全书开头");
            return;
        }
        goChapter(chapterIndex + direction, direction > 0 ? 0f : 1f);
        setChromeVisible(false);
        animatePage(direction);
    }

    private void animatePage(int direction) {
        scroll.animate().cancel();
        scroll.setTranslationX(Ui.dp(app, 32) * direction);
        scroll.setAlpha(0.7f);
        scroll.animate().translationX(0).alpha(1f).setDuration(150).start();
    }

    private void applyArticlePadding() {
        if (scroll == null || article == null) return;
        int width = (getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels)
                - safeLeft - safeRight;
        int maxText = Ui.dp(app, app.isExpanded
                ? (twoColumnsActive() ? 1000 : 660)
                : (twoColumnsActive() ? 900 : 720));
        int side = Math.max(Ui.dp(app, app.isExpanded ? 40 : 26), (width - maxText) / 2);
        // The safe area belongs to the viewport, never to the scrolling document.
        // Otherwise padding disappears after the first page and text reaches the camera.
        FrameLayout.LayoutParams viewport = (FrameLayout.LayoutParams) scroll.getLayoutParams();
        int top = safeTop + Ui.dp(app, 48);
        int bottom = safeBottom + Ui.dp(app, 40);
        if (viewport.topMargin != top || viewport.bottomMargin != bottom
                || viewport.leftMargin != safeLeft || viewport.rightMargin != safeRight) {
            viewport.topMargin = top;
            viewport.bottomMargin = bottom;
            viewport.leftMargin = safeLeft;
            viewport.rightMargin = safeRight;
            scroll.setLayoutParams(viewport);
        }
        article.setPadding(side, Ui.dp(app, 8), side, Ui.dp(app, 8));
        if (readingHeader != null) {
            FrameLayout.LayoutParams header = (FrameLayout.LayoutParams) readingHeader.getLayoutParams();
            header.topMargin = safeTop;
            readingHeader.setLayoutParams(header);
            readingHeader.setPadding(safeLeft + side, 0, safeRight + side, 0);
            FrameLayout.LayoutParams footer = (FrameLayout.LayoutParams) readingFooter.getLayoutParams();
            footer.bottomMargin = safeBottom;
            readingFooter.setLayoutParams(footer);
            readingFooter.setPadding(safeLeft + side, 0, safeRight + side, 0);
            FrameLayout.LayoutParams clock = (FrameLayout.LayoutParams) readingClock.getLayoutParams();
            clock.bottomMargin = safeBottom;
            clock.rightMargin = safeRight + side;
            readingClock.setLayoutParams(clock);
        }
    }

    @Override
    public android.view.WindowInsets onApplyWindowInsets(android.view.WindowInsets insets) {
        int top, bottom, left, right;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets safe = insets.getInsetsIgnoringVisibility(
                    android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            top = safe.top; bottom = safe.bottom; left = safe.left; right = safe.right;
        } else {
            top = insets.getStableInsetTop(); bottom = insets.getStableInsetBottom();
            left = insets.getStableInsetLeft(); right = insets.getStableInsetRight();
            if (android.os.Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                android.view.DisplayCutout cutout = insets.getDisplayCutout();
                top = Math.max(top, cutout.getSafeInsetTop());
                bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                left = Math.max(left, cutout.getSafeInsetLeft());
                right = Math.max(right, cutout.getSafeInsetRight());
            }
        }
        if (top != safeTop || bottom != safeBottom || left != safeLeft || right != safeRight) {
            pendingFraction = computeFraction();
            safeTop = top; safeBottom = bottom; safeLeft = left; safeRight = right;
            applyArticlePadding();
            if (chapterText != null) post(this::renderArticle);
        }
        return super.onApplyWindowInsets(insets);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (oldw > 0 && oldh > 0) pendingFraction = computeFraction();
        applyArticlePadding();
        if (chapterText != null) post(this::renderArticle);
    }

    private void buildTopChrome() {
        topChrome = new FrameLayout(app);
        topChrome.setBackgroundColor(settings.background());
        addView(topChrome, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, stableTopInset + Ui.dp(app, 56), Gravity.TOP));
        View hairline = new View(app);
        hairline.setBackgroundColor(settings.line());
        FrameLayout.LayoutParams lineParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(app, 0.5f)), Gravity.BOTTOM);
        topChrome.addView(hairline, lineParams);

        LinearLayout row = Ui.row(app);
        row.setPadding(Ui.dp(app, 4), stableTopInset, Ui.dp(app, 4), 0);
        topChrome.addView(row, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        row.addView(readerIcon(Glyph.Type.BACK, "退出阅读", v -> closeReader()));
        topTitle = Ui.sansMedium(app, book.title, 13f, settings.secondaryInk());
        topTitle.setGravity(Gravity.CENTER_VERTICAL);
        topTitle.setSingleLine(true);
        topTitle.setEllipsize(TextUtils.TruncateAt.END);
        topTitle.setPadding(Ui.dp(app, 2), 0, Ui.dp(app, 2), 0);
        row.addView(topTitle, new LinearLayout.LayoutParams(0, Ui.dp(app, 48), 1f));
        bookmarkIcon = new Glyph.IconView(app, Glyph.Type.BOOKMARK, 21f, settings.ink(), 1.8f, false);
        row.addView(readerIcon(bookmarkIcon, "书签", v -> toggleBookmark()));
        row.addView(readerIcon(Glyph.Type.TOC, "目录", v -> openDrawer()));
        row.addView(readerIcon(Glyph.Type.SLIDERS, "阅读设置", v -> openSettings()));
    }

    private FrameLayout readerIcon(Glyph.Type type, String description, View.OnClickListener click) {
        Glyph.IconView icon = new Glyph.IconView(app, type, 21f, settings.ink(), 1.8f, false);
        return readerIcon(icon, description, click);
    }

    private FrameLayout readerIcon(Glyph.IconView icon, String description, View.OnClickListener click) {
        FrameLayout button = new FrameLayout(app);
        button.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(app, 48), Ui.dp(app, 48)));
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setClickable(true);
        button.setFocusable(true);
        button.setContentDescription(description);
        button.addView(icon, new FrameLayout.LayoutParams(
                Ui.dp(app, 22), Ui.dp(app, 22), Gravity.CENTER));
        Ui.addFocusRing(button, app, app.theme, 24);
        button.setOnClickListener(click);
        Ui.installPress(button, true);
        return button;
    }

    private void buildBottomChrome() {
        bottomChrome = new FrameLayout(app);
        bottomChrome.setBackgroundColor(settings.background());
        addView(bottomChrome, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, stableBottomInset + Ui.dp(app, 58), Gravity.BOTTOM));
        View hairline = new View(app);
        hairline.setBackgroundColor(settings.line());
        bottomChrome.addView(hairline, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(app, 0.5f)), Gravity.TOP));
        progressLine = new ProgressLine(app, settings.line(), readerAccent(), 2);
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, Ui.dp(app, 3), Gravity.TOP);
        progressParams.topMargin = Ui.dp(app, 0);
        bottomChrome.addView(progressLine, progressParams);
        bottomRow = null;
        bottomRow = buildBottomContent();
        bottomChrome.addView(bottomRow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, Ui.dp(app, 56) + stableBottomInset,
                Gravity.BOTTOM));
    }

    private LinearLayout buildBottomContent() {
        LinearLayout row = Ui.row(app);
        row.setPadding(Ui.dp(app, 10), 0, Ui.dp(app, 10), stableBottomInset);
        TextView prev = Ui.sansMedium(app, "上一章", 12f, settings.secondaryInk());
        prev.setGravity(Gravity.CENTER);
        prev.setMinHeight(Ui.dp(app, 48));
        prev.setPadding(Ui.dp(app, 10), 0, Ui.dp(app, 10), 0);
        prev.setClickable(true);
        prev.setOnClickListener(v -> goChapter(chapterIndex - 1, 0f));
        row.addView(prev, new LinearLayout.LayoutParams(Ui.dp(app, 72), Ui.dp(app, 48)));
        chapterLabel = Ui.sans(app, "", 11f, settings.secondaryInk());
        chapterLabel.setGravity(Gravity.CENTER);
        row.addView(chapterLabel, new LinearLayout.LayoutParams(0, Ui.dp(app, 48), 1f));
        percentLabel = Ui.sansMedium(app, "", 11f, settings.secondaryInk());
        percentLabel.setGravity(Gravity.CENTER);
        row.addView(percentLabel, new LinearLayout.LayoutParams(Ui.dp(app, 48), Ui.dp(app, 48)));
        TextView next = Ui.sansMedium(app, "下一章", 12f, settings.secondaryInk());
        next.setGravity(Gravity.CENTER);
        next.setMinHeight(Ui.dp(app, 48));
        next.setPadding(Ui.dp(app, 10), 0, Ui.dp(app, 10), 0);
        next.setClickable(true);
        next.setOnClickListener(v -> goChapter(chapterIndex + 1, 0f));
        row.addView(next, new LinearLayout.LayoutParams(Ui.dp(app, 72), Ui.dp(app, 48)));
        return row;
    }

    private void buildDrawer() {
        drawerRoot = new FrameLayout(app);
        drawerRoot.setVisibility(View.GONE);
        addView(drawerRoot, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        drawerScrim = new View(app);
        drawerScrim.setBackgroundColor(Theme.alpha(0xFF000000, 0.42f));
        drawerScrim.setOnClickListener(v -> closeDrawer());
        drawerRoot.addView(drawerScrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        drawerPanel = Ui.column(app);
        drawerPanel.setBackgroundColor(settings.background());
        drawerPanel.setPadding(0, 0, 0, 0);
        int width = Math.min(Ui.dp(app, 380), Math.round(getResources().getDisplayMetrics().widthPixels * 0.86f));
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                width, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START);
        drawerRoot.addView(drawerPanel, panelParams);
    }

    private void buildSettingsPanel() {
        settingsRoot = new FrameLayout(app);
        settingsRoot.setVisibility(View.GONE);
        addView(settingsRoot, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        settingsScrim = new View(app);
        settingsScrim.setBackgroundColor(Theme.alpha(0xFF000000, 0.42f));
        settingsScrim.setOnClickListener(v -> closeSettings());
        settingsRoot.addView(settingsScrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        settingsPanel = Ui.column(app);
        settingsPanel.setBackground(Sheet.topRounded(app, settings.background(), 26));
        settingsPanel.setPadding(0, 0, 0, stableBottomInset + Ui.dp(app, 22));
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                Math.min(Ui.dp(app, 620),
                        getResources().getDisplayMetrics().widthPixels - Ui.dp(app, 28)),
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        settingsRoot.addView(settingsPanel, panelParams);
    }

    private void loadChapter(int index, float initialFraction) {
        chapterRequest++;
        MAIN.removeCallbacks(savePositionTask);
        restoringPosition = true;
        if (book == null || !book.hasChapters()) {
            renderError("这本书没有可读的章节。");
            return;
        }
        chapterIndex = Math.max(0, Math.min(book.chapters.size() - 1, index));
        pendingFraction = initialFraction;
        chapterText = null;
        Chapter chapter = book.chapters.get(chapterIndex);
        state.saveProgress(book, chapterIndex, initialFraction, false);
        updateBookmarkIcon();
        if (chapter.content != null && !chapter.content.isEmpty()) {
            chapterText = chapter.content;
            loading = false;
            error = false;
            renderArticle();
        } else if (chapterCache.containsKey(chapterIndex)) {
            chapterText = chapterCache.get(chapterIndex);
            loading = false;
            error = false;
            renderArticle();
        } else {
            loading = true;
            error = false;
            renderLoading();
            fetchChapter(chapterIndex);
        }
        refreshChromeLabels();
    }

    private void fetchChapter(final int index) {
        final int request = chapterRequest;
        Source source = state.source(book.sourceId);
        if (source == null) {
            loading = false;
            error = true;
            errorMessage = "这本书所属的书源已被删除。";
            renderError(errorMessage);
            return;
        }
        EXECUTOR.submit(() -> {
            try {
                String text = SourceEngine.fetchChapter(source, book, index);
                MAIN.post(() -> {
                    chapterCache.put(index, text);
                    if (chapterIndex != index || request != chapterRequest) return;
                    chapterText = text;
                    loading = false;
                    error = false;
                    renderArticle();
                });
            } catch (Exception exception) {
                MAIN.post(() -> {
                    if (chapterIndex != index || request != chapterRequest) return;
                    loading = false;
                    error = true;
                    errorMessage = exception.getMessage() == null ? "网络没连上。" : exception.getMessage();
                    renderError(errorMessage);
                });
            }
        });
    }

    private void renderArticle() {
        if (article == null) return;
        if (settings.horizontalPaging() && chapterText != null) { paginateChapter(); return; }
        readingPages.clear();
        article.removeAllViews();
        Chapter chapter = book.chapterAt(chapterIndex);
        if (chapter == null) return;
        TextView eyebrow = Ui.sansMedium(app, "第 " + (chapterIndex + 1) + " 章", 11f, settings.secondaryInk());
        eyebrow.setLetterSpacing(0.03f);
        article.addView(eyebrow);
        TextView title = Ui.text(app, chapter.title, 27f, settings.ink(),
                android.graphics.Typeface.create(ReaderFonts.get(app, settings.fontFamily), android.graphics.Typeface.BOLD));
        title.setLineSpacing(0f, 1.22f);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = Ui.dp(app, 10);
        article.addView(title, titleParams);
        int words = chapterText == null ? 0 : chapterText.length();
        int minutes = Math.max(1, Math.round(words / 380f));
        TextView meta = Ui.sans(app, (words > 0 ? "约 " + minutes + " 分钟 · " + words + " 字" : chapter.minuteLabel()),
                11f, settings.secondaryInk());
        meta.setPadding(0, Ui.dp(app, 9), 0, Ui.dp(app, 28));
        article.addView(meta);
        if (chapterText == null) {
            renderLoadingInArticle();
            return;
        }
        String[] paragraphs = chapterText.replace("\r", "").split("\\n\\s*\\n");
        if (twoColumnsActive()) {
            renderTwoColumns(paragraphs);
        } else {
            boolean first = true;
            for (String raw : paragraphs) {
                String text = raw.trim();
                if (text.isEmpty()) continue;
                TextView paragraph = paragraphView(text, first, true);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                params.topMargin = first ? 0 : Ui.dp(app, 18);
                article.addView(paragraph, params);
                first = false;
            }
        }
        addChapterEnd();
        restorePendingScroll();
    }

    private boolean twoColumnsActive() {
        return settings.twoColumns()
                && getResources().getConfiguration().screenWidthDp >= 600;
    }

    private TextView pageText(CharSequence text) {
        TextView view = Ui.text(app, "", settings.fontSizeSp, settings.ink(),
                ReaderFonts.get(app, settings.fontFamily), settings.lineHeight);
        view.setText(text);
        view.setIncludeFontPadding(false);
        view.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        return view;
    }

    private void paginateChapter() {
        if (getWidth() <= 0 || getHeight() <= 0) { post(this::renderArticle); return; }
        float fraction = pendingFraction;
        readingPages.clear();
        int columns = twoColumnsActive() ? 2 : 1;
        int gap = columns == 2 ? Ui.dp(app, 28) : 0;
        int width = Math.max(1, (getWidth() - safeLeft - safeRight - article.getPaddingLeft()
                - article.getPaddingRight() - gap) / columns);
        int height = Math.max(Ui.dp(app, 80), getHeight() - safeTop - safeBottom - Ui.dp(app, 88)
                - article.getPaddingTop() - article.getPaddingBottom());
        android.text.SpannableStringBuilder text = new android.text.SpannableStringBuilder();
        String title = book.chapterAt(chapterIndex).title;
        text.append(title).append("\n\n");
        text.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, title.length(), 33);
        text.setSpan(new android.text.style.RelativeSizeSpan(1.22f), 0, title.length(), 33);
        for (String paragraph : chapterText.replace("\r", "").split("\n+")) {
            String trimmed = paragraph.trim();
            if (!trimmed.isEmpty()) text.append("　　").append(trimmed).append("\n\n");
        }
        int start = 0;
        while (start < text.length()) {
            CharSequence remaining = text.subSequence(start, text.length());
            TextView probe = pageText(remaining);
            probe.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            android.text.Layout layout = probe.getLayout();
            int lines = 0;
            while (lines < layout.getLineCount() && layout.getLineBottom(lines) <= height) lines++;
            int end = layout.getLineEnd(Math.max(0, lines - 1));
            if (end <= 0) break;
            readingPages.add(remaining.subSequence(0, end));
            start += end;
        }
        if (readingPages.isEmpty()) readingPages.add("");
        int spreads = (readingPages.size() + columns - 1) / columns;
        readingPage = Math.max(0, Math.min(spreads - 1, Math.round(fraction * (spreads - 1)))) * columns;
        restoringPosition = false;
        showReadingPage();
    }

    private void showReadingPage() {
        article.removeAllViews();
        LinearLayout row = Ui.row(app);
        row.setGravity(Gravity.TOP);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        int columns = twoColumnsActive() ? 2 : 1;
        for (int i = 0; i < columns; i++) {
            TextView text = pageText(readingPage + i < readingPages.size() ? readingPages.get(readingPage + i) : "");
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) params.leftMargin = Ui.dp(app, 28);
            row.addView(text, params);
        }
        article.addView(row);
        scroll.scrollTo(0, 0);
        pendingFraction = computeFraction();
        refreshBottomChrome();
    }

    private void updateReadingFooter() {
        if (readingFooter == null) return;
        int columns = twoColumnsActive() ? 2 : 1;
        String position = settings.horizontalPaging() && !readingPages.isEmpty()
                ? (readingPage / columns + 1) + "/" + ((readingPages.size() + columns - 1) / columns) + " · 本章"
                : "第 " + (chapterIndex + 1) + "/" + book.chapters.size() + " 章";
        android.os.BatteryManager battery = (android.os.BatteryManager) app.getSystemService(Context.BATTERY_SERVICE);
        int level = battery == null ? -1 : battery.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
        String time = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(new java.util.Date());
        readingFooter.setText(position);
        readingClock.setText(time + (level >= 0 && level <= 100 ? "  ▱ " + level + "%" : ""));
        readingClock.setTextColor(settings.secondaryInk());
        readingFooter.setTextColor(settings.secondaryInk());
        readingHeader.setTextColor(settings.secondaryInk());
    }

    private void renderTwoColumns(String[] rawParagraphs) {
        int width = (getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels)
                - safeLeft - safeRight;
        int gap = Ui.dp(app, app.isExpanded ? 36 : 24);
        int columnWidth = Math.max(1, (width - article.getPaddingLeft() - article.getPaddingRight() - gap) / 2);
        int viewport = (getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels)
                - safeTop - safeBottom - Ui.dp(app, 112);
        int height = Math.max(Ui.dp(app, 160), viewport - article.getPaddingTop()
                - article.getPaddingBottom() - Ui.dp(app, 110));
        List<LinearLayout> columns = new ArrayList<>();
        LinearLayout column = Ui.column(app);
        columns.add(column);
        int used = 0;
        boolean first = true;
        for (String raw : rawParagraphs) {
            String text = raw.trim();
            if (text.isEmpty()) continue;
            String remaining = (first ? "" : "　　") + text;
            first = false;
            boolean newParagraph = true;
            while (!remaining.isEmpty()) {
                int margin = used > 0 && newParagraph ? Ui.dp(app, 18) : 0;
                TextView probe = paragraphView(remaining, true, true);
                probe.measure(View.MeasureSpec.makeMeasureSpec(columnWidth, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                android.text.Layout layout = probe.getLayout();
                int available = height - used - margin - probe.getCompoundPaddingTop() - probe.getCompoundPaddingBottom();
                int lines = 0;
                while (lines < layout.getLineCount() && layout.getLineBottom(lines) <= available) lines++;
                if (lines == 0 && used > 0) {
                    column = Ui.column(app);
                    columns.add(column);
                    used = 0;
                    continue;
                }
                lines = Math.max(1, lines);
                int end = layout.getLineEnd(lines - 1);
                TextView fragment = paragraphView(remaining.substring(0, end), true, true);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                params.topMargin = margin;
                column.addView(fragment, params);
                used += margin + layout.getLineBottom(lines - 1)
                        + probe.getCompoundPaddingTop() + probe.getCompoundPaddingBottom();
                remaining = remaining.substring(end);
                newParagraph = false;
                if (!remaining.isEmpty()) {
                    column = Ui.column(app);
                    columns.add(column);
                    used = 0;
                }
            }
        }
        for (int i = 0; i < columns.size(); i += 2) {
            LinearLayout row = Ui.row(app);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            row.setGravity(Gravity.TOP);
            row.addView(columns.get(i), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            right.leftMargin = gap;
            row.addView(i + 1 < columns.size() ? columns.get(i + 1) : Ui.column(app), right);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) params.topMargin = Ui.dp(app, 24);
            article.addView(row, params);
        }
    }

    private TextView paragraphView(String text, boolean firstOverall, boolean firstInColumn) {
        TextView paragraph = Ui.text(app, (firstOverall ? "" : "　　") + text, settings.fontSizeSp,
                settings.ink(), ReaderFonts.get(app, settings.fontFamily), settings.lineHeight);
        paragraph.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);
        return paragraph;
    }

    private void renderLoadingInArticle() {
        LinearLayout loadingBox = Ui.row(app);
        loadingBox.setPadding(0, Ui.dp(app, 18), 0, 0);
        ProgressBar bar = new ProgressBar(app);
        bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(readerAccent()));
        loadingBox.addView(bar, new LinearLayout.LayoutParams(Ui.dp(app, 20), Ui.dp(app, 20)));
        TextView label = Ui.sans(app, "正在取这一章…", 12f, settings.secondaryInk());
        label.setPadding(Ui.dp(app, 10), 0, 0, 0);
        loadingBox.addView(label);
        article.addView(loadingBox);
    }

    private void renderLoading() {
        if (article == null) return;
        article.removeAllViews();
        LinearLayout box = Ui.column(app);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        ProgressBar bar = new ProgressBar(app);
        bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(readerAccent()));
        box.addView(bar, new LinearLayout.LayoutParams(Ui.dp(app, 30), Ui.dp(app, 30)));
        TextView label = Ui.sans(app, "正在取这一章…", 13f, settings.secondaryInk());
        label.setPadding(0, Ui.dp(app, 14), 0, 0);
        box.addView(label);
        article.addView(box);
    }

    private void renderError(String message) {
        if (article == null) return;
        article.removeAllViews();
        LinearLayout box = Ui.column(app);
        TextView title = Ui.bold(app, "这一章没打开", 20f, settings.ink());
        box.addView(title);
        TextView detail = Ui.sans(app, message + "\n检查网络，或回目录换一章。", 13f, settings.secondaryInk(), 1.55f);
        detail.setPadding(0, Ui.dp(app, 8), 0, Ui.dp(app, 18));
        box.addView(detail);
        TextView retry = Ui.button(app, app.theme, "重试", Ui.ButtonStyle.PRIMARY, v -> loadChapter(chapterIndex, pendingFraction));
        box.addView(retry, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(app, 48)));
        article.addView(box, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void addChapterEnd() {
        article.addView(Ui.vspace(app, 36));
        View line = new View(app);
        line.setBackgroundColor(settings.line());
        article.addView(line, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(app, 0.5f))));
        LinearLayout end = Ui.column(app);
        end.setGravity(Gravity.CENTER_HORIZONTAL);
        end.setPadding(0, Ui.dp(app, 26), 0, 0);
        boolean last = chapterIndex >= book.chapters.size() - 1;
        TextView label = Ui.sans(app, last ? "全书完" : (settings.horizontalPaging()
                ? "继续左滑，阅读下一章" : "继续上滑，阅读下一章"), 12f, settings.secondaryInk());
        end.addView(label);
        article.addView(end);
    }

    private void restorePendingScroll() {
        restoringPosition = true;
        final int request = chapterRequest;
        final float fraction = pendingFraction;
        article.post(() -> {
            if (scroll == null || request != chapterRequest) return;
            int max = Math.max(0, article.getHeight() - scroll.getHeight());
            scroll.scrollTo(0, Math.round(max * fraction));
            restoringPosition = false;
            refreshBottomChrome();
        });
    }

    private void goChapter(int index, float fraction) {
        if (index < 0) {
            app.showSnackbar("已经是第一章");
            return;
        }
        if (index >= book.chapters.size()) {
            app.showSnackbar("已经是最后一章");
            return;
        }
        savePositionNow();
        loadChapter(index, fraction);
        refreshChromeLabels();
        setChromeVisible(true);
    }

    private void refreshChromeLabels() {
        if (chapterLabel == null) return;
        Chapter chapter = book.chapterAt(chapterIndex);
        chapterLabel.setText("第 " + (chapterIndex + 1) + " / " + book.chapters.size() + " 章");
        float fraction = computeFraction();
        int chapterPercent = Math.round(fraction * 100);
        percentLabel.setText(chapterPercent + "%");
        Progress progress = state.progress(book);
        float overall = progress == null ? 0f : progress.overall(book);
        if (progressLine != null) progressLine.setProgress(overall, false);
        updateBookmarkIcon();
    }

    private void refreshBottomChrome() {
        updateReadingFooter();
        if (bottomChrome == null) return;
        float fraction = computeFraction();
        if (percentLabel != null) percentLabel.setText(Math.round(fraction * 100) + "%");
        Progress progress = state.progress(book);
        if (progressLine != null && progress != null) progressLine.setProgress(progress.overall(book), false);
    }

    private float computeFraction() {
        if (loading || error || restoringPosition) return pendingFraction;
        if (settings.horizontalPaging() && !readingPages.isEmpty()) {
            int columns = twoColumnsActive() ? 2 : 1;
            int spreads = (readingPages.size() + columns - 1) / columns;
            return spreads <= 1 ? 1f : (readingPage / columns) / (float) (spreads - 1);
        }
        if (scroll == null || article == null) return 0f;
        int max = article.getHeight() - scroll.getHeight();
        if (max <= 0) return 1f;
        return Math.max(0f, Math.min(1f, scroll.getScrollY() / (float) max));
    }

    private void scheduleSavePosition() {
        MAIN.removeCallbacks(savePositionTask);
        MAIN.postDelayed(savePositionTask, 520);
    }

    private void savePositionNow() {
        if (book == null || loading || error || restoringPosition) return;
        float fraction = computeFraction();
        boolean finished = chapterIndex >= book.chapters.size() - 1 && fraction >= 0.985f;
        state.saveProgress(book, chapterIndex, fraction, finished);
        refreshBottomChrome();
    }

    private void updateBookmarkIcon() {
        if (bookmarkIcon == null) return;
        boolean marked = state.hasBookmark(book.key, chapterIndex);
        bookmarkIcon.setType(Glyph.Type.BOOKMARK);
        bookmarkIcon.setFilled(marked);
        bookmarkIcon.setColor(marked ? readerAccent() : settings.ink());
    }

    private void toggleBookmark() {
        Chapter chapter = book.chapterAt(chapterIndex);
        String excerpt = chapterText == null ? "" : chapterText.substring(0, Math.min(56, chapterText.length()));
        boolean added = state.toggleBookmark(book, chapterIndex, excerpt);
        updateBookmarkIcon();
        app.showSnackbar(added ? "已加书签" : "已移除书签");
    }

    // ---- Chrome ---------------------------------------------------------

    public void open() {
        resumeSession();
        setAlpha(0f);
        animate().alpha(1f).setDuration(220).setInterpolator(Motion.EASE_OUT).start();
        setChromeVisible(true);
        MAIN.postDelayed(autoHideChrome, 3200);
        app.applyReaderSystemBars(settings.isNight(), true);
        applyArticlePadding();
    }

    private void toggleChrome() {
        setChromeVisible(!chromeVisible);
    }

    private void setChromeVisible(boolean visible) {
        chromeVisible = visible;
        MAIN.removeCallbacks(autoHideChrome);
        if (topChrome == null) return;
        if (visible) {
            topChrome.setVisibility(View.VISIBLE);
            bottomChrome.setVisibility(View.VISIBLE);
            topChrome.animate().cancel();
            bottomChrome.animate().cancel();
            topChrome.animate().alpha(1f).translationY(0f).setDuration(180).setInterpolator(Motion.EASE_OUT).start();
            bottomChrome.animate().alpha(1f).translationY(0f).setDuration(180).setInterpolator(Motion.EASE_OUT).start();
        } else {
            topChrome.animate().cancel();
            bottomChrome.animate().cancel();
            topChrome.animate().alpha(0f).translationY(-Ui.dp(app, 10)).setDuration(160)
                    .setInterpolator(Motion.EASE_OUT)
                    .withEndAction(() -> {
                        if (!chromeVisible) topChrome.setVisibility(View.INVISIBLE);
                    }).start();
            bottomChrome.animate().alpha(0f).translationY(Ui.dp(app, 12)).setDuration(160)
                    .setInterpolator(Motion.EASE_OUT)
                    .withEndAction(() -> {
                        if (!chromeVisible) bottomChrome.setVisibility(View.INVISIBLE);
                    }).start();
        }
    }

    public void handleBack() {
        if (settingsOpen) {
            closeSettings();
            return;
        }
        if (drawerOpen) {
            closeDrawer();
            return;
        }
        if (!chromeVisible) {
            setChromeVisible(true);
            return;
        }
        closeReader();
    }

    private void closeReader() {
        savePositionNow();
        pauseSession();
        app.onReaderClosed(this);
    }

    // ---- TOC ------------------------------------------------------------

    private void openDrawer() {
        if (drawerOpen) return;
        if (settingsOpen) closeSettings();
        drawerOpen = true;
        renderDrawerList();
        drawerRoot.setVisibility(View.VISIBLE);
        drawerScrim.setAlpha(0f);
        drawerPanel.post(() -> {
            drawerPanel.setTranslationX(-drawerPanel.getWidth());
            drawerPanel.animate().translationX(0f).setDuration(280).setInterpolator(Motion.DRAWER).start();
            drawerScrim.animate().alpha(1f).setDuration(200).setInterpolator(Motion.EASE_OUT).start();
        });
        MAIN.removeCallbacks(autoHideChrome);
    }

    private void closeDrawer() {
        if (!drawerOpen) return;
        drawerOpen = false;
        drawerPanel.animate().translationX(-drawerPanel.getWidth()).setDuration(220)
                .setInterpolator(Motion.EASE_IN_OUT).withEndAction(() -> drawerRoot.setVisibility(View.GONE)).start();
        drawerScrim.animate().alpha(0f).setDuration(180).start();
    }

    private void renderDrawerList() {
        drawerPanel.removeAllViews();
        LinearLayout header = Ui.column(app);
        header.setPadding(Ui.dp(app, 22), stableTopInset + Ui.dp(app, 16),
                Ui.dp(app, 14), Ui.dp(app, 14));
        LinearLayout headingRow = Ui.row(app);
        TextView title = Ui.black(app, "目录", 28f, settings.ink());
        title.setLetterSpacing(-0.03f);
        headingRow.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        headingRow.addView(readerIcon(Glyph.Type.CLOSE, "关闭目录", v -> closeDrawer()));
        header.addView(headingRow);
        TextView meta = Ui.sans(app, book.title + " · " + book.chapters.size() + " 章", 12f, settings.secondaryInk());
        meta.setPadding(0, Ui.dp(app, 6), 0, 0);
        header.addView(meta);
        drawerPanel.addView(header);
        View line = new View(app);
        line.setBackgroundColor(settings.line());
        drawerPanel.addView(line, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(app, 0.5f))));
        ScrollView list = new ScrollView(app);
        list.setVerticalScrollBarEnabled(false);
        LinearLayout rows = Ui.column(app);
        for (int i = 0; i < book.chapters.size(); i++) {
            final int index = i;
            Chapter chapter = book.chapters.get(i);
            LinearLayout row = Ui.row(app);
            row.setMinimumHeight(Ui.dp(app, 56));
            row.setClickable(true);
            row.setFocusable(true);
            row.setPadding(Ui.dp(app, 22), Ui.dp(app, 6), Ui.dp(app, 18), Ui.dp(app, 6));
            row.setContentDescription("第 " + (i + 1) + " 章，" + chapter.title);
            if (i == chapterIndex) {
                View dot = new View(app);
                dot.setBackground(Ui.circle(app, readerAccent()));
                LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(
                        Ui.dp(app, 6), Ui.dp(app, 6));
                dotParams.rightMargin = Ui.dp(app, 10);
                row.addView(dot, dotParams);
            } else {
                View spacer = new View(app);
                LinearLayout.LayoutParams spacerParams = new LinearLayout.LayoutParams(
                        Ui.dp(app, 16), Ui.dp(app, 1));
                row.addView(spacer, spacerParams);
            }
            TextView chapterTitle = Ui.sansMedium(app, chapter.title, 14f,
                    i == chapterIndex ? settings.ink() : settings.secondaryInk());
            chapterTitle.setMaxLines(1);
            chapterTitle.setEllipsize(TextUtils.TruncateAt.END);
            chapterTitle.setTypeface(i == chapterIndex ? app.theme.sansBold : app.theme.sansMedium);
            row.addView(chapterTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView minutes = Ui.sans(app, chapter.minuteLabel(), 10f, settings.secondaryInk());
            row.addView(minutes);
            row.setOnClickListener(v -> {
                closeDrawer();
                goChapter(index, 0f);
            });
            rows.addView(row);
            View rowLine = new View(app);
            rowLine.setBackgroundColor(settings.line());
            rows.addView(rowLine, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(app, 0.5f))));
        }
        list.addView(rows);
        drawerPanel.addView(list, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        MAIN.postDelayed(() -> {
            if (list.getChildCount() > 0) {
                int scroll = 0;
                // Keep the current chapter near the top third.
                for (int i = 0; i < Math.min(chapterIndex, rows.getChildCount()); i++) {
                    View child = rows.getChildAt(i);
                    if (i < chapterIndex) scroll += child.getMeasuredHeight();
                }
                list.scrollTo(0, Math.max(0, scroll - Ui.dp(app, 80)));
            }
        }, 60);
    }

    // ---- Settings -------------------------------------------------------

    private void openSettings() {
        if (settingsOpen) return;
        if (drawerOpen) closeDrawer();
        settingsOpen = true;
        renderSettings();
        settingsRoot.setVisibility(View.VISIBLE);
        settingsScrim.setAlpha(0f);
        settingsPanel.post(() -> {
            settingsPanel.setTranslationY(settingsPanel.getHeight() + Ui.dp(app, 24));
            settingsPanel.animate().translationY(0f).setDuration(300).setInterpolator(Motion.DRAWER).start();
            settingsScrim.animate().alpha(1f).setDuration(200).setInterpolator(Motion.EASE_OUT).start();
        });
        MAIN.removeCallbacks(autoHideChrome);
    }

    private void closeSettings() {
        if (!settingsOpen) return;
        settingsOpen = false;
        settingsPanel.animate().translationY(settingsPanel.getHeight() + Ui.dp(app, 24))
                .setDuration(220).setInterpolator(Motion.EASE_IN_OUT)
                .withEndAction(() -> settingsRoot.setVisibility(View.GONE)).start();
        settingsScrim.animate().alpha(0f).setDuration(180).start();
    }

    private void renderSettings() {
        settingsPanel.removeAllViews();
        settingsPanel.setBackground(Sheet.topRounded(app, settings.background(), 26));
        LinearLayout body = Ui.column(app);
        body.setPadding(Ui.dp(app, 24), Ui.dp(app, 26), Ui.dp(app, 24), Ui.dp(app, 8));
        TextView title = Ui.bold(app, "阅读设置", 22f, settings.ink());
        body.addView(title);
        TextView hint = Ui.sans(app, "只留在本机，随时可以改。", 12f, settings.secondaryInk());
        hint.setPadding(0, Ui.dp(app, 5), 0, Ui.dp(app, 22));
        body.addView(hint);

        TextView modeLabel = Ui.sansMedium(app, "翻页方式", 13f, settings.ink());
        body.addView(modeLabel);
        LinearLayout modes = Ui.row(app);
        String[] modeNames = {"左右翻页", "上下滚动"};
        String[] modeKeys = {"horizontal", "vertical"};
        for (int i = 0; i < modeKeys.length; i++) {
            final String key = modeKeys[i];
            boolean selected = key.equals(settings.readingMode);
            TextView option = Ui.sansMedium(app, modeNames[i], 13f,
                    selected ? settings.background() : settings.ink());
            option.setGravity(Gravity.CENTER);
            option.setBackground(selected ? Ui.rounded(app, settings.ink(), 22)
                    : Ui.outlined(app, Color.TRANSPARENT, settings.line(), 1f, 22));
            option.setSelected(selected);
            option.setFocusable(true);
            option.setContentDescription("翻页方式：" + modeNames[i] + (selected ? "，已选中" : ""));
            option.setOnClickListener(v -> {
                if (key.equals(settings.readingMode)) return;
                scroll.fling(0);
                settings.readingMode = key;
                state.setReaderSettings(settings);
                renderChapterPreservingScroll();
                renderSettings();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, Ui.dp(app, 44), 1f);
            params.topMargin = Ui.dp(app, 8);
            params.bottomMargin = Ui.dp(app, 20);
            if (i > 0) params.leftMargin = Ui.dp(app, 8);
            modes.addView(option, params);
        }
        body.addView(modes);

        TextView themeLabel = Ui.sansMedium(app, "纸张", 12f, settings.secondaryInk());
        body.addView(themeLabel);
        LinearLayout themes = Ui.row(app);
        themes.setGravity(Gravity.TOP);
        String[] names = {"纸白", "米黄", "青墨", "夜黑"};
        String[] keys = {ReaderSettings.THEME_PAPER, ReaderSettings.THEME_SEPIA,
                ReaderSettings.THEME_MINT, ReaderSettings.THEME_NIGHT};
        int[] colors = {0xFFFAF8F1, 0xFFF3E8D6, 0xFFE7F0E4, 0xFF141512};
        for (int i = 0; i < names.length; i++) {
            final String key = keys[i];
            LinearLayout option = Ui.column(app);
            option.setGravity(Gravity.CENTER_HORIZONTAL);
            option.setPadding(Ui.dp(app, 8), Ui.dp(app, 10), Ui.dp(app, 8), Ui.dp(app, 8));
            option.setClickable(true);
            option.setFocusable(true);
            option.setContentDescription("阅读主题：" + names[i]);
            View swatch = new View(app);
            swatch.setBackground(Ui.outlined(app, colors[i],
                    settings.theme.equals(key) ? readerAccent() : settings.line(),
                    settings.theme.equals(key) ? 2.5f : 1f, 18));
            option.addView(swatch, new LinearLayout.LayoutParams(Ui.dp(app, 38), Ui.dp(app, 38)));
            TextView label = Ui.sansMedium(app, names[i], 11f,
                    settings.theme.equals(key) ? settings.ink() : settings.secondaryInk());
            label.setPadding(0, Ui.dp(app, 7), 0, 0);
            option.addView(label);
            option.setOnClickListener(v -> {
                settings.theme = key;
                applyReaderTheme();
            });
            LinearLayout.LayoutParams optionParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            themes.addView(option, optionParams);
        }
        LinearLayout.LayoutParams themesParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        themesParams.topMargin = Ui.dp(app, 8);
        body.addView(themes, themesParams);

        body.addView(settingsDivider());
        LinearLayout fontRow = Ui.row(app);
        fontRow.setPadding(0, Ui.dp(app, 12), 0, Ui.dp(app, 12));
        TextView fontLabel = Ui.sansMedium(app, "字号", 13f, settings.ink());
        fontRow.addView(fontLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        fontRow.addView(stepButton("-", v -> changeFontSize(-1)));
        TextView size = Ui.bold(app, String.valueOf(settings.fontSizeSp), 16f, settings.ink());
        size.setGravity(Gravity.CENTER);
        fontRow.addView(size, new LinearLayout.LayoutParams(Ui.dp(app, 46), Ui.dp(app, 48)));
        fontRow.addView(stepButton("+", v -> changeFontSize(1)));
        body.addView(fontRow);
        body.addView(settingsDivider());

        TextView faceLabel = Ui.sansMedium(app, "字体", 13f, settings.ink());
        faceLabel.setPadding(0, Ui.dp(app, 12), 0, Ui.dp(app, 8));
        body.addView(faceLabel);
        android.widget.HorizontalScrollView facesScroll = Ui.horizontalScroll(app);
        LinearLayout faces = Ui.row(app);
        for (int i = 0; i < ReaderFonts.KEYS.length; i++) {
            final String key = ReaderFonts.KEYS[i];
            boolean selected = key.equals(settings.fontFamily);
            TextView chip = Ui.text(app, ReaderFonts.NAMES[i], 14f,
                    selected ? settings.background() : settings.ink(), ReaderFonts.get(app, key));
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(Ui.dp(app, 14), 0, Ui.dp(app, 14), 0);
            chip.setBackground(selected ? Ui.rounded(app, settings.ink(), 20)
                    : Ui.outlined(app, Color.TRANSPARENT, settings.line(), 1f, 20));
            chip.setSelected(selected);
            chip.setFocusable(true);
            chip.setContentDescription("字体：" + ReaderFonts.NAMES[i] + (selected ? "，已选中" : ""));
            chip.setOnClickListener(v -> {
                if (key.equals(settings.fontFamily)) return;
                settings.fontFamily = key;
                state.setReaderSettings(settings);
                renderChapterPreservingScroll();
                renderSettings();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, Ui.dp(app, 44));
            params.rightMargin = Ui.dp(app, 8);
            faces.addView(chip, params);
        }
        facesScroll.addView(faces);
        body.addView(facesScroll);
        TextView faceHint = Ui.sans(app, "跟随系统使用设备默认字体，效果取决于系统字体设置。", 11f, settings.secondaryInk());
        faceHint.setPadding(0, Ui.dp(app, 8), 0, 0);
        body.addView(faceHint);

        TextView lineLabel = Ui.sansMedium(app, "行距", 13f, settings.ink());
        lineLabel.setPadding(0, Ui.dp(app, 16), 0, Ui.dp(app, 8));
        body.addView(lineLabel);
        LinearLayout lines = Ui.row(app);
        String[] lineNames = {"紧凑", "标准", "舒展"};
        float[] lineValues = {1.5f, 1.7f, 1.9f};
        for (int i = 0; i < lineNames.length; i++) {
            final float value = lineValues[i];
            boolean selected = Math.abs(settings.lineHeight - value) < 0.05f;
            TextView chip = Ui.sansMedium(app, lineNames[i], 12f,
                    selected ? settings.background() : settings.secondaryInk());
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(Ui.dp(app, 40));
            chip.setBackground(selected
                    ? Ui.rounded(app, settings.ink(), 20)
                    : Ui.outlined(app, Color.TRANSPARENT, settings.line(), 1f, 20));
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                settings.lineHeight = value;
                applyReaderTheme();
            });
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                    0, Ui.dp(app, 40), 1f);
            if (i > 0) chipParams.leftMargin = Ui.dp(app, 8);
            lines.addView(chip, chipParams);
        }
        body.addView(lines);

        TextView columnLabel = Ui.sansMedium(app, "分栏", 13f, settings.ink());
        columnLabel.setPadding(0, Ui.dp(app, 16), 0, Ui.dp(app, 8));
        body.addView(columnLabel);
        LinearLayout columnRow = Ui.row(app);
        String[] columnNames = {"单栏", "双栏"};
        int[] columnValues = {1, 2};
        for (int i = 0; i < columnNames.length; i++) {
            final int value = columnValues[i];
            boolean selected = settings.columns == value;
            TextView chip = Ui.sansMedium(app, columnNames[i], 12f,
                    selected ? settings.background() : settings.secondaryInk());
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(Ui.dp(app, 40));
            chip.setBackground(selected
                    ? Ui.rounded(app, settings.ink(), 20)
                    : Ui.outlined(app, Color.TRANSPARENT, settings.line(), 1f, 20));
            chip.setClickable(true);
            chip.setFocusable(true);
            chip.setContentDescription("分栏：" + columnNames[i]);
            chip.setOnClickListener(v -> {
                if (settings.columns == value) return;
                settings.columns = value;
                state.setReaderSettings(settings);
                renderChapterPreservingScroll();
                renderSettings();
            });
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                    0, Ui.dp(app, 40), 1f);
            if (i > 0) chipParams.leftMargin = Ui.dp(app, 8);
            columnRow.addView(chip, chipParams);
        }
        body.addView(columnRow);
        TextView columnHint = Ui.sans(app,
                settings.twoColumns()
                        ? (getResources().getConfiguration().screenWidthDp >= 600
                        ? "左右两列排版；滚动时成对向下。"
                        : "双栏在平板或横屏更合适；当前屏幕会自动使用单栏。")
                        : "双栏会在平板或横屏上把正文排成左右两列。",
                10.5f, settings.secondaryInk(), 1.45f);
        columnHint.setPadding(0, Ui.dp(app, 8), 0, 0);
        body.addView(columnHint);

        TextView preview = Ui.text(app, "　　风来的时候，书页轻轻翻了一下。", settings.fontSizeSp,
                settings.ink(), ReaderFonts.get(app, settings.fontFamily), settings.lineHeight);
        preview.setPadding(Ui.dp(app, 16), Ui.dp(app, 18), Ui.dp(app, 16), Ui.dp(app, 18));
        preview.setBackground(Ui.rounded(app, Theme.alpha(settings.ink(), 0.05f), 16));
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        previewParams.topMargin = Ui.dp(app, 22);
        body.addView(preview, previewParams);
        ScrollView settingsScroll = new ScrollView(app);
        settingsScroll.setFillViewport(false);
        settingsScroll.addView(body);
        int available = getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels;
        settingsPanel.addView(settingsScroll, new LinearLayout.LayoutParams(-1,
                Math.min(Ui.dp(app, 740), Math.max(Ui.dp(app, 180), available - stableTopInset - Ui.dp(app, 48)))));
    }

    private View stepButton(String label, View.OnClickListener click) {
        TextView button = Ui.bold(app, label, 18f, settings.ink());
        button.setGravity(Gravity.CENTER);
        button.setBackground(Ui.circle(app, Theme.alpha(settings.ink(), 0.06f)));
        button.setClickable(true);
        button.setFocusable(true);
        button.setContentDescription("减".equals(label) ? "减小字号" : "增大字号");
        button.setOnClickListener(click);
        Ui.installPress(button, false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(Ui.dp(app, 42), Ui.dp(app, 48));
        button.setLayoutParams(params);
        return button;
    }

    private View settingsDivider() {
        View line = new View(app);
        line.setBackgroundColor(settings.line());
        line.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(app, 0.5f))));
        return line;
    }

    private void changeFontSize(int delta) {
        int next = Math.max(15, Math.min(26, settings.fontSizeSp + delta));
        if (next == settings.fontSizeSp) return;
        settings.fontSizeSp = next;
        state.setReaderSettings(settings);
        renderChapterPreservingScroll();
        renderSettings();
    }

    private void applyReaderTheme() {
        state.setReaderSettings(settings);
        setBackgroundColor(settings.background());
        if (scroll != null) scroll.setBackgroundColor(settings.background());
        if (topChrome != null) topChrome.setBackgroundColor(settings.background());
        if (bottomChrome != null) bottomChrome.setBackgroundColor(settings.background());
        if (drawerPanel != null) drawerPanel.setBackgroundColor(settings.background());
        if (bottomRow != null) {
            bottomChrome.removeView(bottomRow);
            bottomRow = buildBottomContent();
            bottomChrome.addView(bottomRow, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, Ui.dp(app, 56) + stableBottomInset,
                    Gravity.BOTTOM));
        }
        rebuildTopChromeContent();
        if (topTitle != null) topTitle.setTextColor(settings.secondaryInk());
        if (progressLine != null) progressLine.setColors(settings.line(), readerAccent());
        renderChapterPreservingScroll();
        refreshChromeLabels();
        app.applyReaderSystemBars(settings.isNight(), true);
        if (settingsOpen) renderSettings();
        if (drawerOpen) renderDrawerList();
    }

    private void rebuildTopChromeContent() {
        if (topChrome == null) return;
        for (int i = topChrome.getChildCount() - 1; i >= 0; i--) {
            View child = topChrome.getChildAt(i);
            if (child instanceof LinearLayout) topChrome.removeViewAt(i);
        }
        LinearLayout row = Ui.row(app);
        row.setPadding(Ui.dp(app, 4), stableTopInset, Ui.dp(app, 4), 0);
        topChrome.addView(row, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        row.addView(readerIcon(Glyph.Type.BACK, "退出阅读", v -> closeReader()));
        topTitle = Ui.sansMedium(app, book.title, 13f, settings.secondaryInk());
        topTitle.setGravity(Gravity.CENTER_VERTICAL);
        topTitle.setSingleLine(true);
        topTitle.setEllipsize(TextUtils.TruncateAt.END);
        topTitle.setPadding(Ui.dp(app, 2), 0, Ui.dp(app, 2), 0);
        row.addView(topTitle, new LinearLayout.LayoutParams(0, Ui.dp(app, 48), 1f));
        bookmarkIcon = new Glyph.IconView(app, Glyph.Type.BOOKMARK, 21f, settings.ink(), 1.8f, false);
        row.addView(readerIcon(bookmarkIcon, "书签", v -> toggleBookmark()));
        row.addView(readerIcon(Glyph.Type.TOC, "目录", v -> openDrawer()));
        row.addView(readerIcon(Glyph.Type.SLIDERS, "阅读设置", v -> openSettings()));
        updateBookmarkIcon();
        refreshChromeLabels();
    }

    private void renderChapterPreservingScroll() {
        float fraction = computeFraction();
        pendingFraction = fraction;
        if (loading) {
            renderLoading();
        } else if (error) {
            renderError(errorMessage);
        } else if (chapterText != null) {
            renderArticle();
        } else {
            renderLoading();
        }
        applyArticlePadding();
    }

    private int readerAccent() {
        return settings.isNight() ? 0xFFD8F455 : 0xFF6C7B00;
    }

    // ---- Session --------------------------------------------------------

    public void resumeSession() {
        if (!sessionActive) {
            sessionStarted = SystemClock.elapsedRealtime();
            sessionActive = true;
        }
    }

    public void pauseSession() {
        if (!sessionActive) return;
        long seconds = (SystemClock.elapsedRealtime() - sessionStarted) / 1000L;
        sessionActive = false;
        if (seconds >= 5) state.recordReadingSeconds(seconds);
    }

    public void finishSession() {
        removeCallbacks(clockTick);
        pauseSession();
        savePositionNow();
    }
}
