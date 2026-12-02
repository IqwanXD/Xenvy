package ru.xenvy.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Tombol power besar di tengah. Biru menyala saat terhubung, redup saat terputus. */
public class PowerButtonView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final float density;
    private final ValueAnimator pulseAnim;
    private final ValueAnimator glowAnim;

    private float glow;   // 0 = terputus, 1 = terhubung (dianimasikan)
    private float pulse;  // 0..1 berulang, untuk cincin denyut
    private Shader fillShader;
    private Shader glowShader;

    public PowerButtonView(Context context) {
        this(context, null);
    }

    public PowerButtonView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        setClickable(true);

        pulseAnim = ValueAnimator.ofFloat(0f, 1f);
        pulseAnim.setDuration(2000);
        pulseAnim.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnim.setInterpolator(new LinearInterpolator());
        pulseAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                pulse = (Float) a.getAnimatedValue();
                if (glow > 0.01f) {
                    invalidate();
                }
            }
        });

        glowAnim = ValueAnimator.ofFloat(0f, 1f);
        glowAnim.setDuration(450);
        glowAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                glow = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
    }

    /** Ubah status tombol dengan transisi halus. */
    public void setConnected(boolean connected) {
        glowAnim.cancel();
        glowAnim.setFloatValues(glow, connected ? 1f : 0f);
        glowAnim.start();
    }

    /** Ubah status tanpa animasi, dipakai saat tampilan dibangun ulang (ganti tema). */
    public void setConnectedNow(boolean connected) {
        glowAnim.cancel();
        glow = connected ? 1f : 0f;
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!pulseAnim.isRunning()) {
            pulseAnim.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        pulseAnim.cancel();
        glowAnim.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(cx, cy) * 0.72f;
        fillShader = new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                0xFF5A93FF, Ui.BLUE_DEEP, Shader.TileMode.CLAMP);
        glowShader = new RadialGradient(cx, cy, Math.min(cx, cy),
                0x883D7BFF, 0x003D7BFF, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (fillShader == null) {
            return;
        }
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float maxR = Math.min(cx, cy);
        float r = maxR * 0.72f;

        // cahaya di belakang + cincin denyut
        if (glow > 0.01f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(glowShader);
            paint.setAlpha((int) (255 * glow));
            c.drawCircle(cx, cy, maxR, paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * density);
            paint.setColor(Ui.BLUE);
            for (int k = 0; k < 2; k++) {
                float t = (pulse + k * 0.5f) % 1f;
                paint.setAlpha((int) (255 * glow * (1f - t) * 0.6f));
                c.drawCircle(cx, cy, r * (1f + 0.35f * t), paint);
            }
        }

        // piringan dasar
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.CARD);
        paint.setAlpha(255);
        c.drawCircle(cx, cy, r, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * density);
        paint.setColor(Ui.RING);
        c.drawCircle(cx, cy, r, paint);

        // isi gradien biru saat terhubung
        if (glow > 0.001f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(fillShader);
            paint.setAlpha((int) (255 * glow));
            c.drawCircle(cx, cy, r, paint);
            paint.setShader(null);
            paint.setAlpha(255);
        }

        // ikon power
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(r * 0.12f);
        paint.setColor(blend(Ui.OFF_ICON, Color.WHITE, glow));
        float ir = r * 0.36f;
        oval.set(cx - ir, cy - ir, cx + ir, cy + ir);
        c.drawArc(oval, -60, 300, false, paint);
        c.drawLine(cx, cy - r * 0.55f, cx, cy - r * 0.05f, paint);
    }

    @Override
    public boolean performClick() {
        animate().scaleX(0.92f).scaleY(0.92f).setDuration(80)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        animate().scaleX(1f).scaleY(1f).setDuration(200).start();
                    }
                }).start();
        return super.performClick();
    }

    private static int blend(int from, int to, float t) {
        return Color.rgb(
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t));
    }
}
