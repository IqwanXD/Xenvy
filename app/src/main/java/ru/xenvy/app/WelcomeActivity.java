package ru.xenvy.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Layar pembuka: animasi orbit yang berubah menjadi bintang lalu perisai, dengan teks sambutan.
 * Hanya tampil sekali, yaitu saat pertama kali aplikasi dibuka. Ketuk di mana saja untuk masuk.
 */
public class WelcomeActivity extends Activity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private OrbitView orbit;
    private LinearLayout textBlock;
    private boolean leaving;

    private final Runnable openMain = new Runnable() {
        @Override
        public void run() {
            openMainScreen(true);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.edgeToEdge(this);
        if (Ui.welcomeSeen(this)) {
            // sudah pernah tampil: langsung ke layar utama tanpa splash
            openMainScreen(false);
            return;
        }
        Ui.markWelcomeSeen(this);
        buildUi();
        playIntro();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(openMain);
        super.onDestroy();
    }

    private void openMainScreen(boolean animate) {
        startActivity(new Intent(this, MainActivity.class));
        if (animate) {
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        } else {
            overridePendingTransition(0, 0);
        }
        finish();
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(Ui.gradient(Ui.BG_TOP, Ui.BG_MID, Ui.BG_BOTTOM));
        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                leave();
            }
        });

        final int pad = Ui.dp(this, 28);

        orbit = new OrbitView(this);
        FrameLayout.LayoutParams olp = new FrameLayout.LayoutParams(
                Ui.dp(this, 300), Ui.dp(this, 300), Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        olp.topMargin = Ui.dp(this, 120);
        root.addView(orbit, olp);

        textBlock = new LinearLayout(this);
        textBlock.setOrientation(LinearLayout.VERTICAL);
        textBlock.setPadding(pad, 0, pad, pad);

        TextView title = new TextView(this);
        String headline = "Ada yang Baru!\nHanya untuk Anda";
        SpannableString span = new SpannableString(headline);
        int start = headline.indexOf("Hanya");
        span.setSpan(new ForegroundColorSpan(Ui.BLUE), start, start + "Hanya".length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        title.setText(span);
        title.setTextColor(Ui.TEXT_MAIN);
        title.setTextSize(40);
        title.setTypeface(Ui.font(this), Typeface.BOLD);
        textBlock.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Duduk santai, biarkan Xenvy yang bekerja. "
                + "Koneksi aman Anda siap dalam sekejap.");
        sub.setTextColor(Ui.TEXT_SUB);
        sub.setTextSize(18);
        sub.setTypeface(Ui.font(this));
        sub.setPadding(0, Ui.dp(this, 14), 0, 0);
        textBlock.addView(sub);

        root.addView(textBlock, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM));

        Ui.onInsets(root, new Ui.InsetsListener() {
            @Override
            public void onInsets(int top, int bottom) {
                textBlock.setPadding(pad, 0, pad, pad + bottom);
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) orbit.getLayoutParams();
                lp.topMargin = Ui.dp(WelcomeActivity.this, 120) + top;
                orbit.setLayoutParams(lp);
            }
        });

        setContentView(root);
    }

    private void playIntro() {
        orbit.setAlpha(0f);
        orbit.setScaleX(0.6f);
        orbit.setScaleY(0.6f);
        orbit.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(900).setInterpolator(new DecelerateInterpolator()).start();

        textBlock.setAlpha(0f);
        textBlock.setTranslationY(Ui.dp(this, 40));
        textBlock.animate().alpha(1f).translationY(0f).setStartDelay(350)
                .setDuration(800).setInterpolator(new DecelerateInterpolator()).start();
    }

    private void leave() {
        if (leaving) {
            return;
        }
        leaving = true;
        orbit.animate().scaleX(1.8f).scaleY(1.8f).alpha(0f)
                .setDuration(550).setInterpolator(new AccelerateInterpolator()).start();
        textBlock.animate().alpha(0f).translationY(-Ui.dp(this, 20)).setDuration(350).start();
        handler.postDelayed(openMain, 500);
    }
}
