package de.lutor.radio;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.VolumeProvider;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * Hält die Verbindung zum gewählten Volumio-Gerät, zeigt eine Mediensteuerung in der
 * Benachrichtigung und auf dem Sperrbildschirm und leitet die Lautstärketasten weiter.
 */
public class RemoteService extends Service {
    static final String PREFS = "radio";
    /** Für die App: Lautstärketasten an diese Sitzung geben (Android-Balken). */
    static volatile android.media.session.MediaSession.Token TOKEN;
    /** Schrittweite der Lautstärketasten (2, 5 oder 10), aus den Einstellungen der App. */
    static volatile int STEP = 5;
    static final String ACTION_REFRESH = "de.lutor.radio.REFRESH";
    static final String ACTION_QUIT = "de.lutor.radio.QUIT";
    private static final String CHANNEL = "player";
    private static final int NOTE_ID = 1;
    private static final long POLL_MS = 3000;

    private HandlerThread thread;
    private Handler bg;
    private MediaSession session;
    private VolumeProvider volume;
    private NotificationManager nm;

    private String host = "", room = "";
    private String lastTitle = null, lastArtist = null, lastArtUrl = null, lastStatus = null;
    private Bitmap art;
    private int failures = 0;

    static void start(Context c) {
        Intent i = new Intent(c, RemoteService.class).setAction(ACTION_REFRESH);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Wiedergabe", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        thread = new HandlerThread("volumio");
        thread.start();
        bg = new Handler(thread.getLooper());

        session = new MediaSession(this, "Tubus");
        TOKEN = session.getSessionToken();
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { command("play"); }
            @Override public void onPause() { command("pause"); }
            @Override public void onStop() { command("stop"); }
            @Override public void onSkipToNext() { command("next"); }
            @Override public void onSkipToPrevious() { command("prev"); }
        }, bg);
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        session.setSessionActivity(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE));

        // Lautstärketasten (auch bei ausgeschaltetem Bildschirm) steuern Volumio
        volume = new VolumeProvider(VolumeProvider.VOLUME_CONTROL_ABSOLUTE, 100, 0) {
            @Override public void onSetVolumeTo(int v) { setCurrentVolume(v); bg.post(() -> call("commands/?cmd=volume&volume=" + v)); }
            @Override public void onAdjustVolume(int dir) {
                if (dir == 0) return;
                int v = Math.max(0, Math.min(100, getCurrentVolume() + dir * Math.max(1, STEP)));
                setCurrentVolume(v);
                bg.post(() -> call("commands/?cmd=volume&volume=" + v));
            }
        };
        session.setPlaybackToRemote(volume);
        session.setActive(true);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_QUIT.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        loadPrefs();
        startForegroundNow();
        bg.removeCallbacksAndMessages(null);
        lastTitle = null; lastStatus = null;
        bg.post(this::poll);
        return START_STICKY;
    }

    private void loadPrefs() {
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        host = p.getString("host", "");
        STEP = p.getInt("step", STEP);
        room = p.getString("room", "");
    }

    private void startForegroundNow() {
        Notification n = build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(NOTE_ID, n);
    }

    /* ---------- Zustand abfragen ---------- */
    private void poll() {
        try {
            JSONObject st = new JSONObject(fetch(host + "/api/v1/getState"));
            failures = 0;
            String status = st.optString("status", "stop");
            String title = st.optString("title", "");
            String artist = st.optString("artist", "");
            String album = st.optString("album", "");
            String artUrl = st.optString("albumart", "");
            if (artUrl.startsWith("/")) artUrl = host + artUrl;
            if (st.has("volume") && !st.isNull("volume")) volume.setCurrentVolume(st.optInt("volume"));

            if (!artUrl.equals(lastArtUrl)) {
                lastArtUrl = artUrl;
                art = loadBitmap(artUrl);
                lastTitle = null;
            }
            if (!title.equals(lastTitle) || !artist.equals(lastArtist) || !status.equals(lastStatus)) {
                lastTitle = title; lastArtist = artist; lastStatus = status;
                String sub = joinNonEmpty(artist, album);
                MediaMetadata.Builder md = new MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, title.isEmpty() ? room : title)
                        .putString(MediaMetadata.METADATA_KEY_ARTIST, sub.isEmpty() ? room : sub + " · " + room)
                        .putString(MediaMetadata.METADATA_KEY_ALBUM, album);
                if (art != null) md.putBitmap(MediaMetadata.METADATA_KEY_ART, art);
                session.setMetadata(md.build());
                setState(status);
                nm.notify(NOTE_ID, build());
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                        .putString("w_title", title).putBoolean("w_playing", "play".equals(status)).apply();
                WidgetProvider.render(this, art);
            }
        } catch (Exception e) {
            if (++failures == 2) {
                lastStatus = null;
                session.setMetadata(new MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, room.isEmpty() ? "Tubus" : room)
                        .putString(MediaMetadata.METADATA_KEY_ARTIST, "keine Verbindung").build());
                setState("stop");
                nm.notify(NOTE_ID, build());
            }
        }
        bg.postDelayed(this::poll, POLL_MS);
    }

    private void setState(String status) {
        int s = "play".equals(status) ? PlaybackState.STATE_PLAYING
                : "pause".equals(status) ? PlaybackState.STATE_PAUSED : PlaybackState.STATE_STOPPED;
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_STOP | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                .setState(s, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build());
    }

    /* ---------- Benachrichtigung ---------- */
    private Notification build() {
        boolean playing = "play".equals(lastStatus);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_note)
                .setContentTitle(lastTitle == null || lastTitle.isEmpty() ? (room.isEmpty() ? "Tubus" : room) : lastTitle)
                .setContentText(room)
                .setOngoing(playing)
                .setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(session.getController().getSessionActivity())
                .setDeleteIntent(service(ACTION_QUIT, 9));
        if (art != null) b.setLargeIcon(art);
        b.addAction(action(android.R.drawable.ic_media_previous, "Zurück", "prev", 1));
        b.addAction(playing ? action(android.R.drawable.ic_media_pause, "Pause", "pause", 2)
                : action(android.R.drawable.ic_media_play, "Play", "play", 2));
        b.addAction(action(android.R.drawable.ic_media_next, "Weiter", "next", 3));
        b.addAction(new Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                "Schließen", service(ACTION_QUIT, 4)).build());
        b.setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        return b.build();
    }

    private Notification.Action action(int icon, String label, String cmd, int req) {
        Intent i = new Intent(this, CommandReceiver.class).putExtra("cmd", cmd);
        PendingIntent pi = PendingIntent.getBroadcast(this, req, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), label, pi).build();
    }

    private PendingIntent service(String action, int req) {
        Intent i = new Intent(this, RemoteService.class).setAction(action);
        return PendingIntent.getService(this, req, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /* ---------- Befehle an Volumio ---------- */
    void command(String cmd) {
        bg.post(() -> {
            call("commands/?cmd=" + cmd);
            bg.removeCallbacksAndMessages(null);
            bg.postDelayed(this::poll, 400);
        });
    }

    static void sendCommand(Context c, String cmd) {
        SharedPreferences p = c.getSharedPreferences(PREFS, MODE_PRIVATE);
        String h = p.getString("host", "");
        new Thread(() -> {
            try { fetch(h + "/api/v1/commands/?cmd=" + URLEncoder.encode(cmd, "UTF-8")); } catch (Exception ignored) {}
        }).start();
    }

    /** Spielt den Lieblingssender (erster Favorit) im gewählten Zimmer. */
    static void playFavorite(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, MODE_PRIVATE);
        String h = p.getString("host", ""), body = p.getString("fav_body", "");
        if (h.isEmpty() || body.isEmpty()) return;
        new Thread(() -> {
            try {
                HttpURLConnection con = (HttpURLConnection) new URL(h + "/api/v1/replaceAndPlay").openConnection();
                con.setConnectTimeout(2500);
                con.setReadTimeout(4000);
                con.setRequestMethod("POST");
                con.setDoOutput(true);
                con.setRequestProperty("Content-Type", "application/json");
                con.getOutputStream().write(body.getBytes("UTF-8"));
                con.getInputStream().close();
                con.disconnect();
            } catch (Exception ignored) {}
        }).start();
    }

    private void call(String path) {
        try { fetch(host + "/api/v1/" + path); } catch (Exception ignored) {}
    }

    private static String fetch(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(2500);
        c.setReadTimeout(4000);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    private static Bitmap loadBitmap(String url) {
        if (url == null || !url.startsWith("http")) return null;
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(2500);
            c.setReadTimeout(4000);
            c.setInstanceFollowRedirects(true);
            try (InputStream in = c.getInputStream()) {
                Bitmap b = BitmapFactory.decodeStream(in);
                if (b == null) return null;
                int max = 512;
                if (b.getWidth() > max || b.getHeight() > max) {
                    float f = Math.min((float) max / b.getWidth(), (float) max / b.getHeight());
                    b = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * f), Math.round(b.getHeight() * f), true);
                }
                return b;
            } finally {
                c.disconnect();
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static String joinNonEmpty(String a, String b) {
        if (a.isEmpty()) return b;
        if (b.isEmpty()) return a;
        return a + " · " + b;
    }

    @Override
    public void onDestroy() {
        TOKEN = null;
        bg.removeCallbacksAndMessages(null);
        thread.quitSafely();
        session.setActive(false);
        session.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
