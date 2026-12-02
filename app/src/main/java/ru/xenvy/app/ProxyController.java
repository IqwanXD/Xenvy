package ru.xenvy.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONArray;
import org.json.JSONObject;
import rikka.shizuku.Shizuku;

/**
 * Pilih proxy HTTP gratis yang paling cepat dan stabil:
 * 1. ambil daftar kandidat (JSON, cadangan teks), dibatasi per negara bila dipilih;
 * 2. tes semua kandidat paralel, tiap kandidat harus lolos 3 tes HTTPS berturut-turut;
 * 3. skor = rata-rata latensi + jitter (selisih tes tercepat dan terlambat), yang terkecil menang;
 * 4. sisanya disimpan sebagai cadangan. Monitor memeriksa proxy aktif berkala dan pindah
 *    ke cadangan (atau cari ulang) bila proxy putus atau gagal dua kali berturut-turut.
 *
 * Proxy yang terpasang dicatat di SharedPreferences agar bisa dihapus walau proses mati.
 */
final class ProxyController {

    interface Callback {
        /** address != null jika berhasil; error != null jika gagal. */
        void onResult(String address, long latencyMs, String error);
    }

    interface ClearCallback {
        void onCleared(boolean ok);
    }

    interface CountriesCallback {
        void onCountries(List<Country> countries);
    }

    /** Pembaruan dari monitor dan pengukur kecepatan (sudah dikirim ke thread utama). */
    interface Listener {
        void onLatency(String address, long latencyMs);
        void onSwitch(String address, long latencyMs);
        void onNotice(String text, boolean error);
        /** Kecepatan unduh dan unggah lewat proxy aktif, dalam Mb/s. */
        void onSpeed(double downMbps, double upMbps);
    }

    /** Negara yang tersedia di daftar proxy. */
    static final class Country {
        final String code;
        final String name;
        final int count;

        Country(String code, String name, int count) {
            this.code = code;
            this.name = name;
            this.count = count;
        }
    }

    private static final class Entry {
        final String address;
        final String code;
        final String name;

        Entry(String address, String code, String name) {
            this.address = address;
            this.code = code;
            this.name = name;
        }
    }

    private static final class Scored {
        final String address;
        final long avgMs;
        final long score;

        Scored(String address, long avgMs, long score) {
            this.address = address;
            this.avgMs = avgMs;
            this.score = score;
        }
    }

    private static final String LIST_URL =
            "https://api.proxyscrape.com/v4/free-proxy-list/get"
                    + "?request=display_proxies&protocol=http&anonymity=elite&ssl=yes";
    private static final String TEST_URL = "https://www.gstatic.com/generate_204";
    private static final String KEY_ACTIVE = "active_proxy";

    private static final int MAX_CANDIDATES = 60;     // kandidat yang dites
    private static final int MAX_BYTES = 512 * 1024;
    private static final int SAMPLES = 3;             // tes berturut-turut per kandidat
    private static final int CONNECT_TIMEOUT_MS = 3000;
    private static final int READ_TIMEOUT_MS = 3000;
    private static final long MAX_AVG_MS = 1500;      // di atas ini dianggap terlalu lambat
    private static final int PROBE_THREADS = 20;
    private static final long SELECT_BUDGET_MS = 25000;
    private static final long MONITOR_INTERVAL_MS = 25000;
    private static final int FAILS_BEFORE_SWITCH = 2;
    private static final int BACKUPS = 5;

    // pengukur kecepatan: data uji dikirim lewat proxy aktif, bukan trafik seluruh perangkat
    private static final String SPEED_DOWN_URL = "https://speed.cloudflare.com/__down?bytes=262144";
    private static final String SPEED_UP_URL = "https://speed.cloudflare.com/__up";
    private static final int SPEED_UP_BYTES = 131072;
    private static final int SPEED_TIMEOUT_MS = 15000;
    private static final long SPEED_INTERVAL_MS = 1000;

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());

    private volatile Listener listener;
    private volatile Thread monitorThread;
    private volatile Thread speedThread;
    private final AtomicLong generation = new AtomicLong();  // naik setiap monitor dihentikan
    private volatile boolean monitorRunning;
    private volatile String currentAddress;
    private volatile String currentCountry;
    private final List<Scored> backups = new ArrayList<>();

    ProxyController(Context context) {
        app = context.getApplicationContext();
    }

    void setListener(Listener l) {
        listener = l;
    }

    /** Proxy yang tercatat masih terpasang, atau null. */
    String activeProxy() {
        return prefs().getString(KEY_ACTIVE, null);
    }

    private SharedPreferences prefs() {
        return Ui.prefs(app);
    }

    /** Ambil daftar negara (di background). Hasil dikirim ke thread utama. */
    void loadCountries(final CountriesCallback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Country> result = buildCountries(fetchAll());
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onCountries(result);
                    }
                });
            }
        }).start();
    }

    /** countryCode null = semua negara. Seleksi dan pemasangan berjalan di background. */
    void connect(final String countryCode, final Callback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String denied = checkAccess();
                if (denied != null) {
                    post(cb, null, 0, denied);
                    return;
                }
                stopMonitor();
                List<String> list = candidates(countryCode);
                if (list.isEmpty()) {
                    post(cb, null, 0, countryCode == null
                            ? "Gagal mengambil daftar proxy"
                            : "Tidak ada proxy untuk negara ini");
                    return;
                }
                List<Scored> ranked = probeAll(list);
                if (ranked.isEmpty()) {
                    post(cb, null, 0, "Tidak ada proxy yang cepat dan stabil");
                    return;
                }
                Scored best = ranked.get(0);
                setBackups(ranked.subList(1, Math.min(ranked.size(), 1 + BACKUPS)));
                currentCountry = countryCode;
                // catat dulu, supaya tetap bisa dibersihkan walau proses mati di tengah jalan
                prefs().edit().putString(KEY_ACTIVE, best.address).commit();
                if (!applyProxy(best.address)) {
                    prefs().edit().remove(KEY_ACTIVE).commit();
                    setBackups(new ArrayList<Scored>());
                    post(cb, null, 0, "Gagal memasang proxy ke sistem");
                    return;
                }
                currentAddress = best.address;
                post(cb, best.address, best.avgMs, null);
                startMonitor();
            }
        }).start();
    }

    /** Hapus proxy sistem di background. cb boleh null; hasil ke thread utama. */
    void clear(final ClearCallback cb) {
        stopMonitor();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean ok = clearNow();
                if (cb != null) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onCleared(ok);
                        }
                    });
                }
            }
        }).start();
    }

    /** Dipakai saat aplikasi ditutup: tunggu pembersihan selesai (maks. 3 detik). */
    void clearOnExit() {
        stopMonitor();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                clearNow();
            }
        });
        t.start();
        try {
            t.join(3000);
        } catch (InterruptedException ignored) {
        }
    }

    /** Hapus proxy dan pastikan benar-benar kosong (dicek ulang, sampai 3 kali). */
    boolean clearNow() {
        for (int i = 0; i < 3; i++) {
            runCommand("settings put global http_proxy :0");
            String cur = capture("settings get global http_proxy");
            if (isCleared(cur)) {
                currentAddress = null;
                setBackups(new ArrayList<Scored>());
                prefs().edit().remove(KEY_ACTIVE).commit();
                return true;
            }
            sleep(300);
        }
        return false;
    }

    // ---------------------------------------------------------------- seleksi

    /** Tes semua kandidat paralel; hasil diurutkan dari skor terbaik. */
    private static List<Scored> probeAll(List<String> list) {
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(PROBE_THREADS, list.size()));
        List<Callable<Scored>> tasks = new ArrayList<>();
        for (final String address : list) {
            tasks.add(new Callable<Scored>() {
                @Override
                public Scored call() {
                    return evaluate(address);
                }
            });
        }
        List<Scored> out = new ArrayList<>();
        try {
            List<Future<Scored>> futures = pool.invokeAll(tasks, SELECT_BUDGET_MS, TimeUnit.MILLISECONDS);
            for (Future<Scored> f : futures) {
                if (f.isCancelled()) {
                    continue;
                }
                try {
                    Scored s = f.get();
                    if (s != null) {
                        out.add(s);
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (InterruptedException ignored) {
        } finally {
            pool.shutdownNow();
        }
        Collections.sort(out, new Comparator<Scored>() {
            @Override
            public int compare(Scored a, Scored b) {
                return Long.compare(a.score, b.score);
            }
        });
        return out;
    }

    /** Null jika ada satu tes yang gagal atau rata-rata terlalu lambat. */
    private static Scored evaluate(String address) {
        long total = 0;
        long min = Long.MAX_VALUE;
        long max = 0;
        for (int i = 0; i < SAMPLES; i++) {
            long ms = probe(address, TEST_URL);
            if (ms < 0) {
                return null;
            }
            total += ms;
            min = Math.min(min, ms);
            max = Math.max(max, ms);
        }
        long avg = total / SAMPLES;
        if (avg > MAX_AVG_MS) {
            return null;
        }
        return new Scored(address, avg, avg + (max - min));
    }

    /** Latensi satu permintaan HTTPS lewat proxy (ms), atau -1 jika gagal. */
    private static long probe(String address, String url) {
        HttpURLConnection c = null;
        try {
            int colon = address.lastIndexOf(':');
            String host = address.substring(0, colon);
            int port = Integer.parseInt(address.substring(colon + 1));
            Proxy proxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress(host, port));
            c = (HttpURLConnection) new URL(url).openConnection(proxy);
            c.setConnectTimeout(CONNECT_TIMEOUT_MS);
            c.setReadTimeout(READ_TIMEOUT_MS);
            c.setUseCaches(false);
            c.setRequestProperty("Connection", "close");
            long start = System.nanoTime();
            int code = c.getResponseCode();
            long ms = (System.nanoTime() - start) / 1_000_000L;
            return (code == 204 || code == 200) ? ms : -1;
        } catch (Exception e) {
            return -1;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    private List<String> candidates(String countryCode) {
        List<String> out = new ArrayList<>();
        for (Entry e : fetchAll()) {
            if (countryCode == null || countryCode.equalsIgnoreCase(e.code)) {
                out.add(e.address);
                if (out.size() >= MAX_CANDIDATES) {
                    break;
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- monitor

    private void startMonitor() {
        stopMonitor();
        monitorRunning = true;
        final long gen = generation.get();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                monitorLoop();
            }
        }, "proxy-monitor");
        monitorThread = t;
        t.start();

        Thread s = new Thread(new Runnable() {
            @Override
            public void run() {
                speedLoop(gen);
            }
        }, "proxy-speed");
        speedThread = s;
        s.start();
    }

    private void stopMonitor() {
        monitorRunning = false;
        generation.incrementAndGet();
        Thread t = monitorThread;
        monitorThread = null;
        if (t != null) {
            t.interrupt();
        }
        Thread s = speedThread;
        speedThread = null;
        if (s != null) {
            s.interrupt();
        }
    }

    /** Ukur kecepatan unduh dan unggah lewat proxy aktif, berulang sampai monitor dihentikan. */
    private void speedLoop(long gen) {
        while (monitorRunning && gen == generation.get()) {
            String addr = currentAddress;
            if (addr == null) {
                return;
            }
            double down = measureDown(addr);
            double up = measureUp(addr);
            if (gen != generation.get()) {
                return;
            }
            notifySpeed(down, up);
            try {
                Thread.sleep(SPEED_INTERVAL_MS);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Unduh data uji lewat proxy, kecepatan dihitung dari waktu transfer (tanpa waktu sambung). */
    private static double measureDown(String address) {
        HttpURLConnection c = null;
        try {
            c = openThrough(address, SPEED_DOWN_URL);
            InputStream in = c.getInputStream();
            long start = System.nanoTime();
            byte[] buf = new byte[16384];
            long total = 0;
            int k;
            while ((k = in.read(buf)) != -1) {
                total += k;
            }
            in.close();
            return mbps(total, start);
        } catch (Exception e) {
            return 0;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    /** Unggah data uji lewat proxy, kecepatan dihitung dari waktu transfer. */
    private static double measureUp(String address) {
        HttpURLConnection c = null;
        try {
            c = openThrough(address, SPEED_UP_URL);
            c.setDoOutput(true);
            c.setRequestMethod("POST");
            c.setFixedLengthStreamingMode(SPEED_UP_BYTES);
            OutputStream out = c.getOutputStream();
            long start = System.nanoTime();
            byte[] chunk = new byte[16384];
            int sent = 0;
            while (sent < SPEED_UP_BYTES) {
                int n = Math.min(chunk.length, SPEED_UP_BYTES - sent);
                out.write(chunk, 0, n);
                sent += n;
            }
            out.flush();
            out.close();
            if (c.getResponseCode() / 100 != 2) {
                return 0;
            }
            return mbps(SPEED_UP_BYTES, start);
        } catch (Exception e) {
            return 0;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    private static HttpURLConnection openThrough(String address, String url) throws Exception {
        int colon = address.lastIndexOf(':');
        String host = address.substring(0, colon);
        int port = Integer.parseInt(address.substring(colon + 1));
        Proxy proxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress(host, port));
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(proxy);
        c.setConnectTimeout(SPEED_TIMEOUT_MS);
        c.setReadTimeout(SPEED_TIMEOUT_MS);
        c.setUseCaches(false);
        return c;
    }

    /** bit per detik dalam Mb/s: bytes * 8 / (ms * 1000). */
    private static double mbps(long bytes, long startNanos) {
        double ms = (System.nanoTime() - startNanos) / 1_000_000.0;
        return ms <= 0 ? 0 : bytes * 8.0 / (ms * 1000.0);
    }

    private void notifySpeed(final double down, final double up) {
        final Listener l = listener;
        if (l == null) {
            return;
        }
        main.post(new Runnable() {
            @Override
            public void run() {
                l.onSpeed(down, up);
            }
        });
    }

    private void monitorLoop() {
        int fails = 0;
        while (monitorRunning) {
            try {
                Thread.sleep(MONITOR_INTERVAL_MS);
            } catch (InterruptedException e) {
                return;
            }
            if (!monitorRunning) {
                return;
            }
            String addr = currentAddress;
            if (addr == null) {
                return;
            }
            long ms = probe(addr, TEST_URL);
            if (ms >= 0) {
                fails = 0;
                notifyLatency(addr, ms);
            } else if (++fails >= FAILS_BEFORE_SWITCH) {
                fails = 0;
                failover();
            }
        }
    }

    /** Dipanggil monitor saat proxy aktif gagal berulang kali. */
    private void failover() {
        notifyNotice("Proxy tidak merespons, mencari pengganti...", false);
        while (monitorRunning) {
            Scored next;
            synchronized (backups) {
                if (backups.isEmpty()) {
                    break;
                }
                next = backups.remove(0);
            }
            long ms = probe(next.address, TEST_URL);
            if (ms >= 0 && applyProxy(next.address)) {
                switchTo(next.address, ms);
                return;
            }
        }
        if (!monitorRunning) {
            return;
        }
        // cadangan habis: cari ulang dari daftar
        List<Scored> ranked = probeAll(candidates(currentCountry));
        if (!monitorRunning) {
            return;
        }
        if (ranked.isEmpty()) {
            notifyNotice("Tidak ada proxy stabil yang tersedia, coba lagi nanti", true);
            return;
        }
        Scored best = ranked.get(0);
        setBackups(ranked.subList(1, Math.min(ranked.size(), 1 + BACKUPS)));
        if (applyProxy(best.address)) {
            switchTo(best.address, best.avgMs);
        } else {
            notifyNotice("Gagal memasang proxy baru", true);
        }
    }

    private void switchTo(String address, long ms) {
        currentAddress = address;
        prefs().edit().putString(KEY_ACTIVE, address).commit();
        notifySwitch(address, ms);
    }

    private void setBackups(List<Scored> items) {
        synchronized (backups) {
            backups.clear();
            backups.addAll(items);
        }
    }

    private void notifyLatency(final String address, final long ms) {
        final Listener l = listener;
        if (l == null) {
            return;
        }
        main.post(new Runnable() {
            @Override
            public void run() {
                l.onLatency(address, ms);
            }
        });
    }

    private void notifySwitch(final String address, final long ms) {
        final Listener l = listener;
        if (l == null) {
            return;
        }
        main.post(new Runnable() {
            @Override
            public void run() {
                l.onSwitch(address, ms);
            }
        });
    }

    private void notifyNotice(final String text, final boolean error) {
        final Listener l = listener;
        if (l == null) {
            return;
        }
        main.post(new Runnable() {
            @Override
            public void run() {
                l.onNotice(text, error);
            }
        });
    }

    private void post(final Callback cb, final String address, final long ms, final String error) {
        main.post(new Runnable() {
            @Override
            public void run() {
                cb.onResult(address, ms, error);
            }
        });
    }

    // ------------------------------------------------------- akses & perintah

    /** null = akses siap; teks = alasan yang ditampilkan ke pengguna. */
    private static String checkAccess() {
        try {
            if (Shizuku.pingBinder()) {
                if (Shizuku.checkSelfPermission() == 0) {
                    return null;
                }
                Shizuku.requestPermission(0);
                return "Izinkan KoneksiAman di Shizuku, lalu tekan lagi";
            }
        } catch (Throwable ignored) {
        }
        if (runSu("true")) {
            return null;
        }
        return "Jalankan Shizuku atau berikan akses root";
    }

    private static void runCommand(String command) {
        if (useShizuku()) {
            runShizuku(command);
        } else {
            runSu(command);
        }
    }

    private static boolean useShizuku() {
        try {
            return Shizuku.pingBinder() && Shizuku.checkSelfPermission() == 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean runShizuku(String command) {
        try {
            Process p = Shizuku.newProcess(new String[]{"sh", "-c", command}, null, null);
            return p.waitFor() == 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean runSu(String command) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", command});
            return p.waitFor() == 0;
        } catch (Throwable e) {
            return false;
        }
    }

    private boolean applyProxy(String address) {
        runCommand("settings put global http_proxy " + address);
        return address.equals(capture("settings get global http_proxy"));
    }

    /** Jalankan perintah dan ambil stdout. null jika perintah gagal. */
    private static String capture(String command) {
        try {
            Process p;
            if (useShizuku()) {
                p = Shizuku.newProcess(new String[]{"sh", "-c", command}, null, null);
            } else {
                p = Runtime.getRuntime().exec(new String[]{"su", "-c", command});
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) {
                sb.append(line).append('\n');
            }
            r.close();
            if (p.waitFor() != 0) {
                return null;
            }
            return sb.toString().trim();
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isCleared(String value) {
        if (value == null) {
            return false; // perintah gagal, bukan tanda sudah bersih
        }
        return value.isEmpty() || value.equals("null") || value.endsWith(":0");
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    // ------------------------------------------------------------- daftar

    /** Ambil daftar proxy: coba JSON (ada info negara), jika gagal pakai format teks. */
    private static List<Entry> fetchAll() {
        List<Entry> out = new ArrayList<>();
        String body = download(LIST_URL + "&format=json");
        if (body == null) {
            body = download(LIST_URL);
        }
        if (body == null) {
            return out;
        }
        String text = body.trim();
        if (text.startsWith("{") || text.startsWith("[")) {
            try {
                parseJson(text, out);
            } catch (Exception ignored) {
            }
        }
        if (out.isEmpty()) {
            parseText(body, out);
        }
        return out;
    }

    private static String download(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int k;
            while (bos.size() < MAX_BYTES && (k = in.read(buf)) != -1) {
                bos.write(buf, 0, k);
            }
            in.close();
            return bos.toString("UTF-8");
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    private static void parseText(String body, List<Entry> out) {
        for (String token : body.split("\\s+")) {
            String s = token.trim();
            if (s.matches("\\d{1,3}(\\.\\d{1,3}){3}:\\d{1,5}")) {
                out.add(new Entry(s, null, null));
            }
        }
    }

    private static void parseJson(String text, List<Entry> out) throws Exception {
        JSONArray arr;
        if (text.startsWith("[")) {
            arr = new JSONArray(text);
        } else {
            JSONObject root = new JSONObject(text);
            arr = root.optJSONArray("proxies");
            if (arr == null) {
                arr = root.optJSONArray("data");
            }
            if (arr == null) {
                return;
            }
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            Entry e = jsonEntry(o);
            if (e != null) {
                out.add(e);
            }
        }
    }

    private static Entry jsonEntry(JSONObject o) {
        String ip = o.optString("ip", "").trim();
        int port = o.optInt("port", 0);
        if (ip.isEmpty() || port <= 0 || port > 65535) {
            return null;
        }
        JSONObject geo = o.optJSONObject("ip_data");
        String code = str(geo, "countryCode", "country_code", "cc");
        String name = str(geo, "country", "countryName", "country_name");
        if (code == null) {
            code = str(o, "countryCode", "country_code", "cc");
        }
        if (name == null) {
            name = str(o, "country", "countryName", "country_name");
        }
        if (code == null && name != null && name.length() == 2) {
            code = name;
            name = null;
        }
        if (code != null && code.length() != 2) {
            code = null;
        }
        if (code != null) {
            code = code.toUpperCase(Locale.ROOT);
            if (name == null) {
                name = code;
            }
        }
        return new Entry(ip + ":" + port, code, name);
    }

    private static String str(JSONObject o, String... keys) {
        if (o == null) {
            return null;
        }
        for (String k : keys) {
            String v = o.optString(k, "").trim();
            if (!v.isEmpty() && !"null".equals(v)) {
                return v;
            }
        }
        return null;
    }

    private static List<Country> buildCountries(List<Entry> all) {
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Entry e : all) {
            if (e.code == null) {
                continue;
            }
            Integer c = counts.get(e.code);
            counts.put(e.code, c == null ? 1 : c + 1);
            if (!names.containsKey(e.code)) {
                names.put(e.code, e.name == null ? e.code : e.name);
            }
        }
        List<Country> out = new ArrayList<>();
        for (String code : counts.keySet()) {
            out.add(new Country(code, names.get(code), counts.get(code)));
        }
        Collections.sort(out, new Comparator<Country>() {
            @Override
            public int compare(Country a, Country b) {
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        return out;
    }
}
