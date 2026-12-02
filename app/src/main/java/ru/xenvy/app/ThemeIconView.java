package ru.xenvy.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Ikon tema yang digambar sendiri: bulan sabit (ajakan ke tema gelap) atau matahari (ke tema terang). */
public class ThemeIconView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final boolean moon;

    public ThemeIconView(Context context, boolean moon) {
        super(context);
        this.moon = moon;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(cx, cy) * 0.75f;
        paint.setColor(Ui.BLUE);

        if (moon) {
            path.reset();
            path.addCircle(cx, cy, r, Path.Direction.CW);
            Path cut = new Path();
            cut.addCircle(cx + r * 0.6f, cy - r * 0.4f, r * 0.9f, Path.Direction.CW);
            path.op(cut, Path.Op.DIFFERENCE);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawPath(path, paint);
            return;
        }

        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy, r * 0.45f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(r * 0.2f);
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(i * 45);
            float c = (float) Math.cos(a);
            float s = (float) Math.sin(a);
            canvas.drawLine(cx + c * r * 0.7f, cy + s * r * 0.7f,
                    cx + c * r, cy + s * r, paint);
        }
    }
}
