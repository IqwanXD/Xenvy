package ru.xenvy.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;
import java.util.ArrayList;
import java.util.List;

/**
 * Titik-titik yang berputar sebagai orbit, lalu sesaat berkumpul membentuk bintang 4 sisi
 * (gaya Gemini), lalu membentuk perisai, lalu kembali berputar. Terus berulang sampai
 * pengguna mengetuk layar.
 */
public class OrbitView extends View {

    // jumlah titik per lingkaran orbit, jarak orbit, ukuran titik (x radius), arah dan kecepatan
    private static final int[] COUNTS = {20, 12, 8};
    private static final float[] ORBIT = {1f, 0.62f, 0.30f};
    private static final float[] DOT = {0.05f, 0.04f, 0.06f};
    private static final int[] SPEED = {2, -3, 4}; // bulat agar putaran menyambung mulus tiap siklus
    private static final int TOTAL = 40;           // 20 + 12 + 8

    // bentuk: 0 = orbit, 1 = bintang, 2 = perisai
    private static final int ORBIT_SHAPE = 0;
    private static final int STAR = 1;
    private static final int SHIELD = 2;

    // satu siklus (ms): tahan orbit - ke bintang - tahan bintang - ke perisai - tahan perisai - kembali
    private static final int HOLD_ORBIT = 2400;
    private static final int HOLD_SHAPE = 1500;
    private static final int MORPH = 800;
    private static final int[] SEG_MS = {HOLD_ORBIT, MORPH, HOLD_SHAPE, MORPH, HOLD_SHAPE, MORPH};
    private static final int[] SEG_FROM = {ORBIT_SHAPE, ORBIT_SHAPE, STAR, STAR, SHIELD, SHIELD};
    private static final int[] SEG_TO = {ORBIT_SHAPE, STAR, STAR, SHIELD, SHIELD, ORBIT_SHAPE};
    private static final float CYCLE_MS = 7800f; // jumlah SEG_MS

    private static final float SHAPE_SCALE = 0.9f;  // bentuk relatif terhadap radius orbit
    private static final float SHAPE_DOT = 0.045f;  // ukuran titik saat membentuk bentuk
    private static final int SHAPE_ALPHA = 235;
    private static final int CURVE_STEPS = 60;

    // titik ke-i termasuk lingkaran mana dan urutannya di dalam lingkaran itu
    private static final int[] RING_OF = new int[TOTAL];
    private static final int[] J_OF = new int[TOTAL];

    static {
        int k = 0;
        for (int r = 0; r < COUNTS.length; r++) {
            for (int j = 0; j < COUNTS[r]; j++) {
                RING_OF[k] = r;
                J_OF[k] = j;
                k++;
            }
        }
    }

    // posisi target tiap titik dalam koordinat satuan (-1..1), dihitung sekali
    private final float[] star = new float[TOTAL * 2];
    private final float[] shield = new float[TOTAL * 2];

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ValueAnimator animator;
    private float cycleMs;   // 0..CYCLE_MS, berulang
    private float progress;  // 0..1 per siklus, dipakai untuk putaran orbit

    // hasil place(): posisi, ukuran, dan alpha satu titik pada satu bentuk
    private float px;
    private float py;
    private float pDot;
    private float pAlpha;

    public OrbitView(Context context) {
        this(context, null);
    }

    public OrbitView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(Ui.BLUE);
        buildStar();
        buildShield();
        animator = ValueAnimator.ofFloat(0f, CYCLE_MS);
        animator.setDuration((long) CYCLE_MS);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                cycleMs = (Float) a.getAnimatedValue();
                progress = cycleMs / CYCLE_MS;
                invalidate();
            }
        });
    }

    public void start() {
        if (!animator.isRunning()) {
            animator.start();
        }
    }

    public void stop() {
        animator.cancel();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        start();
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float radius = Math.min(cx, cy) * 0.92f;
        paint.setStyle(Paint.Style.FILL);

        // cari segmen animasi yang sedang berjalan
        float t = cycleMs;
        int seg = 0;
        while (seg < SEG_MS.length - 1 && t >= SEG_MS[seg]) {
            t -= SEG_MS[seg];
            seg++;
        }
        int from = SEG_FROM[seg];
        int to = SEG_TO[seg];
        float e = from == to ? 0f : smooth(t / SEG_MS[seg]);

        for (int i = 0; i < TOTAL; i++) {
            place(from, i, cx, cy, radius);
            float x0 = px;
            float y0 = py;
            float r0 = pDot;
            float a0 = pAlpha;
            place(to, i, cx, cy, radius);

            float x = lerp(x0, px, e);
            float y = lerp(y0, py, e);
            float r = lerp(r0, pDot, e);
            float a = lerp(a0, pAlpha, e);
            paint.setAlpha((int) Math.max(0f, Math.min(255f, a)));
            canvas.drawCircle(x, y, r, paint);
        }
    }

    /** Hitung posisi, ukuran, dan alpha titik i untuk bentuk s. Hasil disimpan di px, py, pDot, pAlpha. */
    private void place(int s, int i, float cx, float cy, float radius) {
        if (s == ORBIT_SHAPE) {
            int r = RING_OF[i];
            int j = J_OF[i];
            int n = COUNTS[r];
            double angle = Math.toRadians(360.0 * j / n + progress * 360.0 * SPEED[r] - 90);
            float orbit = radius * ORBIT[r];
            px = cx + (float) (Math.cos(angle) * orbit);
            py = cy + (float) (Math.sin(angle) * orbit);
            pDot = radius * DOT[r];
            // gelombang kecerahan yang ikut berputar
            double wave = 0.5 + 0.5 * Math.cos(2 * Math.PI * ((double) j / n - progress * SPEED[r]));
            pAlpha = 255f * (float) (0.18 + 0.82 * wave);
        } else {
            float[] pts = s == STAR ? star : shield;
            float scale = radius * SHAPE_SCALE;
            px = cx + pts[2 * i] * scale;
            py = cy + pts[2 * i + 1] * scale;
            pDot = radius * SHAPE_DOT;
            pAlpha = SHAPE_ALPHA;
        }
    }

    // ------------------------------------------------------------ bentuk

    /** Bintang 4 sisi: kurva astroid (sisi cekung, empat ujung runcing). */
    private void buildStar() {
        List<float[]> poly = new ArrayList<>();
        int steps = 720;
        for (int k = 0; k < steps; k++) {
            double t = 2 * Math.PI * k / steps;
            double c = Math.cos(t);
            double s = Math.sin(t);
            poly.add(new float[]{
                    (float) (Math.signum(c) * Math.pow(Math.abs(c), 3)),
                    (float) (Math.signum(s) * Math.pow(Math.abs(s), 3))});
        }
        resample(poly, star);
    }

    /** Perisai: sisi atas datar, sisi tegak, lalu melengkung ke ujung bawah. */
    private void buildShield() {
        float centerY = 0.09f; // bentuk digeser agar pusat bounding box di tengah
        List<float[]> poly = new ArrayList<>();
        addPoint(poly, -0.78f, -0.82f - centerY);               // sudut kiri atas
        addPoint(poly, 0.78f, -0.82f - centerY);                // sudut kanan atas
        addCurve(poly, 0.78f, 0.05f, 0.78f, 0.60f, 0.38f, 0.92f, 0f, 1.00f, centerY); // kanan turun ke bawah
        addCurve(poly, 0f, 1.00f, -0.38f, 0.92f, -0.78f, 0.60f, -0.78f, 0.05f, centerY);
        addPoint(poly, -0.78f, 0.05f - centerY);                // sisi kiri naik
        resample(poly, shield);
    }

    private static void addPoint(List<float[]> poly, float x, float y) {
        poly.add(new float[]{x, y});
    }

    /** Tambah titik kurva Bezier kubik (titik awal ikut, titik akhir tidak agar tidak dobel). */
    private static void addCurve(List<float[]> poly, float x0, float y0, float x1, float y1,
                                 float x2, float y2, float x3, float y3, float offsetY) {
        for (int k = 0; k < CURVE_STEPS; k++) {
            float t = k / (float) CURVE_STEPS;
            float u = 1 - t;
            float x = u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x3;
            float y = u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y3;
            poly.add(new float[]{x, y - offsetY});
        }
    }

    /** Ambil TOTAL titik berjarak sama di sepanjang poligon tertutup. */
    private static void resample(List<float[]> poly, float[] out) {
        int n = poly.size();
        float[] seg = new float[n];
        float total = 0f;
        for (int i = 0; i < n; i++) {
            float[] a = poly.get(i);
            float[] b = poly.get((i + 1) % n);
            seg[i] = (float) Math.hypot(b[0] - a[0], b[1] - a[1]);
            total += seg[i];
        }
        int k = 0;
        float acc = 0f;
        for (int i = 0; i < TOTAL; i++) {
            float target = total * i / TOTAL;
            while (k < n - 1 && acc + seg[k] < target) {
                acc += seg[k];
                k++;
            }
            float[] a = poly.get(k);
            float[] b = poly.get((k + 1) % n);
            float t = seg[k] > 0f ? (target - acc) / seg[k] : 0f;
            out[2 * i] = a[0] + (b[0] - a[0]) * t;
            out[2 * i + 1] = a[1] + (b[1] - a[1]) * t;
        }
    }

    private static float smooth(float x) {
        float c = Math.max(0f, Math.min(1f, x));
        return c * c * (3f - 2f * c);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
