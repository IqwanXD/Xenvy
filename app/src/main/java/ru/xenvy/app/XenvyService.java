package ru.xenvy.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pemilik koneksi proxy. Berjalan sebagai foreground service dengan notifikasi berisi tombol
 * Hentikan. Karena status hidup di service, bukan di activity, koneksi tetap aktif saat
 * aplikasi ditutup dari layar, dan layar utama menampilkan status yang benar saat dibuka lagi.
 */
public class XenvyService extends Service {

    static final int OFF = 0;
    static final int CONNECTING = 1;
    static final int ON = 2;
    static final int STOPPING = 3;

    private static final String ACTION_CONNECT = "ru.xenvy.app.action.CONNECT";
    private static final String ACTION_DISCONNECT = "ru.xenvy.app.action.DISCONNECT";
    private static final String EXTRA_CODE = "code";
    private static final String EXTRA_NAME = "name";
    private static final String CHANNEL_ID = "xenvy_status";
    private static final int NOTIFICATION_ID = 1;

    /** Snapshot status untuk UI. Objek ini tidak berubah setelah dibuat. */
    static final class State {
        final int state;
        final String code;          // null = semua negara
        final String countryName;
        final String proxy;         // null jika belum terhubung
        final long latencyMs;
        final long connectedAt;     // System.currentTimeMillis(), 0 jika belum terhubung
        final String notice;        // pesan tambahan, null jika tidak ada
        final boolean noticeError;

        State(int state, String code, String countryName, String proxy, long latencyMs,
              long connectedAt, String notice, boolean noticeError) {
            this.state = state;
            this.code = code;
            this.countryName = countryName;
            this.proxy = proxy;
            this.latencyMs = latencyMs;
            this.connectedAt = connectedAt;
            this.notice = notice;
            this.noticeError = noticeError;
        }
    }

    /** Penerima status dari service. Dipanggil di thread utama. */
    interface Observer {
        void onState(State s);
        void onSpeed(double downMbps, double upMbps);
    }

    private static final List<Observer> observers = new CopyOnWriteArrayList<>();
    private static volatile State current = new State(OFF, null, null, null, 0, 0, null, false);
    private static volatile boolean running;

    /** Daftarkan observer dan langsung kirim status terakhir. */
    static void addObserver(Observer o) {
        observers.add(o);
        o.onState(current);
    }

    static void removeObserver(Observer o) {
        observers.remove(o);
    }

    static boolean isRunning() {
        return running;
    }

    /** Mulai koneksi ke negara tertentu (code null = semua negara). */
    static void connect(Context c, String code, String name) {
        Intent i = new Intent(c, XenvyService.class)
                .setAction(ACTION_CONNECT)
                .putExtra(EXTRA_CODE, code)
                .putExtra(EXTRA_NAME, name);
        if (Build.VERSION.SDK_INT >= 26) {
            c.startForegroundService(i);
        } else {
            c.startService(i);
        }
    }

    static void disconnect(Context c) {
        if (running) {
            c.startService(new Intent(c, XenvyService.class).setAction(ACTION_DISCONNECT));
        }
    }

    private ProxyController proxy;
    private int state = OFF;
    private String code;
    private String countryName;
    private String proxyAddr;
    private long latency;
    private long connectedAt;
    private String notice;
    private boolean noticeError;
    private int attempt;     // naik setiap percobaan dibatalkan, agar hasil lama diabaikan

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        createChannel();
        proxy = new ProxyController(this);
        proxy.setListener(new ProxyController.Listener() {
            @Override
            public void onLatency(String address, long latencyMs) {
                if (state == ON && address.equals(proxyAddr)) {
                    latency = latencyMs;
                    if (!noticeError) {
                        notice = null;
                    }
                    publish();
                }
            }

            @Override
            public void onSwitch(String address, long latencyMs) {
                if (state != ON) {
                    return;
                }
                proxyAddr = address;
                latency = latencyMs;
                notice = null;
                noticeError = false;
                publish();
            }

            @Override
            public void onSpeed(double downMbps, double upMbps) {
                for (Observer o : observers) {
                    o.onSpeed(downMbps, upMbps);
                }
            }

            @Override
            public void onNotice(String text, boolean error) {
                if (state != ON) {
                    return;
                }
                notice = text;
                noticeError = error;
                publish();
            }
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // wajib memanggil startForeground dalam 5 detik setelah startForegroundService
        startForeground(NOTIFICATION_ID, buildNotification());
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_CONNECT.equals(action)) {
                doConnect(intent.getStringExtra(EXTRA_CODE), intent.getStringExtra(EXTRA_NAME));
            } else if (ACTION_DISCONNECT.equals(action)) {
                doDisconnect();
            }
        }
        if (state == OFF) {
            // tidak ada koneksi yang perlu dijaga: lepas dari foreground dan hentikan service
            stopForeground(true);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (state != OFF && proxy != null) {
            // service dihentikan sistem tanpa pemutusan normal: pastikan proxy sistem dibersihkan
            proxy.clearOnExit();
            state = OFF;
            proxyAddr = null;
            connectedAt = 0;
            publish();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void doConnect(String newCode, String newName) {
        if (state != OFF) {
            return;
        }
        final int id = ++attempt;
        code = newCode;
        countryName = newName == null ? CountryPicker.ALL_LABEL : newName;
        proxyAddr = null;
        latency = 0;
        connectedAt = 0;
        notice = null;
        noticeError = false;
        state = CONNECTING;
        publish();

        proxy.connect(newCode, new ProxyController.Callback() {
            @Override
            public void onResult(String address, long latencyMs, String error) {
                if (id != attempt) {
                    // dibatalkan saat proses: hapus proxy yang terlanjur terpasang
                    if (address != null) {
                        proxy.clear(null);
                    }
                    return;
                }
                if (address == null) {
                    fail(error);
                    return;
                }
                proxyAddr = address;
                latency = latencyMs;
                connectedAt = System.currentTimeMillis();
                state = ON;
                publish();
            }
        });
    }

    private void fail(String error) {
        state = OFF;
        proxyAddr = null;
        notice = error;
        noticeError = true;
        publish();
        stopForeground(true);
        stopSelf();
    }

    private void doDisconnect() {
        if (state == OFF || state == STOPPING) {
            return;
        }
        attempt++;
        state = STOPPING;
        notice = null;
        noticeError = false;
        publish();
        proxy.clear(new ProxyController.ClearCallback() {
            @Override
            public void onCleared(boolean ok) {
                if (ok) {
                    state = OFF;
                    proxyAddr = null;
                    latency = 0;
                    connectedAt = 0;
                    publish();
                    stopForeground(true);
                    stopSelf();
                } else {
                    // proxy masih terpasang: kembali ke status sebelumnya dan minta coba lagi
                    state = proxyAddr != null ? ON : OFF;
                    notice = "Gagal mematikan proxy, coba lagi";
                    noticeError = true;
                    publish();
                }
            }
        });
    }

    /** Kirim status ke observer dan perbarui notifikasi. */
    private void publish() {
        current = new State(state, code, countryName, proxyAddr, latency, connectedAt, notice, noticeError);
        for (Observer o : observers) {
            o.onState(current);
        }
        if (running) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.notify(NOTIFICATION_ID, buildNotification());
        }
    }

    private Notification buildNotification() {
        String text;
        switch (state) {
            case CONNECTING:
                text = "Mencari proxy...";
                break;
            case ON:
                text = "Terhubung · " + countryName + " · " + proxyAddr;
                break;
            case STOPPING:
                text = "Mematikan...";
                break;
            default:
                text = "Terputus";
                break;
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_xenvy)
                .setContentTitle("Xenvy")
                .setContentText(text)
                .setContentIntent(openAppIntent())
                .setOngoing(true)
                .setShowWhen(false);
        if (state != OFF) {
            b.addAction(0, "Hentikan", stopIntent());
        }
        return b.build();
    }

    private PendingIntent openAppIntent() {
        Intent i = new Intent(this, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private PendingIntent stopIntent() {
        Intent i = new Intent(this, XenvyService.class).setAction(ACTION_DISCONNECT);
        return PendingIntent.getService(this, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Status koneksi", NotificationManager.IMPORTANCE_LOW);
            channel.setShowBadge(false);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(channel);
        }
    }
}
