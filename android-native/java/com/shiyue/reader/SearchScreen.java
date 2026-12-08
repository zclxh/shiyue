package com.shiyue.reader;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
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

/** Search runs locally first, then fans out to enabled sources. Failures stay visible. */
public final class SearchScreen extends Screen {
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ScrollView scroller;
    private LinearLayout page;
    private EditText input;
    private FrameLayout clearHost;
    private LinearLayout idleHost;
    private LinearLayout resultsHost;
    private TextView summary;
    private TextView clearRecent;
    private int searchToken;
    private boolean firstShown = true;
    private final List<Book> localResults = new ArrayList<>();
    private final List<Book> importedResults = new ArrayList<>();
    private final Map<String, RemoteState> remoteStates = new LinkedHashMap<>();
    private String query = "";

    public SearchScreen(MainActivity app) {
        super(app);
    }

    @Override
    public int navId() {
        return NavBars.SEARCH;
    }

    @Override
    protected int maxContentWidth() {
        return Ui.dp(app, app.isExpanded ? 700 : 760);
    }

    @Override
    protected void build() {
        scroller = Ui.scroll(app, theme);
        page = pageColumn();
        scroller.addView(page, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        addView(scroller, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        page(page, 22, 40);

        TextView heading = Ui.black(app, "搜索", app.isExpanded ? 46f : 38f, theme.ink);
        heading.setLetterSpacing(-0.035f);
        LinearLayout header = Ui.row(app);
        header.addView(heading, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(Ui.button(app, theme, "书源管理", Ui.ButtonStyle.SECONDARY,
                v -> app.openSources()));
        page.addView(header);

        LinearLayout inputRow = Ui.row(app);
        inputRow.setBackground(Ui.outlined(app, theme.surface, theme.lineStrong, 1.2f, 18));
        inputRow.setMinimumHeight(Ui.dp(app, 56));
        inputRow.setPadding(Ui.dp(app, 16), 0, Ui.dp(app, 6), 0);
        Glyph.IconView searchIcon = new Glyph.IconView(app, Glyph.Type.SEARCH, 20f, theme.ink3, 1.8f, false);
        inputRow.addView(searchIcon);
        input = new EditText(app);
        input.setSingleLine(true);
        input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f);
        input.setTextColor(theme.ink);
        input.setHintTextColor(theme.ink3);
        input.setHint("书名、作者，或一句记得的话");
        input.setTypeface(theme.sans);
        input.setBackgroundColor(Color.TRANSPARENT);
        input.setPadding(Ui.dp(app, 12), 0, Ui.dp(app, 6), 0);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setIncludeFontPadding(false);
        input.setOnFocusChangeListener((v, focused) -> inputRow.setBackground(
                Ui.outlined(app, theme.surface, focused ? theme.accentInk : theme.lineStrong,
                        focused ? 1.8f : 1.2f, 18)));
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(0, Ui.dp(app, 56), 1f);
        inputRow.addView(input, inputParams);
        clearHost = new FrameLayout(app);
        Glyph.IconView clear = new Glyph.IconView(app, Glyph.Type.CLOSE, 17f, theme.ink2, 1.8f, false);
        clearHost.addView(clear, new FrameLayout.LayoutParams(Ui.dp(app, 18), Ui.dp(app, 18), Gravity.CENTER));
        clearHost.setMinimumWidth(Ui.dp(app, 44));
        clearHost.setMinimumHeight(Ui.dp(app, 48));
        clearHost.setClickable(true);
        clearHost.setFocusable(true);
        clearHost.setContentDescription("清空搜索");
        clearHost.setOnClickListener(v -> {
            input.setText("");
            input.requestFocus();
            MainActivity.showKeyboard(input);
        });
        clearHost.setVisibility(View.GONE);
        inputRow.addView(clearHost, new LinearLayout.LayoutParams(Ui.dp(app, 44), Ui.dp(app, 48)));
        LinearLayout.LayoutParams inputRowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(app, 56));
        inputRowParams.topMargin = Ui.dp(app, 20);
        page.addView(inputRow, inputRowParams);

        TextView helper = Ui.sans(app, "搜索本地导入的书籍和已启用的自定义书源。",
                12f, theme.ink2);
        helper.setPadding(0, Ui.dp(app, 10), 0, 0);
        page.addView(helper);

        idleHost = Ui.column(app);
        LinearLayout.LayoutParams idleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        idleParams.topMargin = Ui.dp(app, 30);
        page.addView(idleHost, idleParams);
        renderIdle();

        resultsHost = Ui.column(app);
        LinearLayout.LayoutParams resultParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        resultParams.topMargin = Ui.dp(app, 22);
        page.addView(resultsHost, resultParams);

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                clearHost.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                scheduleSearch(s.toString());
            }
        });
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                String value = input.getText().toString().trim();
                if (!value.isEmpty()) {
                    state.rememberSearch(value);
                    renderIdle();
                }
                runSearch(value);
                MainActivity.hideKeyboard(input);
                input.clearFocus();
                return true;
            }
            return false;
        });
    }

    @Override
    public void onShown() {
        if (firstShown) {
            firstShown = false;
            if (input != null) {
                input.postDelayed(() -> {
                    if (!isAttachedToWindow() || app.currentScreen() != this) return;
                    input.requestFocus();
                    MainActivity.showKeyboard(input);
                }, 260);
            }
        }
        renderIdle();
    }

    @Override
    public boolean onBack() {
        if (input != null && input.hasFocus()) {
            input.clearFocus();
            MainActivity.hideKeyboard(input);
            return true;
        }
        return false;
    }

    private void renderIdle() {
        if (idleHost == null) return;
        idleHost.removeAllViews();
        List<String> recent = state.recentSearches();
        if (!recent.isEmpty()) {
            LinearLayout header = Ui.row(app);
            TextView label = Ui.bold(app, "最近搜过", 18f, theme.ink);
            header.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            clearRecent = Ui.sansMedium(app, "清空", 12f, theme.ink2);
            clearRecent.setGravity(Gravity.CENTER);
            clearRecent.setMinHeight(Ui.dp(app, 44));
            clearRecent.setPadding(Ui.dp(app, 10), 0, 0, 0);
            clearRecent.setClickable(true);
            clearRecent.setOnClickListener(v -> {
                state.clearRecentSearches();
                renderIdle();
            });
            header.addView(clearRecent);
            idleHost.addView(header);
            HorizontalScrollView scroll = Ui.horizontalScroll(app);
            LinearLayout row = Ui.row(app);
            for (String term : recent) {
                TextView chip = Ui.chip(app, theme, term, false);
                chip.setContentDescription("搜索 " + term);
                chip.setOnClickListener(v -> submitQuery(term));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(app, 44));
                params.rightMargin = Ui.dp(app, 8);
                row.addView(chip, params);
            }
            scroll.addView(row);
            LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            scrollParams.topMargin = Ui.dp(app, 8);
            idleHost.addView(scroll, scrollParams);
        }

    }

    private void submitQuery(String value) {
        input.setText(value);
        input.setSelection(value.length());
        state.rememberSearch(value);
        renderIdle();
        runSearch(value);
        BaseHideKeyboard(input);
    }

    private void BaseHideKeyboard(View view) {
        MainActivity.hideKeyboard(view);
    }

    private void scheduleSearch(String value) {
        final int token = ++searchToken;
        final String clean = value.trim();
        if (clean.isEmpty()) {
            query = "";
            localResults.clear();
            importedResults.clear();
            remoteStates.clear();
            if (resultsHost != null) resultsHost.removeAllViews();
            if (idleHost != null) idleHost.setVisibility(View.VISIBLE);
            return;
        }
        if (idleHost != null) idleHost.setVisibility(View.GONE);
        // Local feedback is instant; remote results land later.
        MAIN.postDelayed(() -> {
            if (token != searchToken) return;
            runSearch(clean);
        }, 160);
    }

    private void runSearch(String value) {
        String clean = value == null ? "" : value.trim();
        if (clean.isEmpty()) return;
        query = clean;
        int token = ++searchToken;
        localResults.clear();
        importedResults.clear();
        importedResults.addAll(state.searchImported(clean));
        remoteStates.clear();
        for (Source source : state.enabledSources()) {
            RemoteState rs = new RemoteState(source);
            rs.loading = true;
            remoteStates.put(source.id, rs);
        }
        renderResults();
        for (Source source : state.enabledSources()) {
            final String sourceId = source.id;
            EXECUTOR.submit(() -> {
                RemoteState next = new RemoteState(source);
                try {
                    SourceEngine.SearchResult result = SourceEngine.search(source, clean);
                    next.books.addAll(result.books);
                    next.elapsed = result.elapsedMs;
                    next.loading = false;
                } catch (Exception error) {
                    next.loading = false;
                    next.error = error.getMessage() == null ? "搜索失败" : error.getMessage();
                }
                MAIN.post(() -> {
                    if (token != searchToken) return;
                    remoteStates.put(sourceId, next);
                    renderResults();
                });
            });
        }
    }

    private void renderResults() {
        if (resultsHost == null) return;
        resultsHost.removeAllViews();
        boolean anyRemoteLoading = false;
        int remoteCount = 0;
        int loadingCount = 0;
        int failures = 0;
        List<RemoteState> states = new ArrayList<>(remoteStates.values());
        for (RemoteState rs : states) {
            if (rs.loading) {
                anyRemoteLoading = true;
                loadingCount++;
            }
            remoteCount += rs.books.size();
            if (rs.error != null) failures++;
        }
        int total = localResults.size() + importedResults.size() + remoteCount;
        TextView summary = Ui.sansMedium(app, builtSummary(total, anyRemoteLoading, loadingCount, states.size(), failures),
                12f, theme.ink2);
        resultsHost.addView(summary);
        if (!importedResults.isEmpty()) {
            LinearLayout group = Ui.column(app);
            group.addView(groupHeader("本地导入", "TXT / EPUB · 离线", theme.deep, "导", false));
            for (Book book : importedResults) {
                group.addView(Widgets.bookRow(app, book, false));
                group.addView(Ui.divider(app, theme.line));
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.topMargin = Ui.dp(app, 12);
            resultsHost.addView(group, params);
        }
        for (RemoteState rs : states) {
            LinearLayout group = Ui.column(app);
            LinearLayout header = groupHeader(rs.source.name,
                    rs.loading ? "搜索中" : rs.error != null ? "连接失败" : rs.books.size() + " 个结果",
                    rs.source.legacy ? theme.surfaceAlt : theme.deep, rs.source.icon, true);
            group.addView(header);
            if (rs.loading) {
                LinearLayout loading = Ui.row(app);
                loading.setPadding(0, Ui.dp(app, 12), 0, Ui.dp(app, 12));
                ProgressBar bar = new ProgressBar(app);
                bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(theme.accentInk));
                loading.addView(bar, new LinearLayout.LayoutParams(Ui.dp(app, 18), Ui.dp(app, 18)));
                TextView label = Ui.sans(app, "正在搜索… 0s", 12f, theme.ink2);
                label.setPadding(Ui.dp(app, 8), 0, 0, 0);
                loading.addView(label);
                group.addView(loading);
            } else if (rs.error != null) {
                LinearLayout error = Ui.row(app);
                error.setPadding(0, Ui.dp(app, 10), 0, Ui.dp(app, 12));
                TextView message = Ui.sans(app, rs.error, 12f, theme.danger, 1.45f);
                error.addView(message, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                TextView retry = Ui.chip(app, theme, "重试", false);
                retry.setOnClickListener(v -> retrySource(rs.source));
                error.addView(retry);
                group.addView(error);
            } else if (rs.books.isEmpty()) {
                TextView empty = Ui.sans(app, "这个书源没有匹配结果。", 12f, theme.ink2);
                empty.setPadding(0, Ui.dp(app, 10), 0, Ui.dp(app, 12));
                group.addView(empty);
            } else {
                for (Book book : rs.books) {
                    group.addView(Widgets.bookRow(app, book, true));
                    group.addView(Ui.divider(app, theme.line));
                }
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.topMargin = Ui.dp(app, 18);
            resultsHost.addView(group, params);
        }
        if (states.isEmpty() && localResults.isEmpty() && importedResults.isEmpty()) {
            resultsHost.addView(Widgets.emptyState(app, Glyph.Type.LINK, "还没有可搜的书源",
                    "没有找到相关书籍。请导入本地书籍或添加书源，再试一次。", "管理书源", () -> app.openSources()));
        } else if (!anyRemoteLoading && total == 0 && failures == 0) {
            resultsHost.addView(Widgets.emptyState(app, Glyph.Type.SEARCH, "没有找到",
                    "换一个关键词，或者去书源里多接一个来源。", "清空搜索", () -> input.setText("")));
        }
    }

    private String builtSummary(int total, boolean loading, int loadingCount, int sources, int failures) {
        if (loading) return "找到 " + total + " 本，仍在搜索 " + loadingCount + " 个书源…";
        String text = "找到 " + total + " 本";
        if (sources > 0) text += " · " + sources + " 个书源";
        if (failures > 0) text += " · " + failures + " 个失败";
        return text;
    }

    private LinearLayout groupHeader(String name, String status, int iconColor, String iconText, boolean remote) {
        LinearLayout header = Ui.row(app);
        header.setPadding(0, Ui.dp(app, 10), 0, Ui.dp(app, 8));
        FrameLayout icon = new FrameLayout(app);
        icon.setBackground(Ui.rounded(app, iconColor, 9));
        TextView initial = Ui.bold(app, iconText, 12f,
                iconColor == theme.accent ? theme.onAccent : theme.onDeep);
        initial.setGravity(Gravity.CENTER);
        icon.addView(initial, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        header.addView(icon, new LinearLayout.LayoutParams(Ui.dp(app, 26), Ui.dp(app, 26)));
        TextView title = Ui.bold(app, name, 15f, theme.ink);
        title.setPadding(Ui.dp(app, 9), 0, 0, 0);
        header.addView(title);
        TextView statusView = Ui.sans(app, status, 11f, theme.ink2);
        statusView.setPadding(Ui.dp(app, 8), Ui.dp(app, 2), 0, 0);
        header.addView(statusView);
        if (remote) {
            View spacer = new View(app);
            header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
            TextView manage = Ui.sansMedium(app, "书源", 11f, theme.ink2);
            manage.setClickable(true);
            manage.setOnClickListener(v -> app.openSources());
            header.addView(manage);
        }
        return header;
    }

    private void retrySource(Source source) {
        final String q = query;
        if (q.isEmpty()) return;
        RemoteState loading = new RemoteState(source);
        loading.loading = true;
        remoteStates.put(source.id, loading);
        renderResults();
        final int token = searchToken;
        EXECUTOR.submit(() -> {
            RemoteState next = new RemoteState(source);
            try {
                SourceEngine.SearchResult result = SourceEngine.search(source, q);
                next.books.addAll(result.books);
                next.elapsed = result.elapsedMs;
                next.loading = false;
            } catch (Exception error) {
                next.loading = false;
                next.error = error.getMessage() == null ? "搜索失败" : error.getMessage();
            }
            MAIN.post(() -> {
                if (token != searchToken) return;
                remoteStates.put(source.id, next);
                renderResults();
            });
        });
    }

    private static final class RemoteState {
        final Source source;
        boolean loading;
        String error;
        long elapsed;
        final List<Book> books = new ArrayList<>();

        RemoteState(Source source) {
            this.source = source;
        }
    }
}
