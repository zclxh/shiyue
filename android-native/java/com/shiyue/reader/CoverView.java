package com.shiyue.reader;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** Code-authored typographic cover. No image downloads, no cover fallbacks. */
public final class CoverView extends View {
    private static final int[][] PALETTES = {
            {0xFFE4572E, 0xFFF8EEDC, 0xFF1B120D},
            {0xFF2C4BFF, 0xFFF4F2E6, 0xFFD8F455},
            {0xFFC7E643, 0xFF15160F, 0xFFE4572E},
            {0xFFB7A2FF, 0xFF17101F, 0xFF2C4BFF},
            {0xFF8DD6E8, 0xFF0F2025, 0xFFE4572E},
            {0xFFDDBB8F, 0xFF1B140D, 0xFF2C4BFF},
            {0xFF1E4D3B, 0xFFEFF0E5, 0xFFD8F455},
            {0xFFF2C94C, 0xFF1B1608, 0xFF1E4D3B},
            {0xFFE9E4D8, 0xFF15160F, 0xFFE4572E},
            {0xFF8C2F39, 0xFFF4EAD7, 0xFFF2C94C},
            {0xFF393B36, 0xFFF5F1E8, 0xFFD8F455},
            {0xFF6B8F71, 0xFFF4F1E4, 0xFFE4572E}
    };
    private static final String[] SERIES = {"拾页经典", "公版文库", "夜读计划", "旧书新读"};

    private Book book;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private boolean showShadowMark = true;

    public CoverView(Context context) {
        super(context);
        setWillNotDraw(false);
    }

    public void setBook(Book book) {
        this.book = book;
        setContentDescription(book == null ? "" : "《" + book.title + "》，" + book.author);
        invalidate();
    }

    public void setShowShadowMark(boolean show) {
        this.showShadowMark = show;
        invalidate();
    }

    /** Background, foreground and accent for a book's plate colour. */
    public static int[] paletteFor(Book book) {
        int index = book == null ? 0 : book.paletteIndex() % PALETTES.length;
        return PALETTES[index];
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (book == null || getWidth() == 0 || getHeight() == 0) return;
        float w = getWidth();
        float h = getHeight();
        int paletteIndex = book.paletteIndex();
        int[] palette = PALETTES[paletteIndex % PALETTES.length];
        int bg = palette[0];
        int fg = palette[1];
        int accent = palette[2];
        float corner = Math.min(w, h) * 0.055f;
        path.reset();
        path.addRoundRect(new RectF(0, 0, w, h), corner, corner, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(path);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(bg);
        canvas.drawRect(0, 0, w, h, paint);

        int variant = Math.floorMod((book.id + book.author).hashCode(), 6);
        if (book.imported) variant = 5;
        drawPattern(canvas, w, h, variant, fg, accent);

        // Tiny series line, then a rule.
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(Math.max(w * 0.074f, 7f));
        paint.setColor(fg);
        paint.setAlpha(215);
        String series = book.imported ? "本地导入" : SERIES[paletteIndex % SERIES.length];
        canvas.drawText(series, w * 0.095f, h * 0.095f, paint);
        paint.setAlpha(255);

        drawTitle(canvas, w, h, fg, variant);
        drawAuthor(canvas, w, h, fg);
        canvas.restore();

        if (showShadowMark) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, w * 0.009f));
            paint.setColor(0x24000000);
            canvas.drawRoundRect(new RectF(0.5f, 0.5f, w - 0.5f, h - 0.5f), corner, corner, paint);
        }
    }

    private void drawPattern(Canvas canvas, float w, float h, int variant, int fg, int accent) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(accent);
        switch (variant) {
            case 0: {
                canvas.drawCircle(w * 0.76f, h * 0.25f, w * 0.30f, paint);
                break;
            }
            case 1: {
                canvas.drawRect(w * 0.67f, 0, w, h, paint);
                paint.setColor(fg);
                paint.setAlpha(45);
                canvas.drawRect(w * 0.63f, 0, w * 0.645f, h, paint);
                paint.setAlpha(255);
                break;
            }
            case 2: {
                RectF arch = new RectF(w * 0.16f, h * 0.13f, w * 0.84f, h * 0.40f);
                float radius = w * 0.34f;
                path.reset();
                path.addRoundRect(arch, new float[]{radius, radius, radius, radius, 0, 0, 0, 0}, Path.Direction.CW);
                canvas.drawPath(path, paint);
                break;
            }
            case 3: {
                path.reset();
                path.moveTo(0, h * 0.05f);
                path.lineTo(w, h * 0.18f);
                path.lineTo(w, h * 0.34f);
                path.lineTo(0, h * 0.21f);
                path.close();
                canvas.drawPath(path, paint);
                paint.setColor(fg);
                paint.setAlpha(40);
                canvas.drawCircle(w * 0.22f, h * 0.28f, w * 0.045f, paint);
                canvas.drawCircle(w * 0.38f, h * 0.30f, w * 0.025f, paint);
                paint.setAlpha(255);
                break;
            }
            case 4: {
                float r = w * 0.045f;
                for (int row = 0; row < 3; row++) {
                    for (int col = 0; col < 3; col++) {
                        paint.setColor((row + col) % 2 == 0 ? accent : fg);
                        paint.setAlpha((row + col) % 2 == 0 ? 255 : 80);
                        canvas.drawCircle(w * (0.55f + col * 0.13f), h * (0.15f + row * 0.09f), r, paint);
                    }
                }
                paint.setAlpha(255);
                break;
            }
            default: {
                paint.setColor(fg);
                paint.setAlpha(28);
                paint.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
                paint.setTextSize(w * 0.76f);
                String initial = book.title.substring(0, 1);
                canvas.drawText(initial, w * 0.34f, h * 0.48f, paint);
                paint.setAlpha(255);
                paint.setColor(accent);
                canvas.drawCircle(w * 0.78f, h * 0.20f, w * 0.11f, paint);
                break;
            }
        }
    }

    private void drawTitle(Canvas canvas, float w, float h, int fg, int variant) {
        String title = book.title;
        int perLine = title.length() <= 4 ? 2 : 3;
        if (variant == 1 && title.length() > 4) perLine = 2;
        int lines = (title.length() + perLine - 1) / perLine;
        if (lines > 3) {
            perLine = variant == 1 ? 3 : 4;
            lines = (title.length() + perLine - 1) / perLine;
        }
        float maxWidth = w * (variant == 1 ? 0.50f : 0.80f);
        float size = w * 0.205f;
        if (lines >= 3) size *= 0.82f;
        paint.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        while (size > w * 0.11f) {
            paint.setTextSize(size);
            boolean fits = true;
            for (int line = 0; line < Math.min(lines, 3); line++) {
                String part = title.substring(line * perLine, Math.min(title.length(), (line + 1) * perLine));
                if (paint.measureText(part) > maxWidth) {
                    fits = false;
                    break;
                }
            }
            if (fits) break;
            size -= 1f;
        }
        paint.setTextSize(size);
        paint.setColor(fg);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        float lineHeight = size * 1.06f;
        float startTop = h * (lines >= 3 ? 0.38f : 0.49f);
        Paint.FontMetrics metrics = paint.getFontMetrics();
        float baseline = startTop - metrics.ascent;
        for (int line = 0; line < Math.min(lines, 3); line++) {
            String part = title.substring(line * perLine, Math.min(title.length(), (line + 1) * perLine));
            if (line == 2 && lines > 3) part = part.substring(0, part.length() - 1) + "…";
            canvas.drawText(part, w * 0.095f, baseline + line * lineHeight, paint);
        }
    }

    private void drawAuthor(Canvas canvas, float w, float h, int fg) {
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(Math.max(w * 0.074f, 7f));
        paint.setColor(fg);
        paint.setAlpha(220);
        canvas.drawText(book.author, w * 0.095f, h * 0.905f, paint);
        paint.setAlpha(255);
    }
}
