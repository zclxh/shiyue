package com.shiyue.reader;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** The shelf and the day's reading prompt. No feed, no cards; covers carry the content. */
public final class HomeScreen extends Screen {
    private ScrollView scroller;
    private LinearLayout page;
    private FrameLayout heroHost;
    private String heroBookKey;
    private FrameLayout shelfHost;
    private FrameLayout chipsHost;
    private LinearLayout quoteHost;
    private LinearLayout footerHost;
    private int selectedCategory;
    private String selectedCategoryName = "全部";

    public HomeScreen(MainActivity app) {
        super(app);
    }

    @Override
    public int navId() {
        return NavBars.SHELF;
    }

    @Override
    protected void build() {
        scroller = Ui.scroll(app, theme);
        page = pageColumn();
        scroller.addView(page, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        addView(scroller, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        page(page, 20, 30);

        // Brand line: the rail already carries the mark on tablets.
        LinearLayout brandRow = Ui.row(app);
        TextView date = Ui.sansMedium(app, Ui.dateLabel() + " · " + Ui.weekday(), 12f, theme.ink2);
        if (app.isExpanded) {
            brandRow.addView(date);
            View weight = new View(app);
            brandRow.addView(weight, new LinearLayout.LayoutParams(0, 1, 1f));
        } else {
            BrandMarkView mark = new BrandMarkView(app, 30f);
            brandRow.addView(mark);
            TextView wordmark = Ui.black(app, "拾页", 20f, theme.ink);
            wordmark.setLetterSpacing(-0.03f);
            LinearLayout.LayoutParams wordmarkParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            wordmarkParams.leftMargin = Ui.dp(app, 10);
            brandRow.addView(wordmark, wordmarkParams);
            View dot = new View(app);
            dot.setBackground(Ui.circle(app, theme.accent));
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(Ui.dp(app, 6), Ui.dp(app, 6));
            dotParams.leftMargin = Ui.dp(app, 5);
            dotParams.bottomMargin = Ui.dp(app, 10);
            brandRow.addView(dot, dotParams);
            View weight = new View(app);
            brandRow.addView(weight, new LinearLayout.LayoutParams(0, 1, 1f));
            date.setPadding(0, 0, Ui.dp(app, 2), 0);
            brandRow.addView(date);
        }
        FrameLayout search = Ui.iconButton(app, theme, Glyph.Type.SEARCH, 21f, "搜索", v -> app.switchTab(NavBars.SEARCH));
        brandRow.addView(search);
        page.addView(brandRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView heading = Ui.black(app, "今天，\n读点什么？", app.isExpanded ? 48f : 38f, theme.ink);
        heading.setLetterSpacing(-0.035f);
        heading.setLineSpacing(0f, 1.02f);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        headingParams.topMargin = Ui.dp(app, app.isExpanded ? 40 : 30);
        page.addView(heading, headingParams);
        Ui.setAccessibilityHeading(heading, true);

        int importedCount = state.importedCount();
        String introText = "已导入 " + importedCount + " 本 · 书源由你自己添加";
        TextView intro = Ui.sans(app, introText, 13f, theme.ink2);
        LinearLayout.LayoutParams introParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        introParams.topMargin = Ui.dp(app, 10);
        page.addView(intro, introParams);

        heroHost = new ShelfSwipeHost(app, direction -> switchHero(direction));
        LinearLayout.LayoutParams heroParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        heroParams.topMargin = Ui.dp(app, 26);
        page.addView(heroHost, heroParams);

        LinearLayout shelfHeader = Widgets.sectionHeader(app, "书架", "导入",
                () -> app.openLocalImport());
        LinearLayout.LayoutParams shelfHeaderParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        shelfHeaderParams.topMargin = Ui.dp(app, 34);
        page.addView(shelfHeader, shelfHeaderParams);

        chipsHost = new FrameLayout(app);
        LinearLayout.LayoutParams chipsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        chipsParams.topMargin = Ui.dp(app, 10);
        page.addView(chipsHost, chipsParams);

        shelfHost = new FrameLayout(app);
        LinearLayout.LayoutParams shelfParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        shelfParams.topMargin = Ui.dp(app, 16);
        page.addView(shelfHost, shelfParams);

        quoteHost = Ui.column(app);
        LinearLayout.LayoutParams quoteParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        quoteParams.topMargin = Ui.dp(app, 40);
        page.addView(quoteHost, quoteParams);

        footerHost = Ui.column(app);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        footerParams.topMargin = Ui.dp(app, 38);
        page.addView(footerHost, footerParams);

        renderHero();
        renderChips();
        renderShelf();
        renderQuote();
        renderFooter();
    }

    @Override
    public void onShown() {
        if (heroHost == null) return;
        renderHero();
        renderChips();
        renderShelf();
        renderQuote();
        renderFooter();
    }

    private void switchHero(int direction) {
        java.util.List<Book> books = state.shelfBooks();
        if (books.size() < 2) return;
        int index = 0;
        for (int i = 0; i < books.size(); i++) {
            if (books.get(i).key.equals(heroBookKey)) index = i;
        }
        heroBookKey = books.get((index + direction + books.size()) % books.size()).key;
        renderHero();
        View card = heroHost.getChildAt(0);
        card.setTranslationX(Ui.dp(app, 28) * direction);
        card.setAlpha(0.65f);
        card.animate().translationX(0).alpha(1f).setDuration(160).start();
    }

    private void renderHero() {
        if (heroHost == null) return;
        heroHost.removeAllViews();
        java.util.List<Book> books = state.shelfBooks();
        ((ShelfSwipeHost) heroHost).setSwipeEnabled(books.size() > 1);
        if (books.isEmpty()) {
            heroBookKey = null;
            return;
        }
        int selected = -1;
        for (int i = 0; i < books.size(); i++) {
            if (books.get(i).key.equals(heroBookKey)) selected = i;
        }
        if (selected < 0) {
            Book recent = state.continueBook();
            selected = 0;
            for (int i = 0; recent != null && i < books.size(); i++) {
                if (books.get(i).key.equals(recent.key)) selected = i;
            }
        }
        Book book = books.get(selected);
        heroBookKey = book.key;
        Progress progress = state.progress(book);
        boolean continuing = progress != null && !progress.finished;
        FrameLayout card = new FrameLayout(app);
        card.setBackground(Ui.rounded(app, theme.accent, 26));
        card.setClipToOutline(true);
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription(continuing
                ? "继续阅读《" + book.title + "》，第 " + (progress.chapterIndex + 1) + " 章"
                : "开始阅读《" + book.title + "》");
        Ui.addFocusRing(card, app, theme, 26);
        if (books.size() > 1) {
            card.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override
                public void onInitializeAccessibilityNodeInfo(View host,
                        android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setScrollable(true);
                    info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
                    info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                }

                @Override
                public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
                    if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                            || action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
                        switchHero(action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : -1);
                        heroHost.getChildAt(0).announceForAccessibility(heroHost.getChildAt(0).getContentDescription());
                        return true;
                    }
                    return super.performAccessibilityAction(host, action, args);
                }
            });
        }
        card.setOnClickListener(v -> {
            int chapter = progress == null ? 0 : progress.chapterIndex;
            float fraction = progress == null ? 0 : progress.chapterProgress;
            app.openReader(book, chapter, fraction);
        });

        float cardHeight = app.isExpanded ? 206 : 180;
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, Ui.dp(app, cardHeight));
        heroHost.addView(card, cardParams);

        TextView title = Ui.black(app, book.title, app.isExpanded ? 32f : 25f, theme.onAccent);
        title.setMaxLines(3);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        title.setPadding(Ui.dp(app, 24), Ui.dp(app, 20), Ui.dp(app, 24), Ui.dp(app, 20));
        FrameLayout.LayoutParams titleParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        titleParams.rightMargin = Ui.dp(app, app.isExpanded ? 190 : 108);
        card.addView(title, titleParams);

        // The cover is the object, slightly tilted, with a real soft shadow.
        FrameLayout coverHolder = new FrameLayout(app);
        FrameLayout.LayoutParams holderParams = new FrameLayout.LayoutParams(
                Ui.dp(app, app.isExpanded ? 146 : 100), Ui.dp(app, app.isExpanded ? 194 : 134),
                Gravity.END | Gravity.CENTER_VERTICAL);
        holderParams.rightMargin = Ui.dp(app, app.isExpanded ? 26 : 14);
        card.addView(coverHolder, holderParams);
        CoverView cover = new CoverView(app);
        cover.setBook(book);
        cover.setElevation(Ui.dp(app, 8));
        FrameLayout.LayoutParams coverParams = new FrameLayout.LayoutParams(
                Ui.dp(app, app.isExpanded ? 132 : 88), Ui.dp(app, app.isExpanded ? 176 : 118),
                Gravity.CENTER);
        cover.setRotation(4f);
        coverHolder.addView(cover, coverParams);
        CoverView ghost = new CoverView(app);
        ghost.setBook(book);
        ghost.setAlpha(0.18f);
        ghost.setRotation(-7f);
        ghost.setTranslationX(Ui.dp(app, 6));
        ghost.setTranslationY(Ui.dp(app, 4));
        FrameLayout.LayoutParams ghostParams = new FrameLayout.LayoutParams(
                Ui.dp(app, app.isExpanded ? 132 : 88), Ui.dp(app, app.isExpanded ? 176 : 118),
                Gravity.CENTER);
        coverHolder.addView(ghost, 0, ghostParams);
        LinearLayout dots = Ui.row(app);
        dots.setGravity(Gravity.CENTER);
        dots.setContentDescription("书架第 " + (selected + 1) + " 本，共 " + books.size() + " 本");
        dots.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        int dotCount = Math.min(5, books.size());
        // Keep a window of up to five books around the current selection.
        int first = Math.max(0, Math.min(selected - 2, books.size() - dotCount));
        for (int i = 0; i < dotCount; i++) {
            boolean active = first + i == selected;
            View dot = new View(app);
            dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            dot.setBackground(Ui.circle(app, active ? theme.ink : Theme.alpha(theme.ink, 0.22f)));
            int size = Ui.dp(app, active ? 8 : 6);
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(size, size);
            dotParams.leftMargin = Ui.dp(app, 5);
            dotParams.rightMargin = Ui.dp(app, 5);
            dots.addView(dot, dotParams);
        }
        FrameLayout.LayoutParams dotsParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, Ui.dp(app, 28));
        dotsParams.topMargin = Ui.dp(app, cardHeight + 8);
        heroHost.addView(dots, dotsParams);
        Ui.installPress(card, true);
    }

    private void renderChips() {
        if (chipsHost == null) return;
        chipsHost.removeAllViews();
        HorizontalScrollView scroll = Ui.horizontalScroll(app);
        LinearLayout row = Ui.row(app);
        row.setPadding(0, Ui.dp(app, 2), Ui.dp(app, 12), Ui.dp(app, 2));
        java.util.List<String> categories = new java.util.ArrayList<>();
        categories.add("全部");
        categories.addAll(repo.categories());
        if (state.importedCount() > 0) categories.add(1, "本地");
        for (String category : categories) {
            boolean selected = category.equals(selectedCategoryName);
            TextView chip = Ui.chip(app, theme, category, selected);
            chip.setContentDescription("筛选：" + category);
            chip.setOnClickListener(v -> {
                selectedCategoryName = category;
                renderChips();
                renderShelf();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(app, 44));
            params.rightMargin = Ui.dp(app, 8);
            row.addView(chip, params);
        }
        scroll.addView(row);
        chipsHost.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
    }

    private void renderShelf() {
        if (shelfHost == null) return;
        shelfHost.removeAllViews();
        java.util.List<Book> books = state.shelfBooks();
        if (!"全部".equals(selectedCategoryName)) {
            java.util.List<Book> filtered = new java.util.ArrayList<>();
            for (Book book : books) {
                if (selectedCategoryName.equals(book.category)) filtered.add(book);
            }
            books = filtered;
        }
        if (books.isEmpty()) {
            shelfHost.addView(Widgets.emptyState(app, Glyph.Type.BOOK_OPEN, "这个分类还没有书",
                    "导入 TXT / EPUB，或添加自己的书源。", "去发现", () -> app.switchTab(NavBars.DISCOVER)));
            return;
        }
        float tileW = app.isExpanded ? 142 : 108;
        float coverH = app.isExpanded ? 190 : 144;
        HorizontalScrollView scroll = Ui.horizontalScroll(app);
        LinearLayout row = Ui.row(app);
        row.setPadding(0, Ui.dp(app, 2), Ui.dp(app, 4), 0);
        row.setGravity(Gravity.TOP);
        for (int i = 0; i < books.size(); i++) {
            Book book = books.get(i);
            LinearLayout tile = Widgets.bookTile(app, book, tileW, coverH, true);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    Ui.dp(app, tileW), LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) params.leftMargin = Ui.dp(app, 14);
            row.addView(tile, params);
        }
        scroll.addView(row);
        shelfHost.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
    }

    private void renderQuote() {
        if (quoteHost == null) return;
        quoteHost.removeAllViews();
        View line = Ui.divider(app, theme.line);
        quoteHost.addView(line);
        LinearLayout inner = Ui.column(app);
        inner.setPadding(0, Ui.dp(app, 22), 0, Ui.dp(app, 22));
        quoteHost.addView(inner);
        Book book = repo.nextDailyBook();
        if (book == null) return;
        TextView label = Ui.sansMedium(app, "今日一句", 12f, theme.ink2);
        inner.addView(label);
        TextView quote = Ui.serif(app, "“" + book.quote + "”", app.isExpanded ? 28f : 22f, theme.ink, 1.5f);
        quote.setLetterSpacing(-0.01f);
        LinearLayout.LayoutParams quoteParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        quoteParams.topMargin = Ui.dp(app, 10);
        inner.addView(quote, quoteParams);
        LinearLayout byline = Ui.row(app);
        byline.setPadding(0, Ui.dp(app, 12), 0, 0);
        TextView author = Ui.sansMedium(app, "《" + book.title + "》 · " + book.author, 12f, theme.ink2);
        byline.addView(author);
        inner.addView(byline);
        inner.setOnClickListener(v -> app.openBook(book));
        Ui.installPress(inner, false);
        quoteHost.addView(Ui.divider(app, theme.line));
    }

    private void renderFooter() {
        if (footerHost == null) return;
        footerHost.removeAllViews();
        java.util.List<AppState.DayStat> week = state.weekStats();
        long total = 0;
        for (AppState.DayStat day : week) total += day.seconds;
        int minutes = Math.round(total / 60f);
        int streak = state.streakDays();
        LinearLayout row = Ui.row(app);
        LinearLayout copy = Ui.column(app);
        TextView label = Ui.sansMedium(app, "这一周", 12f, theme.ink2);
        copy.addView(label);
        TextView value = Ui.bold(app, minutes > 0 ? Ui.formatMinutes(minutes) : "还没有开始",
                18f, theme.ink);
        value.setPadding(0, Ui.dp(app, 4), 0, 0);
        copy.addView(value);
        row.addView(copy, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView streakView = Ui.sansMedium(app, streak > 0 ? "连续 " + streak + " 天" : "今天读五分钟", 12f, theme.ink2);
        streakView.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        streakView.setMinHeight(Ui.dp(app, 48));
        row.addView(streakView);
        footerHost.addView(row);
        View line = Ui.divider(app, theme.line);
        LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(app, 0.5f)));
        lineParams.topMargin = Ui.dp(app, 14);
        footerHost.addView(line, lineParams);
    }
}
