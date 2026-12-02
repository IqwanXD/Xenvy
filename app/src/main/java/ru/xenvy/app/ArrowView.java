package ru.xenvy.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Ikon panah kecil (naik / turun) yang digambar sendiri. */
public class ArrowView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean up;

    public ArrowView(Context context, boolean up, int color) {
        super(context);
        this.up = up;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float top = h * 0.12f;
        float bottom = h * 0.88f;
        float tip = up ? top : bottom;
        float tail = up ? bottom : top;
        float dir = up ? 1f : -1f;
        float arm = h * 0.36f;
        paint.setStrokeWidth(w * 0.13f);
        canvas.drawLine(cx, tail, cx, tip, paint);
        canvas.drawLine(cx - w * 0.36f, tip + dir * arm, cx, tip, paint);
        canvas.drawLine(cx + w * 0.36f, tip + dir * arm, cx, tip, paint);
    }
}
