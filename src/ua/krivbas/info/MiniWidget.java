package ua.krivbas.info;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

public class MiniWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        m.updateAppWidget(ids, Widgets.build(c, Widgets.MINI));
        MonitorService.start(c, false);
    }

    @Override public void onEnabled(Context c) { MonitorService.start(c, true); }
}
