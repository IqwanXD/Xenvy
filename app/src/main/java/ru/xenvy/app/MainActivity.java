package ru.xenvy.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Layar utama: pilih negara, tombol power, durasi koneksi, dan kecepatan realtime.
 * Tidak memiliki koneksi sendiri: status dan kendali berasal dari XenvyService, sehingga
 * koneksi tetap berjalan saat layar ini ditutup dan status tampil benar saat dibuka lagi.
 */
public class MainActivity extends Activity {

    private final Handler handler = new Handler(Looper.getMainLooper());

    private List<ProxyController.Country> countries = new ArrayList<>();
    private String selectedCode;                       // null = semua negara
    private String selectedName = CountryPicker.ALL_LABEL;
    private XenvyService.State last;                   // status terakhir dari service
    private double lastDown;
    private double lastUp;

    private LinearLayout column;
    private View countryRow;
    private ImageView countryFlag;
    private TextView countryName;
    private PowerButtonView powerButton;
    private TextView pill;
    private TextView statusText;
    private TextView timerText;
    private TextView downText;
    private TextView upText;

    private final XenvyService.Observer observer = new XenvyService.Observer() {
        @Override
        public void onState(XenvyService.State s) {
            applyState(s, true);
        }

        @Override
        public void onSpeed(double downMbps, double upMbps) {
            if (last == null || last.state != XenvyService.ON) {
                return;
            }
            lastDown = downMbps;
            lastUp = upMbps;
            renderSpeeds();
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (last == null || last.state != XenvyService.ON) {
                return;
            }
            timerText.setText(formatDuration(System.currentTimeMillis() - last.connectedAt));
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.edgeToEdge(this);
        ProxyController pc = new ProxyController(this);
        if (!XenvyService.isRunning() && pc.activeProxy() != null) {
            // sisa proxy dari proses yang sudah mati, tidak ada service yang mengelolanya
            pc.clear(null);
        }
        buildUi();
        loadCountries();
    }

    @Override
    protected void onStart() {
        super.onStart();
        XenvyService.addObserver(observer);
    }

    @Override
    protected void onStop() {
        XenvyService.removeObserver(observer);
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (last != null && last.state == XenvyService.ON) {
            handler.removeCallbacks(ticker);
            handler.post(ticker);
        }
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        // Sengaja tidak menghapus proxy di sini: koneksi dikelola XenvyService.
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** Tampilkan status dari service. animate false dipakai saat tampilan baru dibangun ulang. */
    private void applyState(XenvyService.State s, boolean animate) {
        last = s;
        boolean on = s.state == XenvyService.ON;
        if (animate) {
            powerButton.setConnected(on);
        } else {
            powerButton.setConnectedNow(on);
        }
        if (s.state != XenvyService.OFF) {
            // saat terhubung, negara yang tampil adalah negara yang sedang dipakai
            setCountry(s.code, s.countryName);
        }

        switch (s.state) {
            case XenvyService.CONNECTING:
                pill.setText("Mencari proxy");
                pill.setTextColor(Ui.TEXT_SUB);
                statusText.setText(s.code == null
                        ? "Menguji daftar proxy..."
                        : "Menguji proxy " + s.countryName + "...");
                statusText.setTextColor(Ui.TEXT_SUB);
                break;
            case XenvyService.ON:
                pill.setText("Terhubung");
                pill.setTextColor(Ui.BLUE);
                if (s.notice != null) {
                    statusText.setText(s.notice);
                    statusText.setTextColor(s.noticeError ? Ui.ERROR : Ui.TEXT_SUB);
                } else {
                    statusText.setText("Lewat proxy " + s.proxy + " · " + s.latencyMs + " ms");
                    statusText.setTextColor(Ui.TEXT_MAIN);
                }
                break;
            case XenvyService.STOPPING:
                pill.setText("Mematikan...");
                pill.setTextColor(Ui.TEXT_SUB);
                statusText.setText("Menghapus proxy sistem...");
                statusText.setTextColor(Ui.TEXT_SUB);
                break;
            default:
                pill.setText("Terputus");
                pill.setTextColor(Ui.TEXT_SUB);
                if (s.notice != null) {
                    statusText.setText(s.notice);
                    statusText.setTextColor(s.noticeError ? Ui.ERROR : Ui.TEXT_SUB);
                } else {
                    statusText.setText("Ketuk untuk menghubungkan");
                    statusText.setTextColor(Ui.TEXT_SUB);
                }
                break;
        }

        handler.removeCallbacks(ticker);
        if (on) {
            handler.post(ticker);
        } else {
            timerText.setText("00:00:00");
            lastDown = 0;
            lastUp = 0;
            renderSpeeds();
        }
    }

    private void renderSpeeds() {
        downText.setText(formatSpeed(lastDown));
        upText.setText(formatSpeed(lastUp));
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(Ui.gradient(Ui.BG_TOP, Ui.BG_MAIN_MID, Ui.BG_MAIN_BOTTOM));

        final int pad = Ui.dp(this, 20);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setPadding(pad, pad, pad, pad);
        root.addView(column, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        // ikon tema di kiri judul: matahari saat gelap (ke terang), bulan saat terang (ke gelap)
        ThemeIconView themeIcon = new ThemeIconView(this, !Ui.isDark());
        themeIcon.setBackground(Ui.rounded(Ui.CARD, Ui.dp(this, 12), Ui.CARD_STROKE, Ui.dp(this, 1)));
        themeIcon.setClickable(true);
        themeIcon.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleTheme();
            }
        });
        LinearLayout.LayoutParams themeLp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40));
        themeLp.rightMargin = Ui.dp(this, 12);
        header.addView(themeIcon, themeLp);

        TextView title = text("Xenvy", 21, Ui.TEXT_MAIN, true);
        header.addView(title, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        pill = text("Terputus", 13, Ui.TEXT_SUB, false);
        pill.setGravity(Gravity.CENTER);
        int ph = Ui.dp(this, 6);
        int pw = Ui.dp(this, 14);
        pill.setPadding(pw, ph, pw, ph);
        pill.setBackground(Ui.rounded(Ui.CARD, Ui.dp(this, 20), Ui.CARD_STROKE, Ui.dp(this, 1)));
        header.addView(pill);
        column.addView(header, matchWrap());

        // pilih negara (dropdown dengan bendera vektor)
        countryRow = buildCountryRow();
        LinearLayout.LayoutParams rowLp = matchWrap();
        rowLp.topMargin = Ui.dp(this, 16);
        column.addView(countryRow, rowLp);
        setCountry(selectedCode, selectedName);

        column.addView(spacer(1f));

        // tombol power di tengah
        powerButton = new PowerButtonView(this);
        powerButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggle();
            }
        });
        int big = Ui.dp(this, 220);
        column.addView(powerButton, new LinearLayout.LayoutParams(big, big));

        statusText = text("Ketuk untuk menghubungkan", 15, Ui.TEXT_SUB, false);
        column.addView(statusText, withTop(Ui.dp(this, 28)));

        timerText = text("00:00:00", 46, Ui.TEXT_MAIN, true);
        timerText.setLetterSpacing(0.04f);
        column.addView(timerText, withTop(Ui.dp(this, 4)));

        column.addView(spacer(1f));

        // kartu kecepatan realtime
        LinearLayout speeds = new LinearLayout(this);
        speeds.setOrientation(LinearLayout.HORIZONTAL);
        downText = text("0,0", 26, Ui.TEXT_MAIN, true);
        upText = text("0,0", 26, Ui.TEXT_MAIN, true);
        speeds.addView(speedCard("Unduh", true, downText), cardParams());
        speeds.addView(speedCard("Unggah", false, upText), cardParams());
        column.addView(speeds, matchWrap());

        Ui.onInsets(root, new Ui.InsetsListener() {
            @Override
            public void onInsets(int top, int bottom) {
                column.setPadding(pad, pad + top, pad, pad + bottom);
            }
        });

        setContentView(root);
    }

    private View buildCountryRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int ph = Ui.dp(this, 12);
        int pw = Ui.dp(this, 16);
        row.setPadding(pw, ph, pw, ph);
        row.setBackground(Ui.rounded(Ui.CARD, Ui.dp(this, 16), Ui.CARD_STROKE, Ui.dp(this, 1)));

        countryFlag = new ImageView(this);
        countryFlag.setScaleType(ImageView.ScaleType.FIT_XY);
        row.addView(countryFlag, new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 20)));

        countryName = text(CountryPicker.ALL_LABEL, 15, Ui.TEXT_MAIN, false);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nlp.leftMargin = Ui.dp(this, 12);
        row.addView(countryName, nlp);

        // panah bawah (dropdown)
        row.addView(new ArrowView(this, false, Ui.TEXT_SUB),
                new LinearLayout.LayoutParams(Ui.dp(this, 12), Ui.dp(this, 12)));

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCountryPicker();
            }
        });
        return row;
    }

    private void setCountry(String code, String name) {
        selectedCode = code;
        selectedName = name;
        countryName.setText(name);
        countryFlag.setImageResource(Ui.flagResId(this, code));
    }

    private boolean hasCountry(String code) {
        for (ProxyController.Country c : countries) {
            if (c.code.equals(code)) {
                return true;
            }
        }
        return false;
    }

    private void loadCountries() {
        new ProxyController(this).loadCountries(new ProxyController.CountriesCallback() {
            @Override
            public void onCountries(List<ProxyController.Country> list) {
                countries = list;
                if (selectedCode != null && !hasCountry(selectedCode)) {
                    setCountry(null, CountryPicker.ALL_LABEL);
                }
            }
        });
    }

    private void toggle() {
        if (last == null) {
            return;
        }
        if (last.state == XenvyService.OFF) {
            XenvyService.connect(this, selectedCode, selectedName);
        } else if (last.state == XenvyService.CONNECTING || last.state == XenvyService.ON) {
            XenvyService.disconnect(this);
        }
    }

    private void openCountryPicker() {
        if (last != null && last.state != XenvyService.OFF) {
            Ui.toast(this, "Matikan dulu untuk mengganti negara");
            return;
        }
        CountryPicker.show(this, countryRow, countries, selectedCode, new CountryPicker.Listener() {
            @Override
            public void onPick(String code, String name) {
                setCountry(code, name);
            }
        });
    }

    /**
     * Ganti tema gelap/terang. Tampilan dibangun ulang dengan warna baru. Status diambil lagi
     * dari service, jadi koneksi dan timer tidak terpengaruh.
     */
    private void toggleTheme() {
        Ui.setDark(this, !Ui.isDark());
        Ui.edgeToEdge(this);
        buildUi();
        if (last != null) {
            applyState(last, false);
        }
    }

    private static String formatSpeed(double mbps) {
        return String.format(new Locale("id", "ID"), "%.1f", mbps);
    }

    private static String formatDuration(long ms) {
        long total = Math.max(0, ms / 1000);
        return String.format(Locale.US, "%02d:%02d:%02d",
                total / 3600, (total % 3600) / 60, total % 60);
    }

    private View speedCard(String label, boolean download, TextView value) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        card.setPadding(p, p, p, p);
        card.setBackground(Ui.rounded(Ui.CARD, Ui.dp(this, 20), Ui.CARD_STROKE, Ui.dp(this, 1)));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        int icon = Ui.dp(this, 14);
        head.addView(new ArrowView(this, !download, Ui.BLUE), new LinearLayout.LayoutParams(icon, icon));

        TextView name = text(label, 13, Ui.TEXT_SUB, false);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nameLp.leftMargin = Ui.dp(this, 6);
        head.addView(name, nameLp);
        card.addView(head, matchWrap());

        card.addView(value, withTop(Ui.dp(this, 10)));
        card.addView(text("Mb/s", 12, Ui.TEXT_SUB, false));
        return card;
    }

    private TextView text(String content, float sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(content);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setTypeface(Ui.font(this), bold ? Typeface.BOLD : Typeface.NORMAL);
        return tv;
    }

    private View spacer(float weight) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 0, weight));
        return v;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams withTop(int topPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topPx;
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        return lp;
    }

    private LinearLayout.LayoutParams cardParams() {
        int m = Ui.dp(this, 6);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(m, 0, m, 0);
        return lp;
    }
}
