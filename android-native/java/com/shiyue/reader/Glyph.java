package com.shiyue.reader;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Hand-drawn 24x24 line icons. No emoji, no platform menu icons, one stroke weight. */
public final class Glyph {
    public enum Type {
        BACK, CHEVRON_LEFT, CHEVRON_RIGHT, CHEVRON_DOWN,
        SEARCH, SHELF, DISCOVER, USER, PLAY, PLUS, CLOSE,
        BOOKMARK, SLIDERS, TOC, CHECK, TRASH, REFRESH, LINK, FILE,
        CLOCK, FLAME, SUN, MOON, GRID, MORE, ARROW_UP_RIGHT, DOWNLOAD,
        BOOK_OPEN, SPARK, MINUS, EDIT, SHIELD, INFO, CHEVRON_UP
    }

    private Glyph() {}

    public static void draw(Canvas canvas, Type type, float size, int color, float strokeDp, boolean filled, float density) {
        canvas.save();
        float scale = size / 24f;
        canvas.scale(scale, scale);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setStrokeWidth(Math.max(0.8f, strokeDp * density / scale));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        Path p = new Path();
        switch (type) {
            case BACK:
                p.moveTo(14.5f, 5f);
                p.lineTo(8f, 12f);
                p.lineTo(14.5f, 19f);
                canvas.drawPath(p, paint);
                break;
            case CHEVRON_LEFT:
                p.moveTo(14.5f, 6f);
                p.lineTo(8.5f, 12f);
                p.lineTo(14.5f, 18f);
                canvas.drawPath(p, paint);
                break;
            case CHEVRON_RIGHT:
                p.moveTo(9.5f, 6f);
                p.lineTo(15.5f, 12f);
                p.lineTo(9.5f, 18f);
                canvas.drawPath(p, paint);
                break;
            case CHEVRON_DOWN:
                p.moveTo(6f, 9.5f);
                p.lineTo(12f, 15.5f);
                p.lineTo(18f, 9.5f);
                canvas.drawPath(p, paint);
                break;
            case CHEVRON_UP:
                p.moveTo(6f, 14.5f);
                p.lineTo(12f, 8.5f);
                p.lineTo(18f, 14.5f);
                canvas.drawPath(p, paint);
                break;
            case SEARCH:
                canvas.drawCircle(10.5f, 10.5f, 6.2f, paint);
                p.moveTo(15.1f, 15.1f);
                p.lineTo(20f, 20f);
                canvas.drawPath(p, paint);
                break;
            case SHELF:
                p.moveTo(3.5f, 5f);
                p.lineTo(3.5f, 19f);
                p.moveTo(7.6f, 5f);
                p.lineTo(7.6f, 19f);
                p.moveTo(11.8f, 7.2f);
                p.lineTo(11.8f, 19f);
                p.moveTo(15.8f, 6.2f);
                p.lineTo(19.2f, 18.2f);
                p.moveTo(2.8f, 19.4f);
                p.lineTo(21.2f, 19.4f);
                canvas.drawPath(p, paint);
                break;
            case DISCOVER:
                canvas.drawCircle(12f, 12f, 8.4f, paint);
                p.moveTo(15.8f, 8.2f);
                p.lineTo(13.6f, 13.6f);
                p.lineTo(8.2f, 15.8f);
                p.lineTo(10.4f, 10.4f);
                p.close();
                canvas.drawPath(p, paint);
                break;
            case USER:
                canvas.drawCircle(12f, 8f, 3.7f, paint);
                p.moveTo(4.8f, 20f);
                p.cubicTo(5.4f, 15.7f, 8.5f, 14.2f, 12f, 14.2f);
                p.cubicTo(15.5f, 14.2f, 18.6f, 15.7f, 19.2f, 20f);
                canvas.drawPath(p, paint);
                break;
            case PLAY:
                paint.setStyle(filled ? Paint.Style.FILL : Paint.Style.STROKE);
                p.moveTo(8f, 5.2f);
                p.lineTo(19f, 12f);
                p.lineTo(8f, 18.8f);
                p.close();
                canvas.drawPath(p, paint);
                break;
            case PLUS:
                p.moveTo(12f, 5f);
                p.lineTo(12f, 19f);
                p.moveTo(5f, 12f);
                p.lineTo(19f, 12f);
                canvas.drawPath(p, paint);
                break;
            case MINUS:
                p.moveTo(5f, 12f);
                p.lineTo(19f, 12f);
                canvas.drawPath(p, paint);
                break;
            case CLOSE:
                p.moveTo(6f, 6f);
                p.lineTo(18f, 18f);
                p.moveTo(18f, 6f);
                p.lineTo(6f, 18f);
                canvas.drawPath(p, paint);
                break;
            case BOOKMARK:
                p.moveTo(6.5f, 4.2f);
                p.lineTo(17.5f, 4.2f);
                p.lineTo(17.5f, 20.4f);
                p.lineTo(12f, 16.2f);
                p.lineTo(6.5f, 20.4f);
                p.close();
                if (filled) {
                    paint.setStyle(Paint.Style.FILL);
                }
                canvas.drawPath(p, paint);
                break;
            case SLIDERS:
                p.moveTo(4f, 7f);
                p.lineTo(20f, 7f);
                p.moveTo(4f, 17f);
                p.lineTo(20f, 17f);
                canvas.drawPath(p, paint);
                canvas.drawCircle(15f, 7f, 2.2f, paint);
                canvas.drawCircle(8f, 17f, 2.2f, paint);
                break;
            case TOC:
                p.moveTo(9f, 6f);
                p.lineTo(20f, 6f);
                p.moveTo(9f, 12f);
                p.lineTo(20f, 12f);
                p.moveTo(9f, 18f);
                p.lineTo(20f, 18f);
                canvas.drawPath(p, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(4.8f, 6f, 1.2f, paint);
                canvas.drawCircle(4.8f, 12f, 1.2f, paint);
                canvas.drawCircle(4.8f, 18f, 1.2f, paint);
                break;
            case CHECK:
                p.moveTo(4.8f, 12.4f);
                p.lineTo(9.7f, 17.2f);
                p.lineTo(19.2f, 6.8f);
                canvas.drawPath(p, paint);
                break;
            case TRASH:
                p.moveTo(4.5f, 7f);
                p.lineTo(19.5f, 7f);
                p.moveTo(9f, 7f);
                p.lineTo(9f, 4f);
                p.lineTo(15f, 4f);
                p.lineTo(15f, 7f);
                p.moveTo(6.3f, 7f);
                p.lineTo(7.4f, 20.5f);
                p.lineTo(16.6f, 20.5f);
                p.lineTo(17.7f, 7f);
                p.moveTo(10f, 10.5f);
                p.lineTo(10.5f, 17f);
                p.moveTo(14f, 10.5f);
                p.lineTo(13.5f, 17f);
                canvas.drawPath(p, paint);
                break;
            case REFRESH:
                RectF arc = new RectF(4f, 4f, 20f, 20f);
                canvas.drawArc(arc, -55f, 285f, false, paint);
                p.moveTo(16.2f, 2.8f);
                p.lineTo(20.3f, 6.6f);
                p.lineTo(15.5f, 8.3f);
                canvas.drawPath(p, paint);
                break;
            case LINK:
                p.moveTo(9.8f, 14.2f);
                p.cubicTo(8.2f, 12.6f, 8.2f, 10.2f, 9.8f, 8.6f);
                p.lineTo(12.2f, 6.2f);
                p.cubicTo(13.8f, 4.6f, 16.2f, 4.6f, 17.8f, 6.2f);
                p.cubicTo(19.4f, 7.8f, 19.4f, 10.2f, 17.8f, 11.8f);
                p.lineTo(16.4f, 13.2f);
                p.moveTo(14.2f, 9.8f);
                p.cubicTo(15.8f, 11.4f, 15.8f, 13.8f, 14.2f, 15.4f);
                p.lineTo(11.8f, 17.8f);
                p.cubicTo(10.2f, 19.4f, 7.8f, 19.4f, 6.2f, 17.8f);
                p.cubicTo(4.6f, 16.2f, 4.6f, 13.8f, 6.2f, 12.2f);
                p.lineTo(7.6f, 10.8f);
                canvas.drawPath(p, paint);
                break;
            case FILE:
                p.moveTo(6f, 3.6f);
                p.lineTo(14.2f, 3.6f);
                p.lineTo(18.2f, 7.6f);
                p.lineTo(18.2f, 20.4f);
                p.lineTo(6f, 20.4f);
                p.close();
                p.moveTo(14f, 3.8f);
                p.lineTo(14f, 7.8f);
                p.lineTo(18f, 7.8f);
                p.moveTo(9f, 12f);
                p.lineTo(15f, 12f);
                p.moveTo(9f, 16f);
                p.lineTo(15f, 16f);
                canvas.drawPath(p, paint);
                break;
            case CLOCK:
                canvas.drawCircle(12f, 12f, 8.4f, paint);
                p.moveTo(12f, 7f);
                p.lineTo(12f, 12.3f);
                p.lineTo(15.5f, 14.2f);
                canvas.drawPath(p, paint);
                break;
            case FLAME:
                p.moveTo(12.3f, 3f);
                p.cubicTo(13.2f, 7.2f, 18.7f, 8.3f, 18.7f, 14f);
                p.cubicTo(18.7f, 17.7f, 15.7f, 20.5f, 12f, 20.5f);
                p.cubicTo(8.3f, 20.5f, 5.3f, 17.7f, 5.3f, 14f);
                p.cubicTo(5.3f, 11.4f, 6.7f, 9.4f, 8.4f, 8.2f);
                p.cubicTo(8.3f, 10.6f, 9.2f, 11.8f, 10.7f, 12.4f);
                p.cubicTo(10.2f, 9.3f, 11.1f, 5.8f, 12.3f, 3f);
                p.close();
                canvas.drawPath(p, paint);
                break;
            case SUN:
                canvas.drawCircle(12f, 12f, 4.1f, paint);
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * i / 4.0;
                    float x1 = 12f + (float) Math.cos(angle) * 6.7f;
                    float y1 = 12f + (float) Math.sin(angle) * 6.7f;
                    float x2 = 12f + (float) Math.cos(angle) * 9.1f;
                    float y2 = 12f + (float) Math.sin(angle) * 9.1f;
                    p.moveTo(x1, y1);
                    p.lineTo(x2, y2);
                }
                canvas.drawPath(p, paint);
                break;
            case MOON:
                p.moveTo(19.6f, 15.4f);
                p.cubicTo(14.5f, 17.7f, 8.4f, 14.7f, 8.4f, 9.2f);
                p.cubicTo(8.4f, 6.7f, 9.7f, 4.5f, 11.7f, 3.2f);
                p.cubicTo(6.3f, 3.7f, 3.4f, 8.7f, 5.5f, 13.5f);
                p.cubicTo(7.6f, 18.3f, 13.1f, 20.3f, 17.6f, 18.1f);
                p.cubicTo(18.5f, 17.7f, 19.1f, 16.9f, 19.6f, 15.4f);
                p.close();
                canvas.drawPath(p, paint);
                break;
            case GRID:
                p.addRoundRect(new RectF(4f, 4f, 10.5f, 10.5f), 2f, 2f, Path.Direction.CW);
                p.addRoundRect(new RectF(13.5f, 4f, 20f, 10.5f), 2f, 2f, Path.Direction.CW);
                p.addRoundRect(new RectF(4f, 13.5f, 10.5f, 20f), 2f, 2f, Path.Direction.CW);
                p.addRoundRect(new RectF(13.5f, 13.5f, 20f, 20f), 2f, 2f, Path.Direction.CW);
                canvas.drawPath(p, paint);
                break;
            case MORE:
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(5.5f, 12f, 1.55f, paint);
                canvas.drawCircle(12f, 12f, 1.55f, paint);
                canvas.drawCircle(18.5f, 12f, 1.55f, paint);
                break;
            case ARROW_UP_RIGHT:
                p.moveTo(7f, 17f);
                p.lineTo(17f, 7f);
                p.moveTo(9.5f, 7f);
                p.lineTo(17f, 7f);
                p.lineTo(17f, 14.5f);
                canvas.drawPath(p, paint);
                break;
            case DOWNLOAD:
                p.moveTo(12f, 3.5f);
                p.lineTo(12f, 15f);
                p.moveTo(7f, 10.4f);
                p.lineTo(12f, 15.4f);
                p.lineTo(17f, 10.4f);
                p.moveTo(4.5f, 19.5f);
                p.lineTo(19.5f, 19.5f);
                canvas.drawPath(p, paint);
                break;
            case BOOK_OPEN:
                p.moveTo(3f, 5f);
                p.cubicTo(6.8f, 3.9f, 9.7f, 5.2f, 12f, 7.9f);
                p.cubicTo(14.3f, 5.2f, 17.2f, 3.9f, 21f, 5f);
                p.lineTo(21f, 19f);
                p.cubicTo(17.2f, 17.9f, 14.3f, 19.2f, 12f, 21.4f);
                p.cubicTo(9.7f, 19.2f, 6.8f, 17.9f, 3f, 19f);
                p.close();
                p.moveTo(12f, 8f);
                p.lineTo(12f, 21f);
                canvas.drawPath(p, paint);
                break;
            case SPARK:
                p.moveTo(12f, 2.8f);
                p.cubicTo(12.8f, 8.1f, 15.9f, 11.2f, 21.2f, 12f);
                p.cubicTo(15.9f, 12.8f, 12.8f, 15.9f, 12f, 21.2f);
                p.cubicTo(11.2f, 15.9f, 8.1f, 12.8f, 2.8f, 12f);
                p.cubicTo(8.1f, 11.2f, 11.2f, 8.1f, 12f, 2.8f);
                p.close();
                if (filled) paint.setStyle(Paint.Style.FILL);
                canvas.drawPath(p, paint);
                break;
            case EDIT:
                p.moveTo(4.5f, 19.5f);
                p.lineTo(15.2f, 8.8f);
                p.moveTo(13.2f, 6.8f);
                p.lineTo(17.2f, 10.8f);
                p.moveTo(15.2f, 4.8f);
                p.lineTo(17.7f, 2.3f);
                p.lineTo(21.7f, 6.3f);
                p.lineTo(19.2f, 8.8f);
                p.moveTo(4.5f, 19.5f);
                p.lineTo(4.2f, 21.8f);
                p.lineTo(6.5f, 21.5f);
                canvas.drawPath(p, paint);
                break;
            case SHIELD:
                p.moveTo(12f, 2.8f);
                p.lineTo(20f, 6f);
                p.lineTo(20f, 12.2f);
                p.cubicTo(20f, 17.2f, 16.7f, 20.2f, 12f, 21.6f);
                p.cubicTo(7.3f, 20.2f, 4f, 17.2f, 4f, 12.2f);
                p.lineTo(4f, 6f);
                p.close();
                p.moveTo(8.4f, 12.2f);
                p.lineTo(11f, 14.8f);
                p.lineTo(15.8f, 9.4f);
                canvas.drawPath(p, paint);
                break;
            case INFO:
                canvas.drawCircle(12f, 12f, 8.5f, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(12f, 7.8f, 1.15f, paint);
                paint.setStyle(Paint.Style.STROKE);
                p.moveTo(12f, 11f);
                p.lineTo(12f, 16.5f);
                canvas.drawPath(p, paint);
                break;
            default:
                break;
        }
        canvas.restore();
    }

    public static final class IconView extends android.view.View {
        private Type type;
        private int color;
        private float sizeDp;
        private float strokeDp;
        private boolean filled;

        public IconView(Context context, Type type, float sizeDp, int color) {
            this(context, type, sizeDp, color, 1.8f, false);
        }

        public IconView(Context context, Type type, float sizeDp, int color, float strokeDp, boolean filled) {
            super(context);
            this.type = type;
            this.sizeDp = sizeDp;
            this.color = color;
            this.strokeDp = strokeDp;
            this.filled = filled;
            setWillNotDraw(false);
        }

        public void setType(Type type) {
            this.type = type;
            invalidate();
        }

        public void setColor(int color) {
            this.color = color;
            invalidate();
        }

        public void setFilled(boolean filled) {
            this.filled = filled;
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int size = Math.round(sizeDp * getResources().getDisplayMetrics().density);
            super.onMeasure(
                    MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float density = getResources().getDisplayMetrics().density;
            float size = Math.min(getWidth(), getHeight());
            canvas.save();
            canvas.translate((getWidth() - size) / 2f, (getHeight() - size) / 2f);
            Glyph.draw(canvas, type, size, color, strokeDp, filled, density);
            canvas.restore();
        }
    }
}
