package de.lutor.radio;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.widget.RemoteViews;

/** Widget für den Startbildschirm: Titel, Zimmer, Zurück/Play/Weiter und der Lieblingssender. */
public class WidgetProvider extends AppWidgetProvider {
    private static Bitmap lastArt;

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        render(c, null);
    }

    static void render(Context c, Bitmap art) {
        if (art != null) lastArt = Bitmap.createScaledBitmap(art, 168, Math.max(1, art.getHeight() * 168 / Math.max(1, art.getWidth())), true);
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, WidgetProvider.class));
        if (ids.length == 0) return;

        SharedPreferences p = c.getSharedPreferences(RemoteService.PREFS, Context.MODE_PRIVATE);
        String title = p.getString("w_title", "");
        String room = p.getString("room", "");
        boolean playing = p.getBoolean("w_playing", false);
        String fav = p.getString("fav_name", "");

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.w_title, title.isEmpty() ? "Tubus" : title);
        v.setTextViewText(R.id.w_room, room);
        v.setTextViewText(R.id.w_fav, fav.isEmpty() ? "★ Favorit anlegen" : "★ " + fav);
        v.setImageViewResource(R.id.w_play, playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
        if (lastArt != null) v.setImageViewBitmap(R.id.w_art, lastArt);

        v.setOnClickPendingIntent(R.id.w_prev, cmd(c, "prev", 11));
        v.setOnClickPendingIntent(R.id.w_play, cmd(c, "toggle", 12));
        v.setOnClickPendingIntent(R.id.w_next, cmd(c, "next", 13));
        v.setOnClickPendingIntent(R.id.w_fav, fav.isEmpty() ? open(c) : cmd(c, "fav", 14));
        v.setOnClickPendingIntent(R.id.w_text, open(c));
        v.setOnClickPendingIntent(R.id.w_art, open(c));
        m.updateAppWidget(ids, v);
    }

    private static PendingIntent cmd(Context c, String cmd, int req) {
        Intent i = new Intent(c, CommandReceiver.class).putExtra("cmd", cmd);
        return PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static PendingIntent open(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 20, i, PendingIntent.FLAG_IMMUTABLE);
    }
}
