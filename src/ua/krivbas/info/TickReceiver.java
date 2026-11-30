package ua.krivbas.info;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Будильник: будить сервіс для чергової перевірки. */
public class TickReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        MonitorService.start(c, MonitorService.ACTION_WARN.equals(i.getAction()) ? MonitorService.ACTION_WARN : MonitorService.ACTION_TICK);
    }
}
