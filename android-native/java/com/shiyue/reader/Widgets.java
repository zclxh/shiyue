package com.shiyue.reader;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Reused native compositions. Books are objects, not cards. */
public final class Widgets {
    private Widgets() {}

    public static LinearLayout bookTile(MainActivity app, Book book, float widthDp, float coverHeightDp, boolean withMeta) {
        Theme theme = app.theme;
        LinearLayout tile = Ui.column(app);
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setContentDescription("打开《" + book.title + "》，" + book.author);
        Ui.installPress(tile, true);
        Ui.addFocusRing(tile, app, theme, 10);
        CoverView cover = new CoverView(app);
        cover.setBook(book);
        cover.setElevation(Ui.dp(app, 4));
        FrameLayout coverWrap = new FrameLayout(app);
        coverWrap.addView(cover, new FrameLayout.LayoutParams(
                Ui.dp(app, widthDp), Ui.dp(app, coverHeightDp)));
        // A small acid page marker indicates a started book without covering the art.
        Progress progress = app.state.progress(book);
        if (progress != null && !progress.finished) {
            View marker = new View(app);
            marker.setBackground(Ui.circle(app, theme.accent));
            FrameLayout.LayoutParams markerParams = new FrameLayout.LayoutParams(
                    Ui.dp(app, 8), Ui.dp(app, 8));
            markerParams.gravity = Gravity.TOP | Gravity.END;
            markerParams.topMargin = Ui.dp(app, 9);
            markerParams.rightMargin = Ui.dp(app, 9);
            coverWrap.addView(marker, markerParams);
        }
        tile.addView(coverWrap);
        if (withMeta) {
            TextView title = Ui.bold(app, book.title, 13.5f, theme.ink);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setLineSpacing(0f, 1.18f);
            LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            titleParams.topMargin = Ui.dp(app, 10);
            tile.addView(title, titleParams);
            TextView author = Ui.sans(app, book.author, 11f, theme.ink2);
            author.setMaxLines(1);
            author.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams authorParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            authorParams.topMargin = Ui.dp(app, 3);
            tile.addView(author, authorParams);
        }
        tile.setOnClickListener(v -> app.openBook(book));
        return tile;
    }

    public static LinearLayout bookRow(MainActivity app, Book book, boolean showSource) {
        Theme theme = app.theme;
        LinearLayout row = Ui.row(app);
        row.setClickable(true);
        row.setFocusable(true);
        row.setPadding(0, Ui.dp(app, 12), 0, Ui.dp(app, 12));
        row.setContentDescription("打开《" + book.title + "》");
        Ui.installPress(row, false);
        Ui.addFocusRing(row, app, theme, 10);

        CoverView cover = new CoverView(app);
        cover.setBook(book);
        FrameLayout coverWrap = new FrameLayout(app);
        coverWrap.setClipToOutline(true);
        coverWrap.addView(cover, new FrameLayout.LayoutParams(Ui.dp(app, 56), Ui.dp(app, 76)));
        coverWrap.setElevation(Ui.dp(app, 2));
        row.addView(coverWrap);

        LinearLayout copy = Ui.column(app);
        copy.setPadding(Ui.dp(app, 14), 0, Ui.dp(app, 10), 0);
        TextView title = Ui.bold(app, book.title, 16f, theme.ink);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(title);
        String meta = book.author;
        if (book.imported) {
            meta = book.author + " · " + (book.era == null || book.era.isEmpty() ? "本地" : book.era);
        } else {
            if (book.category != null && !book.category.isEmpty()) meta += " · " + book.category;
            if (showSource) meta += " · " + book.sourceName;
        }
        TextView metaView = Ui.sans(app, meta, 12f, theme.ink2);
        metaView.setPadding(0, Ui.dp(app, 4), 0, 0);
        metaView.setMaxLines(1);
        metaView.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(metaView);
        Progress progress = app.state.progress(book);
        if (progress != null) {
            ProgressLine line = new ProgressLine(app, theme.line, theme.accentInk, 3);
            line.setProgress(progress.overall(book), false);
            LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(app, 6));
            lineParams.topMargin = Ui.dp(app, 10);
            lineParams.rightMargin = Ui.dp(app, 24);
            copy.addView(line, lineParams);
        }
        row.addView(copy, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (progress != null) {
            TextView percent = Ui.bold(app, progress.percent(book) + "%", 13f, theme.ink);
            percent.setGravity(Gravity.TOP | Gravity.END);
            row.addView(percent);
        }
        row.setOnClickListener(v -> app.openBook(book));
        return row;
    }

    public static LinearLayout sectionHeader(MainActivity app, String title, String action, Runnable onClick) {
        Theme theme = app.theme;
        LinearLayout row = Ui.row(app);
        TextView heading = Ui.bold(app, title, 22f, theme.ink);
        heading.setLetterSpacing(-0.02f);
        row.addView(heading, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null) {
            LinearLayout actionRow = Ui.row(app);
            TextView label = Ui.sansMedium(app, action, 12f, theme.ink2);
            actionRow.addView(label);
            Glyph.IconView chevron = new Glyph.IconView(app, Glyph.Type.CHEVRON_RIGHT, 13f, theme.ink2, 1.8f, false);
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(Ui.dp(app, 14), Ui.dp(app, 14));
            iconParams.leftMargin = Ui.dp(app, 3);
            actionRow.addView(chevron, iconParams);
            actionRow.setPadding(Ui.dp(app, 8), 0, Ui.dp(app, 2), 0);
            actionRow.setMinimumHeight(Ui.dp(app, 48));
            actionRow.setGravity(Gravity.CENTER_VERTICAL);
            actionRow.setClickable(true);
            actionRow.setFocusable(true);
            actionRow.setContentDescription(action);
            actionRow.setOnClickListener(v -> onClick.run());
            Ui.installPress(actionRow, false);
            row.addView(actionRow);
        }
        return row;
    }

    public static View tag(Context context, Theme theme, String text) {
        TextView tag = Ui.sansMedium(context, text, 11f, theme.ink2);
        tag.setPadding(Ui.dp(context, 10), Ui.dp(context, 5), Ui.dp(context, 10), Ui.dp(context, 5));
        tag.setBackground(Ui.rounded(context, theme.surfaceAlt, 10));
        return tag;
    }

    public static LinearLayout emptyState(MainActivity app, Glyph.Type icon, String title, String body, String action, Runnable onClick) {
        Theme theme = app.theme;
        LinearLayout column = Ui.column(app);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setPadding(Ui.dp(app, 24), Ui.dp(app, 44), Ui.dp(app, 24), Ui.dp(app, 44));
        Glyph.IconView iconView = new Glyph.IconView(app, icon, 30f, theme.ink3, 1.6f, false);
        column.addView(iconView, new LinearLayout.LayoutParams(Ui.dp(app, 32), Ui.dp(app, 32)));
        TextView heading = Ui.bold(app, title, 20f, theme.ink);
        heading.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        headingParams.topMargin = Ui.dp(app, 16);
        column.addView(heading, headingParams);
        TextView bodyView = Ui.sans(app, body, 14f, theme.ink2, 1.55f);
        bodyView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bodyParams.topMargin = Ui.dp(app, 8);
        bodyParams.leftMargin = Ui.dp(app, 12);
        bodyParams.rightMargin = Ui.dp(app, 12);
        column.addView(bodyView, bodyParams);
        if (action != null) {
            TextView button = Ui.button(app, theme, action, Ui.ButtonStyle.SECONDARY, v -> onClick.run());
            LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            buttonParams.topMargin = Ui.dp(app, 20);
            column.addView(button, buttonParams);
        }
        return column;
    }

    public static String progressLine(AppState state, Book book) {
        Progress progress = state.progress(book);
        if (progress == null) return "尚未开始";
        if (progress.finished) return "已读完";
        Chapter chapter = book.chapterAt(progress.chapterIndex);
        return chapter != null ? chapter.title : "继续阅读";
    }
}
