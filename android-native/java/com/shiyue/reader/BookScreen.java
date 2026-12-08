package com.shiyue.reader;

import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Book detail. Local books are instant; remote books load their TOC without leaving the screen. */
public final class BookScreen extends Screen {
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Book book;
    private ScrollView scroller;
    private LinearLayout page;
    private TextView primaryLabel;
    private TextView shelfLabel;
    private LinearLayout progressHost;
    private boolean loading;
    private String error;
    private boolean showAllChapters;

    public BookScreen(MainActivity app, Book book) {
        super(app);
        this.book = book;
    }

    public Book book() {
        return book;
    }

    @Override
    public int navId() {
        return app.currentTabId();
    }

    @Override
    protected void build() {
        scroller = Ui.scroll(app, theme);
        page = pageColumn();
        scroller.addView(page, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        addView(scroller, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        page(page, 8, 44);
        renderPage();
        if (!book.local && !book.hasChapters()) {
            loadRemoteForce();
        }
    }

    @Override
    public void onShown() {
        if (book != null && book.hasChapters() && !loading) {
            refreshActions();
        }
    }

    private void renderPage() {
        if (page == null) return;
        page.removeAllViews();
        addTopBar();
        addHero();
        addActions();
        addMeta();
        if (loading) {
            addLoading();
            return;
        }
        if (error != null) {
            addError();
            return;
        }
        if (!book.hasChapters()) {
            addLoading();
            return;
        }
        if (app.isWide) {
            LinearLayout row = Ui.row(app);
            row.setGravity(Gravity.TOP);
            LinearLayout left = Ui.column(app);
            LinearLayout right = Ui.column(app);
            right.setPadding(Ui.dp(app, 40), 0, 0, 0);
            addAbout(left);
            addChapters(right);
            row.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(right, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowParams.topMargin = Ui.dp(app, 36);
            page.addView(row, rowParams);
        } else {
            addAbout(page);
            addChapters(page);
        }
        addSourceNote();
        if (book.imported) addImportedNote();
    }

    private void addTopBar() {
        LinearLayout row = Ui.row(app);
        row.setMinimumHeight(Ui.dp(app, 52));
        FrameLayout back = Ui.iconButton(app, theme, Glyph.Type.BACK, 22f, "返回", v -> app.back());
        row.addView(back);
        LinearLayout copy = Ui.column(app);
        copy.setPadding(Ui.dp(app, 6), 0, 0, 0);
        TextView label = Ui.sansMedium(app, book.sourceName, 12f, theme.ink2);
        copy.addView(label);
        if (book.imported) {
            TextView host = Ui.sans(app, "本地文件 · 只在这台设备", 10f, theme.ink3);
            host.setPadding(0, Ui.dp(app, 2), 0, 0);
            copy.addView(host);
        } else if (!book.local) {
            TextView host = Ui.sans(app, "外部书源 · 规则解析", 10f, theme.ink3);
            host.setPadding(0, Ui.dp(app, 2), 0, 0);
            copy.addView(host);
        }
        row.addView(copy, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (!book.local) {
            FrameLayout more = Ui.iconButton(app, theme, Glyph.Type.REFRESH, 20f, "刷新目录", v -> {
                if (!loading) loadRemoteForce();
            });
            row.addView(more);
        }
        page.addView(row);
    }

    private void addHero() {
        int[] palette = CoverView.paletteFor(book);
        int bg = palette[0];
        int fg = palette[1];
        int accent = palette[2];
        FrameLayout hero = new FrameLayout(app);
        hero.setBackground(Ui.rounded(app, bg, 26));
        hero.setClipToOutline(true);
        LinearLayout.LayoutParams heroParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(app, app.isExpanded ? 348 : 286));
        heroParams.topMargin = Ui.dp(app, 6);
        page.addView(hero, heroParams);

        TextView watermark = Ui.black(app, book.title.substring(0, 1),
                app.isExpanded ? 260f : 210f, fg);
        watermark.setAlpha(0.10f);
        watermark.setGravity(Gravity.TOP | Gravity.END);
        FrameLayout.LayoutParams markParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        markParams.topMargin = Ui.dp(app, -22);
        markParams.rightMargin = Ui.dp(app, -10);
        hero.addView(watermark, markParams);

        View circle = new View(app);
        circle.setBackground(Ui.circle(app, accent));
        FrameLayout.LayoutParams circleParams = new FrameLayout.LayoutParams(
                Ui.dp(app, app.isExpanded ? 170 : 128), Ui.dp(app, app.isExpanded ? 170 : 128));
        circleParams.leftMargin = Ui.dp(app, app.isExpanded ? 280 : 150);
        circleParams.topMargin = Ui.dp(app, app.isExpanded ? 48 : 36);
        hero.addView(circle, circleParams);

        TextView source = Ui.sansMedium(app,
                book.imported ? "本地导入 · " + book.era
                        : book.local ? (book.category + " · " + book.era) : book.sourceName,
                10.5f, fg);
        source.setAlpha(0.7f);
        FrameLayout.LayoutParams sourceParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        sourceParams.leftMargin = Ui.dp(app, 22);
        sourceParams.topMargin = Ui.dp(app, 20);
        hero.addView(source, sourceParams);

        CoverView cover = new CoverView(app);
        cover.setBook(book);
        FrameLayout.LayoutParams coverParams = new FrameLayout.LayoutParams(
                Ui.dp(app, app.isExpanded ? 164 : 116), Ui.dp(app, app.isExpanded ? 218 : 154),
                Gravity.START | Gravity.BOTTOM);
        coverParams.leftMargin = Ui.dp(app, 22);
        coverParams.bottomMargin = Ui.dp(app, 22);
        cover.setElevation(Ui.dp(app, 10));
        hero.addView(cover, coverParams);

        LinearLayout copy = Ui.column(app);
        FrameLayout.LayoutParams copyParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.BOTTOM);
        copyParams.leftMargin = Ui.dp(app, app.isExpanded ? 214 : 158);
        copyParams.rightMargin = Ui.dp(app, 18);
        copyParams.bottomMargin = Ui.dp(app, 22);
        hero.addView(copy, copyParams);
        TextView author = Ui.sansMedium(app, book.author, 12f, fg);
        author.setAlpha(0.72f);
        copy.addView(author);
        TextView title = Ui.black(app, book.title, app.isExpanded ? 38f : 27f, fg);
        title.setMaxLines(3);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLineSpacing(0f, 1.04f);
        title.setLetterSpacing(-0.03f);
        title.setPadding(0, Ui.dp(app, 5), 0, 0);
        copy.addView(title);
        String meta = book.hasChapters() ? book.chapters.size() + " 章 · " + book.readingTimeLabel() : "正在获取目录";
        TextView metaView = Ui.sansMedium(app, meta, 11f, fg);
        metaView.setAlpha(0.66f);
        metaView.setPadding(0, Ui.dp(app, 7), 0, 0);
        copy.addView(metaView);
        Ui.setAccessibilityHeading(title, true);
    }

    private void addActions() {
        LinearLayout row = Ui.row(app);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = Ui.dp(app, 18);
        page.addView(row, rowParams);

        String label;
        Progress progress = state.progress(book);
        if (loading) label = "加载目录中";
        else if (error != null) label = "重新获取";
        else if (progress != null && !progress.finished) label = "继续阅读";
        else if (progress != null && progress.finished) label = "再读一遍";
        else label = "开始阅读";
        TextView primary = Ui.button(app, theme, label, Ui.ButtonStyle.PRIMARY, v -> {
            if (error != null || (!book.hasChapters() && !book.local)) {
                loadRemoteForce();
                return;
            }
            int chapter = progress == null || progress.finished ? 0
                    : Math.min(progress.chapterIndex, Math.max(0, book.chapters.size() - 1));
            float fraction = progress == null || progress.finished ? 0 : progress.chapterProgress;
            state.addToShelf(book);
            app.openReader(book, chapter, fraction);
        });
        primaryLabel = primary;
        primary.setEnabled(!loading);
        row.addView(primary, new LinearLayout.LayoutParams(0, Ui.dp(app, 52), 1f));

        boolean onShelf = state.isOnShelf(book);
        shelfLabel = Ui.button(app, theme, onShelf ? "已在书架" : "加入书架", Ui.ButtonStyle.SECONDARY,
                v -> {
                    if (state.isOnShelf(book)) {
                        state.removeFromShelf(book.key);
                        app.showSnackbar("已移出书架", "撤销", () -> state.addToShelf(book));
                    } else {
                        state.addToShelf(book);
                        app.showSnackbar("已加入书架");
                    }
                    renderPage();
                });
        LinearLayout.LayoutParams shelfParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(app, 52));
        shelfParams.leftMargin = Ui.dp(app, 10);
        row.addView(shelfLabel, shelfParams);

        progressHost = Ui.column(app);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        progressParams.topMargin = Ui.dp(app, 14);
        page.addView(progressHost, progressParams);
        refreshProgressLine();
    }

    private void refreshProgressLine() {
        if (progressHost == null) return;
        progressHost.removeAllViews();
        Progress progress = state.progress(book);
        if (progress == null) return;
        LinearLayout row = Ui.row(app);
        TextView label = Ui.sansMedium(app, progress.finished ? "已读完"
                : progress.percent(book) + "% · " + Widgets.progressLine(state, book), 12f, theme.ink2);
        row.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView percent = Ui.bold(app, progress.percent(book) + "%", 12f, theme.ink);
        row.addView(percent);
        progressHost.addView(row);
        ProgressLine line = new ProgressLine(app, theme.line, theme.accentInk, 3);
        line.setProgress(progress.overall(book), false);
        LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(app, 6));
        lineParams.topMargin = Ui.dp(app, 7);
        progressHost.addView(line, lineParams);
    }

    private void refreshActions() {
        if (primaryLabel == null) return;
        Progress progress = state.progress(book);
        String label;
        if (progress != null && !progress.finished) label = "继续阅读";
        else if (progress != null && progress.finished) label = "再读一遍";
        else label = "开始阅读";
        primaryLabel.setText(label);
        boolean onShelf = state.isOnShelf(book);
        if (shelfLabel != null) shelfLabel.setText(onShelf ? "已在书架" : "加入书架");
        refreshProgressLine();
    }

    private void addMeta() {
        if (!book.hasChapters() || loading || error != null) return;
        LinearLayout row = Ui.row(app);
        row.setPadding(0, Ui.dp(app, 20), 0, Ui.dp(app, 20));
        addMetaCell(row, "章节", String.valueOf(book.chapters.size()));
        addMetaCell(row, "字数", formatWords(book.wordCount()));
        addMetaCell(row, "阅读", book.readingTimeLabel().replace("约 ", ""));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dp(app, 20);
        page.addView(row, params);
        page.addView(Ui.divider(app, theme.line));
    }

    private void addMetaCell(LinearLayout row, String label, String value) {
        LinearLayout cell = Ui.column(app);
        TextView valueView = Ui.bold(app, value, 18f, theme.ink);
        TextView labelView = Ui.sans(app, label, 11f, theme.ink2);
        labelView.setPadding(0, Ui.dp(app, 3), 0, 0);
        cell.addView(valueView);
        cell.addView(labelView);
        row.addView(cell, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void addAbout(LinearLayout parent) {
        LinearLayout section = Ui.column(app);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dp(app, 30);
        parent.addView(section, params);
        TextView heading = Ui.bold(app, "这本书", 22f, theme.ink);
        heading.setLetterSpacing(-0.02f);
        section.addView(heading);
        String text = book.intro == null || book.intro.isEmpty() ? book.blurb : book.intro;
        if (text == null || text.isEmpty()) text = "这个书源没有提供简介。";
        TextView intro = Ui.sans(app, text, 15.5f, theme.ink, 1.75f);
        intro.setTextIsSelectable(true);
        intro.setPadding(0, Ui.dp(app, 12), 0, 0);
        section.addView(intro);
        if (!book.tags.isEmpty()) {
            LinearLayout tags = Ui.row(app);
            tags.setGravity(Gravity.TOP);
            for (String tag : book.tags) {
                View chip = Widgets.tag(app, theme, tag);
                LinearLayout.LayoutParams tagParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                tagParams.rightMargin = Ui.dp(app, 7);
                tagParams.topMargin = Ui.dp(app, 8);
                tags.addView(chip, tagParams);
            }
            section.addView(tags, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        if (book.quote != null && !book.quote.isEmpty()) {
            LinearLayout quoteBlock = Ui.column(app);
            quoteBlock.setPadding(0, Ui.dp(app, 30), 0, 0);
            TextView quote = Ui.serif(app, "“" + book.quote + "”", 24f, theme.ink, 1.5f);
            quote.setLetterSpacing(-0.01f);
            quoteBlock.addView(quote);
            TextView byline = Ui.sansMedium(app, "《" + book.title + "》", 11f, theme.ink2);
            byline.setPadding(0, Ui.dp(app, 10), 0, 0);
            quoteBlock.addView(byline);
            section.addView(quoteBlock);
        }
    }

    private void addChapters(LinearLayout parent) {
        LinearLayout section = Ui.column(app);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = app.isExpanded ? 30 : Ui.dp(app, 36);
        parent.addView(section, params);
        LinearLayout header = Ui.row(app);
        TextView heading = Ui.bold(app, "目录", 22f, theme.ink);
        header.addView(heading, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView count = Ui.sansMedium(app, book.chapters.size() + " 章", 12f, theme.ink2);
        header.addView(count);
        section.addView(header);
        section.addView(Ui.divider(app, theme.line), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(app, 0.5f))));
        Progress progress = state.progress(book);
        int shown = showAllChapters ? book.chapters.size() : Math.min(book.chapters.size(), 200);
        for (int i = 0; i < shown; i++) {
            Chapter chapter = book.chapters.get(i);
            final int index = i;
            LinearLayout row = Ui.row(app);
            row.setMinimumHeight(Ui.dp(app, 56));
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription("阅读第 " + (i + 1) + " 章，" + chapter.title);
            row.setPadding(0, Ui.dp(app, 6), 0, Ui.dp(app, 6));
            boolean current = progress != null && progress.chapterIndex == i && !progress.finished;
            TextView number = Ui.sansMedium(app, String.format(java.util.Locale.CHINA, "%02d", i + 1),
                    11f, current ? theme.accentInk : theme.ink3);
            number.setGravity(Gravity.TOP);
            number.setPadding(0, Ui.dp(app, 8), 0, 0);
            row.addView(number, new LinearLayout.LayoutParams(Ui.dp(app, 34), LinearLayout.LayoutParams.WRAP_CONTENT));
            LinearLayout copy = Ui.column(app);
            TextView title = current ? Ui.bold(app, chapter.title, 15.5f, theme.ink)
                    : Ui.sansMedium(app, chapter.title, 15.5f, theme.ink);
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(title);
            TextView minutes = Ui.sans(app, chapter.minuteLabel(), 11f, theme.ink2);
            minutes.setPadding(0, Ui.dp(app, 3), 0, 0);
            copy.addView(minutes);
            row.addView(copy, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (current) {
                View dot = new View(app);
                dot.setBackground(Ui.circle(app, theme.accent));
                row.addView(dot, new LinearLayout.LayoutParams(Ui.dp(app, 7), Ui.dp(app, 7)));
            }
            Ui.installPress(row, false);
            Ui.addFocusRing(row, app, theme, 8);
            row.setOnClickListener(v -> {
                if (!book.hasChapters()) return;
                state.addToShelf(book);
                app.openReader(book, index);
            });
            section.addView(row);
            section.addView(Ui.divider(app, theme.line));
        }
        if (book.chapters.size() > 200 && !showAllChapters) {
            TextView all = Ui.sansMedium(app, "显示全部 " + book.chapters.size() + " 章", 13f, theme.ink2);
            all.setGravity(Gravity.CENTER);
            all.setMinHeight(Ui.dp(app, 52));
            all.setClickable(true);
            all.setOnClickListener(v -> {
                showAllChapters = true;
                renderPage();
            });
            section.addView(all);
        }
    }

    private void addLoading() {
        LinearLayout box = Ui.column(app);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dp(app, 36);
        page.addView(box, params);
        TextView label = Ui.sansMedium(app, error == null ? "正在获取目录…" : "目录暂时没拿到", 15f, theme.ink);
        box.addView(label);
        TextView hint = Ui.sans(app, "书源正在返回信息。书封和简介先在这里。", 12f, theme.ink2);
        hint.setPadding(0, Ui.dp(app, 6), 0, Ui.dp(app, 18));
        box.addView(hint);
        for (int i = 0; i < 3; i++) {
            View line = new View(app);
            line.setBackground(Ui.rounded(app, theme.surfaceAlt, 5));
            LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(
                    i == 2 ? Ui.dp(app, 160) : LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(app, 12));
            lineParams.bottomMargin = Ui.dp(app, 10);
            box.addView(line, lineParams);
        }
    }

    private void addError() {
        LinearLayout box = Ui.column(app);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dp(app, 30);
        page.addView(box, params);
        TextView title = Ui.bold(app, "目录没有解析出来", 18f, theme.ink);
        box.addView(title);
        TextView message = Ui.sans(app, error + "\n检查书源的目录规则，或换一个源。", 13f, theme.ink2, 1.55f);
        message.setPadding(0, Ui.dp(app, 8), 0, Ui.dp(app, 14));
        box.addView(message);
        TextView retry = Ui.button(app, theme, "重试", Ui.ButtonStyle.SECONDARY, v -> loadRemoteForce());
        box.addView(retry, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(app, 48)));
    }

    private void addSourceNote() {
        if (book.local) return;
        TextView note = Ui.sans(app, "来自 " + book.sourceName + "。只按规则取公开内容，不执行书源脚本。",
                11f, theme.ink3, 1.5f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dp(app, 30);
        page.addView(note, params);
    }

    private void addImportedNote() {
        LinearLayout box = Ui.column(app);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dp(app, 30);
        page.addView(box, params);

        TextView note = Ui.sans(app, "这本书来自本地导入，只保存在这台设备。",
                11f, theme.ink3, 1.5f);
        box.addView(note);
        TextView delete = Ui.sansMedium(app, "删除本地书籍", 12f, theme.danger);
        delete.setPadding(0, Ui.dp(app, 15), 0, Ui.dp(app, 8));
        delete.setClickable(true);
        delete.setFocusable(true);
        delete.setContentDescription("删除本地书籍《" + book.title + "》");
        Ui.installPress(delete, false);
        delete.setOnClickListener(v -> showDeleteImportedSheet());
        box.addView(delete);
    }

    private void showDeleteImportedSheet() {
        Sheet sheet = new Sheet(app, theme);
        LinearLayout body = Sheet.body(app);
        TextView title = Ui.bold(app, "删除《" + book.title + "》？", 21f, theme.ink);
        body.addView(title);
        TextView message = Ui.sans(app, "会从本地书库移除这本书和阅读进度，原始文件不会被修改。",
                12.5f, theme.ink2, 1.55f);
        message.setPadding(0, Ui.dp(app, 8), 0, Ui.dp(app, 18));
        body.addView(message);
        TextView cancel = Ui.button(app, theme, "取消", Ui.ButtonStyle.SECONDARY, v -> sheet.dismiss());
        TextView confirm = Ui.button(app, theme, "删除", Ui.ButtonStyle.DANGER, v -> {
            state.removeImportedBook(book.key);
            sheet.dismiss();
            app.switchTab(NavBars.SHELF);
            app.showSnackbar("已删除《" + book.title + "》。");
        });
        Sheet.addActions(app, body, cancel, confirm);
        sheet.setContent(body);
        app.showSheet(sheet);
    }

    private void loadRemoteForce() {
        if (loading) return;
        error = null;
        loading = true;
        renderPage();
        loadRemote();
    }

    private void loadRemote() {
        Source source = state.source(book.sourceId);
        if (source == null) {
            loading = false;
            error = "这本书所属的书源已被删除。";
            renderPage();
            return;
        }
        final Book candidate = book;
        EXECUTOR.submit(() -> {
            try {
                Book loaded = SourceEngine.fetchDetail(source, candidate);
                MAIN.post(() -> {
                    book = loaded;
                    loading = false;
                    error = null;
                    state.rememberBook(loaded);
                    renderPage();
                });
            } catch (Exception exception) {
                MAIN.post(() -> {
                    loading = false;
                    error = exception.getMessage() == null ? "网络请求失败。" : exception.getMessage();
                    renderPage();
                });
            }
        });
    }

    private static String formatWords(int words) {
        if (words <= 0) return "—";
        if (words < 10000) return words + " 字";
        return String.format(java.util.Locale.CHINA, "%.1f 万", words / 10000f);
    }
}
