package de.lutor.radio;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.util.Size;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Musik vom Handy für die Volumio-Player:
 *  – blättert in der Musik auf dem Handy (Alben, Künstler, Ordner, alle Lieder)
 *  – stellt die Lieder im WLAN bereit (kleiner Server mit geheimem Schlüssel im Pfad),
 *    Volumio holt sie sich von dort wie einen Internetradio-Strom.
 */
final class PhoneMusic {
    static final int PORT = 47811;
    static final String ROOT = "phone", ALBUMS = "Alben", ARTISTS = "Künstler", DIRS = "Ordner", ALL = "Alle Lieder";

    private static PhoneMusic inst;
    static synchronized PhoneMusic get(Context c) { if (inst == null) inst = new PhoneMusic(c.getApplicationContext()); return inst; }

    private final Context ctx;
    private final String token;
    private volatile boolean serving;
    private List<JSONObject> cache;
    private long cacheAt;

    private PhoneMusic(Context c) {
        ctx = c;
        byte[] b = new byte[12]; new SecureRandom().nextBytes(b);
        StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x));
        token = s.toString();
    }

    /* ---------- Blättern ---------- */

    /** uri: phone, phone/Alben, phone/Alben/<Album>, phone/Künstler/<Name>, phone/Ordner/<a>/<b>, phone/Alle Lieder */
    String browse(String uri) throws Exception {
        startServer();
        List<String> seg = new ArrayList<>();
        for (String p : uri.split("/")) if (!p.isEmpty()) seg.add(p);
        JSONArray out = new JSONArray();
        if (seg.size() <= 1) {
            for (String v : new String[]{ ALBUMS, ARTISTS, DIRS, ALL }) out.put(folder(v, ROOT + "/" + v, null));
            return out.toString();
        }
        List<JSONObject> songs = all();
        String view = seg.get(1), base = ROOT + "/" + view;
        if (ALL.equals(view)) { for (JSONObject s : songs) out.put(s); return out.toString(); }
        if (DIRS.equals(view)) return dirs(songs, seg.subList(2, seg.size())).toString();
        String key = ALBUMS.equals(view) ? "album" : "artist";
        if (seg.size() == 2) {
            TreeMap<String, JSONObject> groups = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            for (JSONObject s : songs) {
                String g = s.optString(key); if (g.isEmpty()) g = ALBUMS.equals(view) ? "Ohne Album" : "Unbekannt";
                if (!groups.containsKey(g)) {
                    JSONObject f = folder(g, base + "/" + g.replace("/", "∕"), s.optString("albumart"));
                    if (ALBUMS.equals(view)) f.put("type", "album").put("artist", s.optString("artist"));
                    groups.put(g, f);
                }
            }
            for (JSONObject f : groups.values()) out.put(f);
            return out.toString();
        }
        String want = seg.get(2);
        for (JSONObject s : songs) {
            String g = s.optString(key); if (g.isEmpty()) g = ALBUMS.equals(view) ? "Ohne Album" : "Unbekannt";
            if (g.replace("/", "∕").equals(want)) out.put(s);
        }
        return out.toString();
    }

    /** Ordner wie im Dateimanager: nur die Namen der aktuellen Ebene, dann die Lieder darin. */
    private JSONArray dirs(List<JSONObject> songs, List<String> path) throws Exception {
        List<String[]> ds = new ArrayList<>();
        int minLen = Integer.MAX_VALUE;
        for (JSONObject s : songs) { String[] d = s.optString("_dir").split("/"); ds.add(d); minLen = Math.min(minLen, d.length); }
        int cp = 0;
        if (!ds.isEmpty()) {
            outer:
            for (; cp < minLen - 1; cp++) { String x = ds.get(0)[cp]; for (String[] d : ds) if (!d[cp].equals(x)) break outer; }
        }
        String parent = ROOT + "/" + DIRS; for (String p : path) parent += "/" + p;
        TreeMap<String, JSONObject> sub = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        JSONArray out = new JSONArray(), here = new JSONArray();
        for (int i = 0; i < songs.size(); i++) {
            String[] d = ds.get(i);
            int depth = d.length - cp;
            boolean match = depth >= path.size();
            for (int k = 0; match && k < path.size(); k++) if (!d[cp + k].equals(path.get(k))) match = false;
            if (!match) continue;
            if (depth == path.size()) here.put(songs.get(i));
            else { String name = d[cp + path.size()]; if (!sub.containsKey(name)) sub.put(name, folder(name, parent + "/" + name, songs.get(i).optString("albumart"))); }
        }
        for (JSONObject f : sub.values()) out.put(f);
        for (int i = 0; i < here.length(); i++) out.put(here.get(i));
        return out;
    }

    private static JSONObject folder(String title, String uri, String art) throws Exception {
        JSONObject f = new JSONObject().put("type", "folder").put("service", "phone").put("title", title).put("uri", uri);
        if (art != null && !art.isEmpty()) f.put("albumart", art);
        return f;
    }

    /** Alle Lieder auf dem Handy, als Volumio-Einträge (Volumio spielt sie wie einen Internetradio-Strom). */
    private synchronized List<JSONObject> all() {
        if (cache != null && System.currentTimeMillis() - cacheAt < 60000) return cache;
        List<JSONObject> out = new ArrayList<>();
        String base = baseUrl();
        String[] cols = { MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.DATA };
        try (Cursor c = ctx.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols,
                MediaStore.Audio.Media.IS_MUSIC + "!=0", null, MediaStore.Audio.Media.ALBUM + "," + MediaStore.Audio.Media.TRACK)) {
            if (c != null) while (c.moveToNext()) {
                long id = c.getLong(0), albumId = c.getLong(4);
                String artist = c.getString(2); if (artist == null || "<unknown>".equals(artist)) artist = "";
                String album = c.getString(3) == null ? "" : c.getString(3);
                String data = c.getString(7);
                String dir = data == null ? "" : data.substring(0, Math.max(0, data.lastIndexOf('/')));
                dir = dir.replaceFirst("^/storage/emulated/0/", "").replaceFirst("^/storage/", "");
                JSONObject o = new JSONObject()
                        .put("service", "webradio").put("type", "song")
                        .put("title", c.getString(1) == null ? "?" : c.getString(1))
                        .put("name", c.getString(1) == null ? "?" : c.getString(1))
                        .put("artist", artist).put("album", album)
                        .put("duration", c.getLong(5) / 1000)
                        .put("uri", base + "/m/" + id + "?d=" + (c.getLong(5) / 1000) + (seekable(data) ? "" : "&ns=1"))
                        .put("albumart", base + "/art/" + albumId)
                        .put("_dir", dir.isEmpty() ? "Handy" : dir);
                out.add(o);
            }
        } catch (Exception ignored) {}
        cache = out; cacheAt = System.currentTimeMillis();
        return out;
    }

    /* ---------- Bereitstellen im WLAN ---------- */

    String baseUrl() { return "http://" + wifiIp() + ":" + PORT + "/" + token; }

    static String wifiIp() {
        try {
            String fallback = null;
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address)) continue;
                    if (ni.getName().startsWith("wlan")) return a.getHostAddress();
                    if (fallback == null && a.isSiteLocalAddress()) fallback = a.getHostAddress();
                }
            }
            if (fallback != null) return fallback;
        } catch (Exception ignored) {}
        return "127.0.0.1";
    }

    private synchronized void startServer() {
        if (serving) return;
        serving = true;
        new Thread(() -> {
            try (ServerSocket ss = new ServerSocket(PORT, 16)) {
                ss.setReuseAddress(true);
                while (true) {
                    Socket s = ss.accept();
                    new Thread(() -> handle(s), "Handy-Musik").start();
                }
            } catch (Exception e) { serving = false; }
        }, "Handy-Musik-Server").start();
    }

    private void handle(Socket s) {
        try (Socket sock = s) {
            sock.setSoTimeout(30000);
            InputStream in = sock.getInputStream();
            StringBuilder head = new StringBuilder();
            int b, n = 0;
            while ((b = in.read()) != -1 && n < 8192) { head.append((char) b); n++; if (head.length() >= 4 && head.substring(head.length() - 4).equals("\r\n\r\n")) break; }
            String[] lines = head.toString().split("\r\n");
            String[] first = lines[0].split(" ");
            if (first.length < 2) return;
            boolean headOnly = "HEAD".equals(first[0]);
            String path = URLDecoder.decode(first[1].split("\\?")[0], "UTF-8");
            String query = first[1].contains("?") ? first[1].substring(first[1].indexOf('?') + 1) : "";
            long tSec = qnum(query, "t"), dSec = qnum(query, "d");
            String range = null;
            for (String l : lines) if (l.toLowerCase().startsWith("range:")) range = l.substring(6).trim();
            OutputStream out = sock.getOutputStream();
            String pre = "/" + token + "/";
            if (!path.startsWith(pre)) { out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes()); return; }
            String rest = path.substring(pre.length());
            if (rest.startsWith("m/")) serveSong(out, Long.parseLong(rest.substring(2)), range, headOnly, tSec, dSec);
            else if (rest.startsWith("art/")) serveArt(out, Long.parseLong(rest.substring(4)), headOnly);
            else out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes());
        } catch (Exception ignored) {}
    }

    static boolean seekable(String path) {
        String p = path == null ? "" : path.toLowerCase();
        return p.endsWith(".mp3") || p.endsWith(".flac") || p.endsWith(".wav");
    }

    static long qnum(String q, String key) {
        for (String kv : q.split("&")) if (kv.startsWith(key + "=")) try { return Long.parseLong(kv.substring(key.length() + 1)); } catch (Exception ignored) {}
        return 0;
    }

    static int u32be(byte[] b, int i) { return ((b[i] & 255) << 24) | ((b[i + 1] & 255) << 16) | ((b[i + 2] & 255) << 8) | (b[i + 3] & 255); }
    static int u32le(byte[] b, int i) { return (b[i] & 255) | ((b[i + 1] & 255) << 8) | ((b[i + 2] & 255) << 16) | ((b[i + 3] & 255) << 24); }

    /** Lied ab Sekunde t: Kopf (bei FLAC/WAV) plus Daten ab der passenden Stelle. Ergebnis {kopfStart, kopfEnde, datenStart}. */
    static long[] offsetPlan(FileInputStream fin, long size, long t, long d) throws Exception {
        if (t <= 0 || d <= 0 || t >= d) return null;
        byte[] h = new byte[(int) Math.min(size, 1 << 20)];
        fin.getChannel().position(0);
        int got = 0, r; while (got < h.length && (r = fin.read(h, got, h.length - got)) > 0) got += r;
        int pos = 0;
        if (got > 10 && h[0] == 'I' && h[1] == 'D' && h[2] == '3')
            pos = 10 + (((h[6] & 127) << 21) | ((h[7] & 127) << 14) | ((h[8] & 127) << 7) | (h[9] & 127));
        long hdrStart = pos, audio = pos; long align = 1;
        if (pos + 4 <= got && h[pos] == 'f' && h[pos + 1] == 'L' && h[pos + 2] == 'a' && h[pos + 3] == 'C') {
            int p = pos + 4;
            while (p + 4 <= got) { boolean last = (h[p] & 128) != 0; int len = ((h[p + 1] & 255) << 16) | ((h[p + 2] & 255) << 8) | (h[p + 3] & 255); p += 4 + len; if (last) break; }
            audio = p;
        } else if (got >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F') {
            hdrStart = 0; int p = 12;
            while (p + 8 <= got) {
                int len = u32le(h, p + 4);
                if (h[p] == 'f' && h[p + 1] == 'm' && h[p + 2] == 't' && h[p + 3] == ' ' && p + 22 <= got) align = Math.max(1, (h[p + 20] & 255) | ((h[p + 21] & 255) << 8));
                if (h[p] == 'd' && h[p + 1] == 'a' && h[p + 2] == 't' && h[p + 3] == 'a') { audio = p + 8; break; }
                p += 8 + len + (len & 1);
            }
        } else { hdrStart = audio; }   // MP3: ohne Kopf, der Spieler findet den nächsten Rahmen selbst
        long off = audio + (long) ((size - audio) * (t / (double) d));
        off = audio + ((off - audio) / align) * align;
        if (hdrStart != audio && align == 1 && off < size) {   // FLAC: am nächsten Rahmenanfang einsetzen
            byte[] w = new byte[256 * 1024]; fin.getChannel().position(off);
            int g = 0, rr; while (g < w.length && (rr = fin.read(w, g, w.length - g)) > 0) g += rr;
            for (int k = 0; k + 1 < g; k++) if ((w[k] & 255) == 0xFF && ((w[k + 1] & 255) == 0xF8 || (w[k + 1] & 255) == 0xF9)) { off += k; break; }
        }
        return new long[]{ hdrStart, audio, Math.min(off, size) };
    }

    private void serveSong(OutputStream out, long id, String range, boolean headOnly, long tSec, long dSec) throws Exception {
        Uri u = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
        String mime = ctx.getContentResolver().getType(u); if (mime == null) mime = "audio/mpeg";
        try (ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(u, "r");
             FileInputStream fin = new FileInputStream(pfd.getFileDescriptor())) {
            long fsize = pfd.getStatSize();
            long[] plan = offsetPlan(fin, fsize, tSec, dSec);
            // gedachte Datei: [Kopf] + [Daten ab Stelle]
            long hA = plan == null ? 0 : plan[0], hB = plan == null ? 0 : plan[1], dA = plan == null ? 0 : plan[2];
            long hdrLen = hB - hA, size = hdrLen + (fsize - dA);
            long start = 0, end = size - 1;
            boolean partial = false;
            if (range != null && range.startsWith("bytes=")) {
                String[] r = range.substring(6).split("-", 2);
                try {
                    if (!r[0].isEmpty()) start = Long.parseLong(r[0]);
                    if (r.length > 1 && !r[1].isEmpty()) end = Math.min(size - 1, Long.parseLong(r[1]));
                    else if (r[0].isEmpty() && r.length > 1) { start = Math.max(0, size - Long.parseLong(r[1])); end = size - 1; }
                    partial = true;
                } catch (Exception ignored) {}
            }
            long len = Math.max(0, end - start + 1);
            StringBuilder h = new StringBuilder(partial ? "HTTP/1.1 206 Partial Content\r\n" : "HTTP/1.1 200 OK\r\n");
            h.append("Content-Type: ").append(mime).append("\r\nContent-Length: ").append(len).append("\r\nAccept-Ranges: bytes\r\n");
            if (partial) h.append("Content-Range: bytes ").append(start).append('-').append(end).append('/').append(size).append("\r\n");
            h.append("Connection: close\r\n\r\n");
            out.write(h.toString().getBytes("UTF-8"));
            if (headOnly) return;
            byte[] buf = new byte[64 * 1024];
            long left = len, vpos = start;
            while (left > 0) {
                long fpos = vpos < hdrLen ? hA + vpos : dA + (vpos - hdrLen);
                long chunkMax = vpos < hdrLen ? hdrLen - vpos : left;
                fin.getChannel().position(fpos);
                int r = fin.read(buf, 0, (int) Math.min(buf.length, Math.min(left, chunkMax)));
                if (r < 0) break;
                out.write(buf, 0, r); left -= r; vpos += r;
            }
            out.flush();
        }
    }

    private void serveArt(OutputStream out, long albumId, boolean headOnly) throws Exception {
        byte[] data = null;
        if (android.os.Build.VERSION.SDK_INT >= 29) try {
            Uri u = ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, albumId);
            Bitmap bm = ctx.getContentResolver().loadThumbnail(u, new Size(500, 500), null);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            bm.compress(Bitmap.CompressFormat.JPEG, 88, bo);
            data = bo.toByteArray();
        } catch (Throwable ignored) {}
        if (data == null) { out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes()); return; }
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: " + data.length + "\r\nCache-Control: max-age=86400\r\nConnection: close\r\n\r\n").getBytes());
        if (!headOnly) out.write(data);
        out.flush();
    }
}
