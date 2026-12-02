package ua.krivbas.info;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

/** Круглий віджет 2×2 — доба по колу. */
public class DialWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, Widgets.build(c, Widgets.DIAL, m.getAppWidgetOptions(id)));
        MonitorService.start(c, false);
    }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) {
        m.updateAppWidget(id, Widgets.build(c, Widgets.DIAL, o));
    }

    @Override public void onEnabled(Context c) { MonitorService.start(c, true); }
}
