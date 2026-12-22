package de.lutor.radio;

import android.app.Activity;
import android.content.Context;
import android.graphics.Insets;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Zeigt die Fernbedienung an, leitet die Lautstärketasten weiter und findet Volumio-Geräte im Netz. */
public class MainActivity extends Activity {
    private static final String SERVICE = "_Volumio._tcp.";

    private WebView web;
    private final Handler main = new Handler(Looper.getMainLooper());

    private NsdManager nsd;
    private NsdManager.DiscoveryListener discovery;
    private WifiManager.MulticastLock lock;
    private final ArrayDeque<NsdServiceInfo> toResolve = new ArrayDeque<>();
    private final Set<String> seen = new HashSet<>();
    private boolean resolving = false;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout root = new FrameLayout(this);
        int bg = getColor(R.color.bg);
        root.setBackgroundColor(bg);
        web = new WebView(this);
        web.setBackgroundColor(bg);
        root.addView(web);
        setContentView(root);

        // Inhalt nicht unter Statusleiste und Navigationsleiste legen
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return WindowInsets.CONSUMED;
        });

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(), "Android");
        // Liedtext offen: langes Drücken gehört der App (Übersetzung), Android soll keinen Text markieren
        web.setOnLongClickListener(v -> noSelect);

        if (state != null) web.restoreState(state);
        else web.loadUrl("file:///android_asset/index.html");

        // Für die Steuerung in der Benachrichtigung und auf dem Sperrbildschirm
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        }

        nsd = (NsdManager) getSystemService(Context.NSD_SERVICE);
        main.postDelayed(this::startDiscovery, 800);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onPause() {
        web.onPause();
        stopDiscovery();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopDiscovery();
        web.destroy();
        super.onDestroy();
    }

    /* ---------- Zurück-Taste: erst in der App eine Ebene zurück, sonst App in den Hintergrund ---------- */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("(window.tubusBack && window.tubusBack()) ? 'ja' : 'nein'", r -> {
            if (r == null || !r.contains("ja")) moveTaskToBack(true);
        });
    }

    /* ---------- Lautstärketasten steuern Volumio statt das Handy ---------- */
    private volatile boolean groupMode = false;
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            int dir = keyCode == KeyEvent.KEYCODE_VOLUME_UP ? 1 : -1;
            // Ein Zimmer: Android-Balken, Tasten regeln diesen Volumio-Player (wie in Resono).
            // Mehrere Zimmer zusammen: eigene Anzeige, weil alle Zimmer gemeinsam lauter/leiser werden.
            android.media.session.MediaSession.Token t = RemoteService.TOKEN;
            if (!groupMode && t != null) {
                try {
                    new android.media.session.MediaController(this, t).adjustVolume(dir, android.media.AudioManager.FLAG_SHOW_UI);
                    return true;
                } catch (Exception ignored) {}
            }
            web.evaluateJavascript("window.volStep && volStep(" + dir + ")", null);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) return true;
        return super.onKeyUp(keyCode, event);
    }

    private boolean phoneAllowed() {
        String p = Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_AUDIO" : android.Manifest.permission.READ_EXTERNAL_STORAGE;
        return checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == 7) { boolean ok = phoneAllowed(); web.evaluateJavascript("window.onPhonePerm && onPhonePerm(" + ok + ")", null); }
    }

    /* ---------- Volumio-Geräte im Netz finden ---------- */
    private volatile boolean noSelect;
    private class Bridge {
        @JavascriptInterface
        public void noSelect(boolean on) { noSelect = on; }

        /* ---------- Musik vom Handy ---------- */
        /** Liste für Quelle › Handy (Volumio-Format) oder "PERM", wenn die Erlaubnis für Musikdateien fehlt. */
        @JavascriptInterface
        public String phoneBrowse(String uri) {
            if (!phoneAllowed()) return "PERM";
            try { return PhoneMusic.get(MainActivity.this).browse(uri); } catch (Exception e) { return "[]"; }
        }
        @JavascriptInterface
        public void phonePerm() {
            runOnUiThread(() -> requestPermissions(new String[]{ Build.VERSION.SDK_INT >= 33
                    ? "android.permission.READ_MEDIA_AUDIO" : android.Manifest.permission.READ_EXTERNAL_STORAGE }, 7));
        }
        /** Kurzes Vibrieren: "on" = dazugenommen, "off" = herausgenommen/ausgeschaltet, "tick" = Ticken beim Halten */
        @JavascriptInterface
        public void haptic(String kind) {
            runOnUiThread(() -> {
                int c = "tick".equals(kind) ? HapticFeedbackConstants.CLOCK_TICK : HapticFeedbackConstants.LONG_PRESS;
                if (Build.VERSION.SDK_INT >= 30 && !"tick".equals(kind))
                    c = "off".equals(kind) ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.CONFIRM;
                web.performHapticFeedback(c, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
            });
        }

        @JavascriptInterface
        public void setGroupMode(boolean on) { groupMode = on; }

        @JavascriptInterface
        public void setVolStep(int step) {
            RemoteService.STEP = Math.max(1, step);
            getSharedPreferences(RemoteService.PREFS, MODE_PRIVATE).edit().putInt("step", Math.max(1, step)).apply();
        }

        @JavascriptInterface
        public void setActive(String host, String room) {
            getSharedPreferences(RemoteService.PREFS, MODE_PRIVATE).edit()
                    .putString("host", host).putString("room", room).apply();
            main.post(() -> {
                try { RemoteService.start(MainActivity.this); } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public void setFavorite(String name, String body) {
            getSharedPreferences(RemoteService.PREFS, MODE_PRIVATE).edit()
                    .putString("fav_name", name).putString("fav_body", body).apply();
            main.post(() -> WidgetProvider.render(MainActivity.this, null));
        }

        /** Schlummern: Musik nach ein paar Minuten wieder starten, auch bei ausgeschaltetem Bildschirm. */
        @JavascriptInterface
        public void snooze(int minutes) {
            android.app.AlarmManager am = getSystemService(android.app.AlarmManager.class);
            long at = System.currentTimeMillis() + minutes * 60_000L;
            android.app.PendingIntent pi = snoozeIntent();
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setAlarmClock(new android.app.AlarmManager.AlarmClockInfo(at, null), pi);
            } else {
                am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pi);
            }
        }

        @JavascriptInterface
        public void cancelSnooze() {
            getSystemService(android.app.AlarmManager.class).cancel(snoozeIntent());
        }

        @JavascriptInterface
        public void discover() {
            main.post(() -> {
                seen.clear();
                stopDiscovery();
                startDiscovery();
            });
        }
    }

    private android.app.PendingIntent snoozeIntent() {
        android.content.Intent i = new android.content.Intent(this, CommandReceiver.class).putExtra("cmd", "play");
        return android.app.PendingIntent.getBroadcast(this, 30, i,
                android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void startDiscovery() {
        if (discovery != null || nsd == null) return;
        WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifi != null) {
            lock = wifi.createMulticastLock("radio-discovery");
            lock.setReferenceCounted(false);
            lock.acquire();
        }
        discovery = new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String type) {}
            @Override public void onDiscoveryStopped(String type) {}
            @Override public void onStartDiscoveryFailed(String type, int code) { discovery = null; }
            @Override public void onStopDiscoveryFailed(String type, int code) {}
            @Override public void onServiceLost(NsdServiceInfo info) {}
            @Override public void onServiceFound(NsdServiceInfo info) {
                main.post(() -> { toResolve.add(info); resolveNext(); });
            }
        };
        try {
            nsd.discoverServices(SERVICE, NsdManager.PROTOCOL_DNS_SD, discovery);
        } catch (Exception e) {
            discovery = null;
        }
        // Suche nach einer halben Minute beenden, spart Akku
        main.postDelayed(this::stopDiscovery, 30000);
        // Rückfall: meldet sich nach 7 Sekunden kein Player (Repeater blockt mDNS), das Heimnetz direkt abfragen
        main.postDelayed(() -> { if (seen.isEmpty()) subnetScan(); }, 7000);
    }

    /* ---------- Rückfall-Suche: alle Adressen im eigenen Netz (/24) auf Volumio prüfen ---------- */
    private volatile boolean scanning = false;
    private void subnetScan() {
        if (scanning) return;
        String own = ownIPv4();
        if (own == null) return;
        scanning = true;
        String base = own.substring(0, own.lastIndexOf('.') + 1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(32);
        for (int i = 1; i <= 254; i++) {
            String ip = base + i;
            if (ip.equals(own)) continue;
            pool.execute(() -> {
                String v = httpGet("http://" + ip + "/api/v1/getSystemVersion", 800);
                if (v == null || !v.contains("systemversion")) return;
                String name = null;
                String info = httpGet("http://" + ip + "/api/v1/getSystemInfo", 1500);
                if (info != null) {
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"").matcher(info);
                    if (m.find()) name = m.group(1);
                }
                if (name == null) {
                    try {
                        String h = InetAddress.getByName(ip).getCanonicalHostName();
                        if (h != null && !h.equals(ip)) name = h.split("\\.")[0];
                    } catch (Exception ignored) {}
                }
                if (name == null) name = "Volumio " + ip;
                String url = "http://" + ip, n = name;
                synchronized (seen) { if (!seen.add(ip)) return; }
                main.post(() -> web.evaluateJavascript("window.onDiscovered && onDiscovered(" + js(n) + "," + js(url) + ")", null));
            });
        }
        pool.shutdown();
        new Thread(() -> {
            try { pool.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
            scanning = false;
        }).start();
    }

    private String ownIPv4() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.LinkProperties lp = cm.getLinkProperties(cm.getActiveNetwork());
            if (lp == null) return null;
            for (android.net.LinkAddress la : lp.getLinkAddresses())
                if (la.getAddress() instanceof Inet4Address && !la.getAddress().isLoopbackAddress()) return la.getAddress().getHostAddress();
        } catch (Exception ignored) {}
        return null;
    }

    private static String httpGet(String u, int timeout) {
        java.net.HttpURLConnection c = null;
        try {
            c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
            c.setConnectTimeout(timeout); c.setReadTimeout(timeout * 2);
            if (c.getResponseCode() != 200) return null;
            try (java.io.InputStream in = c.getInputStream()) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[4096]; int n;
                while ((n = in.read(buf)) > 0 && out.size() < 16384) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private void stopDiscovery() {
        if (discovery != null) {
            try { nsd.stopServiceDiscovery(discovery); } catch (Exception ignored) {}
            discovery = null;
        }
        if (lock != null && lock.isHeld()) lock.release();
    }

    @SuppressWarnings("deprecation")
    private void resolveNext() {
        if (resolving || toResolve.isEmpty()) return;
        resolving = true;
        NsdServiceInfo info = toResolve.poll();
        try {
            nsd.resolveService(info, new NsdManager.ResolveListener() {
                @Override public void onResolveFailed(NsdServiceInfo i, int code) { done(); }
                @Override public void onServiceResolved(NsdServiceInfo i) {
                    String host = pickAddress(i);
                    if (host != null && seen.add(host)) {
                        String name = i.getServiceName();
                        String url = "http://" + host;
                        main.post(() -> web.evaluateJavascript(
                                "window.onDiscovered && onDiscovered(" + js(name) + "," + js(url) + ")", null));
                    }
                    done();
                }
            });
        } catch (Exception e) {
            done();
        }
    }

    private void done() {
        main.post(() -> { resolving = false; resolveNext(); });
    }

    @SuppressWarnings("deprecation")
    private static String pickAddress(NsdServiceInfo i) {
        if (Build.VERSION.SDK_INT >= 34) {
            List<InetAddress> all = i.getHostAddresses();
            for (InetAddress a : all) if (a instanceof Inet4Address) return a.getHostAddress();
            if (!all.isEmpty()) return "[" + all.get(0).getHostAddress() + "]";
            return null;
        }
        InetAddress a = i.getHost();
        if (a == null) return null;
        return a instanceof Inet4Address ? a.getHostAddress() : "[" + a.getHostAddress() + "]";
    }

    private static String js(String s) {
        return "'" + s.replace("\\", "\\\\").replace("'", "\\'") + "'";
    }
}
