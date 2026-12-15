package de.lutor.radio;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Nimmt die Knöpfe aus der Benachrichtigung entgegen und schickt sie an Volumio. */
public class CommandReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String cmd = i.getStringExtra("cmd");
        if (cmd == null) return;
        final PendingResult r = goAsync();
        if ("fav".equals(cmd)) RemoteService.playFavorite(c);
        else RemoteService.sendCommand(c, cmd);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            try { RemoteService.start(c); } catch (Exception ignored) {}
            r.finish();
        }, 500);
    }
}
