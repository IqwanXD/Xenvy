package ru.xenvy.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Toast;
import android.widget.TextView;
import java.util.Locale;

/** Warna (mengikuti tema), ukuran, font, toast, dan helper umum. Tanpa androidx / appcompat. */
final class Ui {

    // warna yang berubah mengikuti tema, diisi oleh applyTheme()
    static int BG_TOP, BG_MID, BG_BOTTOM, BG_MAIN_MID, BG_MAIN_BOTTOM;
    static int TEXT_MAIN, TEXT_SUB, OFF_ICON, ERROR;
    static int CARD, CARD_STROKE, CARD_SELECTED, RING;
    static int TOAST_BG, TOAST_TEXT;

    // warna yang sama di kedua tema
    static final int BLUE = 0xFF3D7BFF;
    static final int BLUE_DEEP = 0xFF1E3BFF;

    static final String PREFS = "koneksi_aman";
    private static final String KEY_WELCOME_SEEN = "welcome_seen";
    private static final String KEY_DARK = "dark_theme";
    private static final String FONT_PATH = "font/me.ttf";

    private static boolean dark = true;
    private static Typeface appFont;

    static {
        applyTheme(true);
    }

    interface InsetsListener {
        void onInsets(int top, int bottom);
    }

    private Ui() {
    }

    static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    /** Font aplikasi dari assets/font/me.ttf. Dimuat sekali lalu dipakai ulang. */
    static Typeface font(Context c) {
        if (appFont == null) {
            try {
                appFont = Typeface.createFromAsset(c.getAssets(), FONT_PATH);
            } catch (RuntimeException e) {
                appFont = Typeface.DEFAULT;
            }
        }
        return appFont;
    }

    /** ID drawable bendera vektor untuk kode negara ISO 2 huruf; fallback ke bendera "xx". */
    static int flagResId(Context c, String code) {
        String key = code == null ? "xx" : code.toLowerCase(Locale.ROOT);
        int id = c.getResources().getIdentifier("flag_" + key, "drawable", c.getPackageName());
        if (id == 0) {
            id = c.getResources().getIdentifier("flag_xx", "drawable", c.getPackageName());
        }
        return id;
    }

    static boolean welcomeSeen(Context c) {
        return prefs(c).getBoolean(KEY_WELCOME_SEEN, false);
    }

    static void markWelcomeSeen(Context c) {
        prefs(c).edit().putBoolean(KEY_WELCOME_SEEN, true).apply();
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ tema

    static boolean isDark() {
        return dark;
    }

    /** Muat tema yang tersimpan. Dipanggil sekali saat aplikasi dibuka. */
    static void loadTheme(Context c) {
        applyTheme(prefs(c).getBoolean(KEY_DARK, true));
    }

    static void setDark(Context c, boolean value) {
        applyTheme(value);
        prefs(c).edit().putBoolean(KEY_DARK, value).apply();
    }

    private static void applyTheme(boolean isDark) {
        dark = isDark;
        if (isDark) {
            BG_TOP = 0xFF05071A;
            BG_MID = 0xFF070B2A;
            BG_BOTTOM = 0xFF1B2BD6;
            BG_MAIN_MID = 0xFF060C3A;
            BG_MAIN_BOTTOM = 0xFF0A1247;
            TEXT_MAIN = 0xFFFFFFFF;
            TEXT_SUB = 0xFF9AA6D6;
            OFF_ICON = 0xFF8FA3E6;
            ERROR = 0xFFFF8A8A;
            CARD = 0xFF101838;
            CARD_STROKE = 0xFF203273;
            CARD_SELECTED = 0xFF17265E;
            RING = 0xFF2B3B8F;
            TOAST_BG = 0xFFFFFFFF;
            TOAST_TEXT = 0xFF0B1240;
        } else {
            BG_TOP = 0xFFF4F7FF;
            BG_MID = 0xFFE3EBFF;
            BG_BOTTOM = 0xFFC7D6FF;
            BG_MAIN_MID = 0xFFE9EFFF;
            BG_MAIN_BOTTOM = 0xFFD6E1FF;
            TEXT_MAIN = 0xFF0B1240;
            TEXT_SUB = 0xFF5A6794;
            OFF_ICON = 0xFF7F8FC4;
            ERROR = 0xFFD63A3A;
            CARD = 0xFFFFFFFF;
            CARD_STROKE = 0xFFC5D2F5;
            CARD_SELECTED = 0xFFE2EAFF;
            RING = 0xFFB3C3EE;
            TOAST_BG = 0xFF101838;
            TOAST_TEXT = 0xFFFFFFFF;
        }
    }

    // ------------------------------------------------------------- gambar

    static GradientDrawable rounded(int fill, int radiusPx, int strokeColor, int strokePx) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        if (strokePx > 0) {
            g.setStroke(strokePx, strokeColor);
        }
        return g;
    }

    static GradientDrawable gradient(int top, int middle, int bottom) {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, middle, bottom});
    }

    /**
     * Konten digambar sampai tepi layar, status bar dan navigation bar TETAP tampil
     * tetapi transparan, tanpa scrim/lapisan kontras dan tanpa mode fullscreen.
     * Ikon bar mengikuti tema: terang di tema gelap, gelap di tema terang.
     */
    static void edgeToEdge(Activity activity) {
        Window w = activity.getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setBackgroundDrawable(new ColorDrawable(BG_TOP));
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            w.setNavigationBarContrastEnforced(false);
            w.setStatusBarContrastEnforced(false);
        }
        int flags = 0;
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
        } else {
            // hanya LAYOUT_FULLSCREEN (konten menggambar di belakang bar), bar tetap terlihat
            flags |= View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        }
        if (!dark) {
            if (Build.VERSION.SDK_INT >= 23) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        w.getDecorView().setSystemUiVisibility(flags);
    }

    /** Ambil tinggi status bar dan navigation bar agar konten tidak tertutup. */
    static void onInsets(View view, final InsetsListener listener) {
        view.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                listener.onInsets(insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetBottom());
                return insets;
            }
        });
    }

    /**
     * Toast gaya M3 seperti di WeDesign: kartu inverse surface, sudut membulat 16dp, teks kontras.
     * Tema gelap: kartu putih dengan teks gelap. Tema terang: kebalikannya.
     */
    static void toast(Context c, String message) {
        TextView t = new TextView(c);
        t.setText(message);
        t.setTextSize(14);
        t.setTextColor(TOAST_TEXT);
        t.setTypeface(font(c));
        int ph = dp(c, 14);
        int pw = dp(c, 20);
        t.setPadding(pw, ph, pw, ph);
        t.setBackground(rounded(TOAST_BG, dp(c, 16), Color.TRANSPARENT, 0));
        t.setElevation(dp(c, 10));

        Toast toast = new Toast(c.getApplicationContext());
        toast.setView(t);
        toast.setDuration(Toast.LENGTH_SHORT);
        toast.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, dp(c, 100));
        toast.show();
    }
}
