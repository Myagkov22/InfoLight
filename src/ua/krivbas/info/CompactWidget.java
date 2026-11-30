package ua.krivbas.info;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

public class CompactWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        m.updateAppWidget(ids, Widgets.build(c, Widgets.COMPACT));
        MonitorService.start(c, false);
    }

    @Override public void onEnabled(Context c) { MonitorService.start(c, true); }
}
