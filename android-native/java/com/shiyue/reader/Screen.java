package com.shiyue.reader;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** Base class for one native screen. Screens are views, not fragments or web routes. */
public abstract class Screen extends FrameLayout {
    protected final MainActivity app;
    protected final Theme theme;
    protected final AppState state;
    protected final Repo repo;
    private boolean built;
    private LinearLayout page;
    private float pageTop;
    private float pageBottom;

    public Screen(MainActivity app) {
        super(app);
        this.app = app;
        this.theme = app.theme;
        this.state = app.state;
        this.repo = app.repo;
        setBackgroundColor(theme.bg);
        setClickable(true);
        setFocusable(true);
        setClipToPadding(false);
    }

    public final void create() {
        if (built) return;
        built = true;
        build();
    }

    protected abstract void build();

    public void onShown() {}

    public boolean onBack() {
        return false;
    }

    public int navId() {
        return 0;
    }

    protected int gutter() {
        if (app.isExpanded) return 44;
        if (Theme.isMedium(app)) return 28;
        return 20;
    }

    protected int maxContentWidth() {
        return Ui.dp(app, app.isExpanded ? 1040 : 760);
    }

    protected int sidePadding() {
        int width = Math.max(app.contentWidth(), Ui.dp(app, 320));
        return Math.max(Ui.dp(app, gutter()), (width - maxContentWidth()) / 2);
    }

    protected void page(LinearLayout column, float topDp, float bottomDp) {
        this.page = column;
        this.pageTop = topDp;
        this.pageBottom = bottomDp;
        applyPagePadding(column, topDp, bottomDp);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (page != null) applyPagePadding(page, pageTop, pageBottom);
    }

    public void refreshPagePadding() {
        if (page != null) applyPagePadding(page, pageTop, pageBottom);
    }

    protected LinearLayout pageColumn() {
        LinearLayout column = Ui.column(app);
        column.setClipToPadding(false);
        return column;
    }

    protected void applyPagePadding(LinearLayout column, float topDp, float bottomDp) {
        int side = sidePadding();
        column.setPadding(side, Ui.dp(app, topDp), side, Ui.dp(app, bottomDp));
    }

    protected LinearLayout screenHeader(String title, String action, View.OnClickListener actionClick) {
        LinearLayout row = Ui.row(app);
        android.widget.TextView heading = Ui.black(app, title, Theme.DISPLAY_SMALL, theme.ink);
        heading.setLetterSpacing(-0.02f);
        heading.setLineSpacing(0f, 1.08f);
        row.addView(heading, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null) {
            android.widget.TextView actionView = Ui.sansMedium(app, action, Theme.LABEL, theme.ink2);
            actionView.setGravity(android.view.Gravity.CENTER);
            actionView.setMinHeight(Ui.dp(app, 48));
            actionView.setPadding(Ui.dp(app, 12), 0, 0, 0);
            actionView.setClickable(true);
            actionView.setFocusable(true);
            actionView.setOnClickListener(actionClick);
            Ui.installPress(actionView, false);
            row.addView(actionView);
        }
        return row;
    }

    protected View headerBack(String title, String subtitle) {
        LinearLayout row = Ui.row(app);
        FrameLayout back = Ui.iconButton(app, theme, Glyph.Type.BACK, 22f, "返回", v -> app.back());
        row.addView(back);
        LinearLayout copy = Ui.column(app);
        copy.setPadding(Ui.dp(app, 6), 0, 0, 0);
        android.widget.TextView heading = Ui.bold(app, title, Theme.H3, theme.ink);
        heading.setMaxLines(1);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(heading);
        if (subtitle != null && !subtitle.isEmpty()) {
            android.widget.TextView sub = Ui.sans(app, subtitle, Theme.CAPTION, theme.ink2);
            sub.setPadding(0, Ui.dp(app, 2), 0, 0);
            copy.addView(sub);
        }
        row.addView(copy, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    protected void addCoverThumb(LinearLayout parent, Book book, float widthDp, float heightDp) {
        CoverView cover = new CoverView(app);
        cover.setBook(book);
        cover.setElevation(Ui.dp(app, 3));
        parent.addView(cover, new LinearLayout.LayoutParams(Ui.dp(app, widthDp), Ui.dp(app, heightDp)));
    }

    protected int statusBarPadding() {
        return app.topInset;
    }
}
