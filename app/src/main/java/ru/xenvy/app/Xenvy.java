package ru.xenvy.app;

import android.app.Application;

/** Memuat tema yang tersimpan sebelum layar pertama dibuat. */
public class Xenvy extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        Ui.loadTheme(this);
    }
}
