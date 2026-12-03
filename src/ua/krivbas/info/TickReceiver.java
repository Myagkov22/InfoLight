package ua.krivbas.info;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Будильники і ручні оновлення: короткий прохід у фоні (без постійної служби). */
public class TickReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        MonitorService.handle(c, i.getAction() == null ? MonitorService.ACTION_TICK : i.getAction(), goAsync());
    }
}
