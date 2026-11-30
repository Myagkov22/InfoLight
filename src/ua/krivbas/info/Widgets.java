package ua.krivbas.info;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.View;
import android.widget.RemoteViews;

/** Малювання всіх варіантів віджетів з урахуванням теми та перемикачів. */
public final class Widgets {
    private Widgets() {}

    public static final int FULL = 0, COMPACT = 1, MINI = 2, STRIP = 3;

    public static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        update(c, m, InfoWidget.class, FULL);
        update(c, m, CompactWidget.class, COMPACT);
        update(c, m, MiniWidget.class, MINI);
        update(c, m, StripWidget.class, STRIP);
    }

    static void update(Context c, AppWidgetManager m, Class<?> cls, int kind) {
        int[] ids = m.getAppWidgetIds(new ComponentName(c, cls));
        if (ids == null) return;
        for (int id : ids) m.updateAppWidget(id, build(c, kind, m.getAppWidgetOptions(id)));
    }

    public static RemoteViews build(Context c, int kind) { return build(c, kind, null); }

    /** Смуга: «fill» — розтягується (iv_bar), «thin»/«mid» — фіксована висота (iv_bar_fixed). */
    static void setBar(Context c, RemoteViews v, boolean show, boolean light, android.os.Bundle o, boolean forceFill, android.graphics.Bitmap fillBmp) {
        String size = forceFill ? "fill" : Data.barSize(c);
        boolean fill = "fill".equals(size);
        vis(v, R.id.iv_bar, show && fill);
        vis(v, R.id.iv_bar_fixed, show && !fill);
        if (!show) return;
        if (fill) { v.setImageViewBitmap(R.id.iv_bar, fillBmp); return; }
        float d = c.getResources().getDisplayMetrics().density;
        int wDp = 300;
        if (o != null && o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) > 0) wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        boolean thin = "thin".equals(size);
        int barDp = thin ? 10 : 18, labDp = thin ? 9 : 10;
        int wPx = Math.min(1080, (int) ((wDp - 18) * d));
        v.setImageViewBitmap(R.id.iv_bar_fixed, Data.mainBar(c, wPx,
                (int) ((barDp + labDp + 2) * d), light, (int) (labDp * d)));
    }

    static int bgRes(String theme) {
        if ("light".equals(theme)) return R.drawable.bg_widget_light;
        if ("navy".equals(theme)) return R.drawable.bg_widget_navy;
        if ("graphite".equals(theme)) return R.drawable.bg_widget_graphite;
        if ("forest".equals(theme)) return R.drawable.bg_widget_forest;
        if ("clear".equals(theme)) return R.drawable.bg_widget_clear;
        if ("amoled".equals(theme)) return R.drawable.bg_widget_amoled;
        return R.drawable.bg_widget;
    }

    static void vis(RemoteViews v, int id, boolean show) { v.setViewVisibility(id, show ? View.VISIBLE : View.GONE); }

    /** Будує RemoteViews; використовується і для віджетів, і для превʼю в налаштуваннях. */
    public static RemoteViews build(Context c, int kind, android.os.Bundle opts) {
        String theme = Data.theme(c);
        boolean light = "light".equals(theme);
        int fg = light ? Color.rgb(32, 33, 36) : Color.WHITE;
        int fg2 = light ? Color.argb(140, 32, 33, 36) : Color.argb(150, 255, 255, 255);

        int layout = kind == COMPACT ? R.layout.widget_compact : kind == MINI ? R.layout.widget_mini
                : kind == STRIP ? R.layout.widget_strip : R.layout.widget;
        RemoteViews v = new RemoteViews(c.getPackageName(), layout);
        v.setInt(R.id.root, "setBackgroundResource", bgRes(theme));

        boolean sA = Data.opt(c, "show_alert"), sP = Data.opt(c, "show_power"),
                sW = Data.opt(c, "show_weather"), sE = Data.opt(c, "show_eco") && Eco.enabled(c);

        vis(v, R.id.tv_alert, sA);
        v.setInt(R.id.tv_alert, "setBackgroundResource", Data.alertBg(c));
        vis(v, R.id.tv_power, sP);
        v.setTextColor(R.id.tv_power, fg);
        vis(v, R.id.tv_weather, sW);
        v.setTextColor(R.id.tv_weather, fg);
        vis(v, R.id.tv_eco, sE);
        v.setTextColor(R.id.tv_eco, fg);

        if (kind == FULL) {
            v.setTextViewText(R.id.tv_alert, Data.alertLine(c));
            v.setTextViewText(R.id.tv_power, Data.powerLine(c));
            v.setTextViewText(R.id.tv_weather, Data.weatherLine(c));
            String eco = Eco.line(c);
            v.setTextViewText(R.id.tv_eco, eco == null ? "" : eco);
            boolean sB = sP && Data.opt(c, "show_bar");
            String tm = sB && Data.opt(c, "show_tomorrow") && !Data.rollingActive(c) ? Data.tomorrowSlots(c) : null;
            setBar(c, v, sB, light, opts, true, fullBar(c, opts, light, sA, sW, sE, Data.opt(c, "show_updated"), tm != null));
            vis(v, R.id.tv_tm_label, tm != null);
            vis(v, R.id.iv_bar_tm, tm != null);
            if (tm != null) {
                v.setTextColor(R.id.tv_tm_label, fg2);
                v.setImageViewBitmap(R.id.iv_bar_tm, tomorrowBar(c, opts, light, tm));
            }
            vis(v, R.id.tv_updated, Data.opt(c, "show_updated"));
            v.setTextColor(R.id.tv_updated, fg2);
            v.setTextViewText(R.id.tv_updated, Data.updatedLine(c));
        } else if (kind == STRIP) {
            v.setTextViewText(R.id.tv_alert, Data.alertShort(c));
            String ps = Data.powerShort(c);
            String g = Data.group(c);
            v.setTextViewText(R.id.tv_power, ps + (g.length() > 0 ? " · гр. " + g : ""));
            v.setTextViewText(R.id.tv_weather, Data.weatherShort(c));
            String eco = Eco.shortLine(c);
            v.setTextViewText(R.id.tv_eco, eco == null ? "" : eco);
            boolean sB = sP && Data.opt(c, "show_bar");
            setBar(c, v, sB, light, opts, false, "fill".equals(Data.barSize(c)) ? stripBar(c, opts, light) : null);
        } else {
            v.setTextViewText(R.id.tv_alert, Data.alertShort(c));
            v.setTextViewText(R.id.tv_power, Data.powerShort(c));
            v.setTextViewText(R.id.tv_weather, Data.weatherShort(c));
            String eco = Eco.shortLine(c);
            v.setTextViewText(R.id.tv_eco, eco == null ? "" : eco);
        }

        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 10 + kind, open,
                PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000));
        return v;
    }

    /** Розраховує розмір смуги так, щоб вона заповнила вільне місце віджета без спотворень. */
    static android.graphics.Bitmap fullBar(Context c, android.os.Bundle o, boolean light,
                                           boolean sA, boolean sW, boolean sE, boolean sU, boolean sT) {
        float d = c.getResources().getDisplayMetrics().density;
        int wDp = 300, hDp = 150;
        if (o != null) {
            int mw = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            int mh = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            if (mw > 0) wDp = mw;
            if (mh > 0) hDp = mh;
        }
        int used = 20 + 22 + 6;                // відступи + рядок світла
        if (sA) used += 26;
        if (sW) used += 22;
        if (sE) used += 20;
        if (sU) used += 14;
        if (sT) used += 27;                   // «завтра» + тонка смуга
        int barDp = Math.max(26, Math.min(160, hDp - used - 6));
        int wPx = Math.min(1080, (int) ((wDp - 20) * d));
        int hPx = (int) (barDp * d);
        int labelPx = (int) (Math.min(14, Math.max(10, barDp * 0.28f)) * d);
        return Data.mainBar(c, wPx, hPx, light, labelPx);
    }

    static android.graphics.Bitmap stripBar(Context c, android.os.Bundle o, boolean light) {
        float d = c.getResources().getDisplayMetrics().density;
        int wDp = 300, hDp = 60;
        if (o != null) {
            int mw = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            int mh = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            if (mw > 0) wDp = mw;
            if (mh > 0) hDp = mh;
        }
        int barDp = Math.max(16, Math.min(120, hDp - 9 - 18 - 3));
        int wPx = Math.min(1080, (int) ((wDp - 16) * d));
        int labelPx = (int) (Math.min(11, Math.max(8, barDp * 0.33f)) * d);
        return Data.mainBar(c, wPx, (int) (barDp * d), light, labelPx);
    }

    static android.graphics.Bitmap tomorrowBar(Context c, android.os.Bundle o, boolean light, String slots) {
        float d = c.getResources().getDisplayMetrics().density;
        int wDp = 300;
        if (o != null && o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) > 0) wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        int wPx = Math.min(1080, (int) ((wDp - 20) * d));
        return Data.bar(slots, false, wPx, (int) (12 * d), light, 0);
    }
}
