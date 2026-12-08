package com.shiyue.reader;

import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ScrollView;
import org.json.JSONObject;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Source-provided discovery lists, loaded independently for each section. */
public final class DiscoverScreen extends Screen {
    private static final ExecutorService WORKERS = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private final List<Future<?>> pending = new ArrayList<>();
    private LinearLayout tabs;
    private LinearLayout results;
    private ScrollView scroll;
    private String selectedId;
    private int generation;

    public DiscoverScreen(MainActivity app) { super(app); }
    @Override public int navId() { return NavBars.DISCOVER; }
    @Override protected void build() {
        LinearLayout page = pageColumn();
        scroll = Ui.scroll(app, theme);
        scroll.addView(page);
        addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        page(page, 22, 36);
        LinearLayout header = Ui.row(app);
        header.addView(Ui.black(app, "发现", app.isExpanded ? 46f : 38f, theme.ink),
                new LinearLayout.LayoutParams(0, -2, 1f));
        header.addView(Ui.iconButton(app, theme, Glyph.Type.SEARCH, 22f, "搜索",
                v -> app.switchTab(NavBars.SEARCH)));
        header.addView(Ui.button(app, theme, "刷新", Ui.ButtonStyle.SECONDARY, v -> reload()));
        page.addView(header);
        HorizontalScrollView tabScroll = Ui.horizontalScroll(app);
        tabs = Ui.row(app);
        tabs.setPadding(0, Ui.dp(app, 20), 0, Ui.dp(app, 12));
        tabScroll.addView(tabs);
        page.addView(tabScroll);
        page.addView(Ui.divider(app, theme.line));
        results = Ui.column(app);
        results.setPadding(0, Ui.dp(app, 18), 0, 0);
        page.addView(results);
    }
    @Override public void onShown() { reload(); }
    @Override protected void onDetachedFromWindow() {
        cancelLoads();
        super.onDetachedFromWindow();
    }
    private void cancelLoads() {
        generation++;
        for (Future<?> task : pending) task.cancel(true);
        pending.clear();
    }
    private void reload() {
        if (results == null) return;
        cancelLoads();
        tabs.removeAllViews();
        results.removeAllViews();
        List<Source> sources = state.enabledSources();
        Source selected = null;
        for (Source source : sources) if (source.id.equals(selectedId)) selected = source;
        if (selected == null && !sources.isEmpty()) selected = sources.get(0);
        if (selected == null) {
            selectedId = null;
            results.addView(Widgets.emptyState(app, Glyph.Type.BOOK_OPEN, "还没有启用的书源",
                    "添加支持推荐或热门榜单的书源，即可在这里浏览。", "去添加书源", () -> app.openSources()));
            return;
        }
        selectedId = selected.id;
        for (Source source : sources) {
            TextView tab = Ui.chip(app, theme, source.name, source.id.equals(selectedId));
            tab.setSelected(source.id.equals(selectedId));
            tab.setOnClickListener(v -> { selectedId = source.id; reload(); scroll.smoothScrollTo(0, 0); });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, Ui.dp(app, 44));
            params.rightMargin = Ui.dp(app, 8);
            tabs.addView(tab, params);
            if (source.id.equals(selectedId)) tab.post(() -> tabScrollTo(tab));
        }
        List<JSONObject> sections = SourceEngine.exploreSections(selected);
        if (sections.isEmpty()) {
            results.addView(Widgets.emptyState(app, Glyph.Type.BOOK_OPEN, "这个书源暂未提供推荐榜单",
                    "可切换其他书源，或更新该书源以获取推荐内容。", "管理书源", () -> app.openSources()));
            return;
        }
        for (JSONObject section : sections) new Section(selected, section).load();
    }
    private void tabScrollTo(View tab) {
        if (tab.getParent() != tabs) return;
        HorizontalScrollView host = (HorizontalScrollView) tabs.getParent();
        host.smoothScrollTo(Math.max(0, tab.getLeft() - host.getWidth() / 2 + tab.getWidth() / 2), 0);
    }
    private final class Section {
        final Source source;
        final JSONObject rule;
        final LinearLayout books;
        final LinearLayout footer;
        final Set<String> seen = new HashSet<>();
        final int token = generation;
        int nextPage = 1;
        boolean loading;
        Section(Source source, JSONObject rule) {
            this.source = source;
            this.rule = rule;
            TextView title = Ui.bold(app, rule.optString("title", "热门"), 22f, theme.ink);
            title.setPadding(0, Ui.dp(app, 12), 0, Ui.dp(app, 8));
            results.addView(title);
            books = Ui.column(app);
            footer = Ui.column(app);
            footer.setPadding(0, Ui.dp(app, 8), 0, Ui.dp(app, 20));
            results.addView(books);
            results.addView(footer);
        }
        void load() {
            if (loading || token != generation) return;
            loading = true;
            footer.removeAllViews();
            footer.addView(Ui.sans(app, "正在加载…", 13f, theme.ink2));
            final int page = nextPage;
            pending.add(WORKERS.submit(() -> {
                try {
                    SourceEngine.SearchResult response = SourceEngine.explore(source, rule, page);
                    MAIN.post(() -> {
                        if (token != generation) return;
                        loading = false;
                        footer.removeAllViews();
                        int added = 0;
                        for (Book book : response.books) if (seen.add(book.bookUrl)) {
                            books.addView(Widgets.bookRow(app, book, false));
                            added++;
                        }
                        nextPage = page + 1;
                        boolean paged = rule.optString("url").matches("(?s).*\\{\\{\\s*page\\s*\\}\\}.*");
                        if (added > 0 && paged) {
                            footer.addView(Ui.button(app, theme, "加载更多", Ui.ButtonStyle.SECONDARY, v -> load()));
                        } else {
                            footer.addView(Ui.sans(app, seen.isEmpty() ? "该栏目暂时没有书籍" : "已显示全部推荐", 12f, theme.ink2));
                        }
                    });
                } catch (Exception error) {
                    MAIN.post(() -> {
                        if (token != generation) return;
                        loading = false;
                        footer.removeAllViews();
                        footer.addView(Ui.sans(app, "加载失败：" + error.getMessage(), 13f, theme.ink2));
                        footer.addView(Ui.button(app, theme, "重试", Ui.ButtonStyle.SECONDARY, v -> load()));
                    });
                }
            }));
        }
    }
}