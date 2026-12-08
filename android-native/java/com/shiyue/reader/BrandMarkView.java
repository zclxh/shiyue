package com.shiyue.reader;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** A small acid tile with an ink page mark. The only logo in the app. */
public final class BrandMarkView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float sizeDp;

    public BrandMarkView(Context context) {
        this(context, 28f);
    }

    public BrandMarkView(Context context, float sizeDp) {
        super(context);
        this.sizeDp = sizeDp;
        setContentDescription("拾页");
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = Math.round(sizeDp * getResources().getDisplayMetrics().density);
        super.onMeasure(MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float radius = w * 0.26f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFD8F455);
        canvas.drawRoundRect(new RectF(0, 0, w, h), radius, radius, paint);

        paint.setColor(0xFF15160F);
        float left = w * 0.27f;
        float top = h * 0.20f;
        float right = w * 0.73f;
        float bottom = h * 0.80f;
        canvas.drawRoundRect(new RectF(left, top, right, bottom), w * 0.045f, w * 0.045f, paint);

        paint.setColor(0xFFF1F2EA);
        float pl = w * 0.36f;
        float pt = h * 0.31f;
        float pr = w * 0.65f;
        float pb = h * 0.69f;
        canvas.drawRect(pl, pt, pr, pb, paint);

        paint.setColor(0xFF15160F);
        paint.setStrokeWidth(Math.max(1f, w * 0.035f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(w * 0.42f, h * 0.40f, w * 0.59f, h * 0.40f, paint);
        canvas.drawLine(w * 0.42f, h * 0.50f, w * 0.59f, h * 0.50f, paint);
        canvas.drawLine(w * 0.42f, h * 0.60f, w * 0.53f, h * 0.60f, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFD8F455);
        path.reset();
        path.moveTo(w * 0.74f, h * 0.18f);
        path.lineTo(w * 0.86f, h * 0.18f);
        path.lineTo(w * 0.86f, h * 0.48f);
        path.lineTo(w * 0.80f, h * 0.42f);
        path.lineTo(w * 0.74f, h * 0.48f);
        path.close();
        canvas.drawPath(path, paint);
    }
}
