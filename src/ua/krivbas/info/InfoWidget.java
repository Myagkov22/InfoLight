package ua.krivbas.info;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Віджет на робочий стіл. */
public class InfoWidget extends AppWidgetProvider {

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        render(c, m, ids);
        MonitorService.start(c, false);
    }

    @Override public void onEnabled(Context c) { MonitorService.start(c, true); }

    public static void updateAll(Context c) { Widgets.updateAll(c); }

    static void render(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, Widgets.build(c, Widgets.FULL, m.getAppWidgetOptions(id)));
    }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle o) {
        m.updateAppWidget(id, Widgets.build(c, Widgets.FULL, o));
    }

    /** Рядок графіка для поточної календарної доби. */
    static String currentDaySlots(Context c) {
        String local = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
        android.content.SharedPreferences p = Data.st(c);
        if (local.equals(p.getString("date_today", ""))) return p.getString("today", "");
        if (local.equals(p.getString("date_tomorrow", ""))) return p.getString("tomorrow", "");
        return "";
    }
}
