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

    public static final int FULL = 0, STRIP = 3, DIAL = 4;

    public static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        update(c, m, InfoWidget.class, FULL);
        update(c, m, StripWidget.class, STRIP);
        update(c, m, DialWidget.class, DIAL);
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
        int barDp = thin ? 10 : 18, labDp = thin ? 11 : 13;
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
        if (kind == DIAL) return buildDial(c, opts);
        Data.loadLabelMode(c);
        String theme = Data.theme(c);
        boolean pixel = "pixel".equals(theme);
        Pal.W pw = pixel ? Pal.widget(c) : null;
        boolean light = pixel ? pw.light : "light".equals(theme);
        int fg = pixel ? pw.fg : light ? Color.rgb(32, 33, 36) : Color.WHITE;
        int fg2 = pixel ? pw.fg2 : light ? Color.argb(140, 32, 33, 36) : Color.argb(150, 255, 255, 255);

        int layout = kind == STRIP ? R.layout.widget_strip : R.layout.widget;
        RemoteViews v = new RemoteViews(c.getPackageName(), layout);
        if (pixel) {
            v.setInt(R.id.root, "setBackgroundResource", 0);
            vis(v, R.id.iv_bg, true);
            float d = c.getResources().getDisplayMetrics().density;
            int wDp = 320, hDp = kind == FULL ? 150 : 60;
            if (opts != null) {
                if (opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) > 0) wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
                if (opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) > 0) hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            }
            float rad = Math.min(28 * d, Math.min(wDp, hDp) * d / 2f);
            v.setImageViewBitmap(R.id.iv_bg, Pal.roundBg(pw.bg, (int) (wDp * d), (int) (hDp * d), rad));
        } else {
            vis(v, R.id.iv_bg, false);
            v.setInt(R.id.root, "setBackgroundResource", bgRes(theme));
        }

        boolean sA = false, sP = Data.opt(c, "show_power");

        // «Екстрені відключення» — помаранчевий підпис під графіком (як у застосунку); плашка вгорі не потрібна
        boolean em = Data.emergency(c);
        sA = em;
        vis(v, R.id.tv_alert, false);
        vis(v, R.id.tv_emerg, em);
        vis(v, R.id.tv_power, sP);
        int bulb = Data.bulbRes(c);
        vis(v, R.id.iv_bulb, sP && bulb != 0);
        if (bulb != 0) v.setImageViewResource(R.id.iv_bulb, bulb);
        v.setTextColor(R.id.tv_power, fg);

        if (kind == FULL) {
            v.setTextViewText(R.id.tv_alert, "⚠ Екстрені відключення · графік може не діяти");
            String off = Data.offToday(c);
            v.setTextViewText(R.id.tv_power, (bulb != 0 ? Data.noIcon(Data.powerLine(c)) : Data.powerLine(c)) + (off.length() > 0 ? " · " + off : ""));
            boolean sB = sP && Data.opt(c, "show_bar");
            String tm = sB && Data.opt(c, "show_tomorrow") && !Data.rollingActive(c) ? Data.tomorrowSlots(c) : null;
            setBar(c, v, sB, light, opts, true, fullBar(c, opts, light, sA, Data.opt(c, "show_updated"), tm != null));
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
            v.setTextViewText(R.id.tv_alert, "⚠ ЕКСТРЕНІ");
            String ps = bulb != 0 ? Data.noIcon(Data.powerShort(c)) : Data.powerShort(c);
            String g = Data.group(c);
            v.setTextViewText(R.id.tv_power, ps + (g.length() > 0 ? " · гр. " + g : ""));
            String off = Data.offToday(c);
            vis(v, R.id.tv_total, sP && off.length() > 0);
            v.setTextViewText(R.id.tv_total, off);
            v.setTextColor(R.id.tv_total, fg2);
            boolean sB = sP && Data.opt(c, "show_bar");
            setBar(c, v, sB, light, opts, true, stripBarMid(c, opts, light));
        } else {
            v.setTextViewText(R.id.tv_alert, Data.alertShort(c));
            v.setTextViewText(R.id.tv_power, Data.powerShort(c));
        }

        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 10 + kind, open,
                PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000));
        return v;
    }

    /** Розраховує розмір смуги так, щоб вона заповнила вільне місце віджета без спотворень. */
    static android.graphics.Bitmap fullBar(Context c, android.os.Bundle o, boolean light,
                                           boolean sA, boolean sU, boolean sT) {
        float d = c.getResources().getDisplayMetrics().density;
        int wDp = 300, hDp = 150;
        if (o != null) {
            int mw = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            int mh = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            if (mw > 0) wDp = mw;
            if (mh > 0) hDp = mh;
        }
        int used = 20 + 22 + 6;                // відступи + рядок світла
        if (sA) used += 15;   // рядок «Екстрені відключення»
        if (sU) used += 14;
        if (sT) used += 27;                   // «завтра» + тонка смуга
        int availDp = Math.max(26, Math.min(160, hDp - used - 6));
        int labDp = 13;
        int barDp = Math.max(10, Math.min(Data.barHeight(c), availDp - labDp - 2));   // висота з налаштувань
        int wPx = Math.min(1080, (int) ((wDp - 20) * d));
        android.graphics.Bitmap inner = Data.mainBar(c, wPx, (int) ((barDp + labDp + 2) * d), light, (int) (labDp * d));
        int outH = (int) (availDp * d);
        if (outH <= inner.getHeight()) return inner;
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(wPx, outH, android.graphics.Bitmap.Config.ARGB_8888);
        new android.graphics.Canvas(out).drawBitmap(inner, 0, (outH - inner.getHeight()) * 0.4f, null);
        return out;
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
        int labelPx = (int) (Math.min(14, Math.max(11, barDp * 0.36f)) * d);
        return Data.mainBar(c, wPx, (int) (barDp * d), light, labelPx);
    }

    static android.graphics.Bitmap tomorrowBar(Context c, android.os.Bundle o, boolean light, String slots) {
        float d = c.getResources().getDisplayMetrics().density;
        int wDp = 300;
        if (o != null && o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) > 0) wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        int wPx = Math.min(1080, (int) ((wDp - 20) * d));
        return Data.drawSlots(slots, Data.midnight(System.currentTimeMillis()), false, wPx, (int) (12 * d), light, 0, Data.widgetBarColors(c),
                null, 0, Data.tomorrowMask(c));
    }

    /**
     * «Середня» смуга 4×1: займає все вільне місце віджета (рядок тексту — вгорі, підписи — внизу),
     * а сама смуга трохи вища, ніж раніше, але не більше ~30 dp.
     */
    static android.graphics.Bitmap stripBarMid(Context c, android.os.Bundle o, boolean light) {
        float d = c.getResources().getDisplayMetrics().density;
        int wDp = 300, hDp = 70;
        if (o != null) {
            int mw = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            int mh = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            if (mw > 0) wDp = mw;
            if (mh > 0) hDp = mh;
        }
        int availDp = Math.max(34, hDp - 12 - 19 - 3);   // відступи + рядок тексту + проміжок
        int labDp = 13;
        int barDp = Math.max(10, Math.min(Data.barHeight(c), availDp - labDp - 6));   // висота з налаштувань — не змінюється
        // «Екстрені відключення» займає лише вільний відступ під підписами, смуга лишається тієї ж висоти
        if (Data.emergency(c)) availDp = Math.max(barDp + labDp + 2, availDp - 18);
        int wPx = Math.min(1080, (int) ((wDp - 16) * d));
        android.graphics.Bitmap inner = Data.mainBar(c, wPx, (int) ((barDp + labDp + 2) * d), light, (int) (labDp * d));
        int outH = (int) (availDp * d);
        if (outH <= inner.getHeight()) return inner;
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(wPx, outH, android.graphics.Bitmap.Config.ARGB_8888);
        float top = (outH - inner.getHeight()) * 0.4f;   // смуга трохи нижче тексту, підписи ближче до низу
        new android.graphics.Canvas(out).drawBitmap(inner, 0, top, null);
        return out;
    }

    static RemoteViews buildDial(Context c, android.os.Bundle o) {
        float d = c.getResources().getDisplayMetrics().density;
        int wDp = 160, hDp = 160;
        if (o != null) {
            if (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) > 0) wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            if (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) > 0) hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        }
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_dial);
        v.setImageViewBitmap(R.id.iv_dial, Dial.render(c, (int) (wDp * d), (int) (hDp * d)));
        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 14, open,
                PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000));
        return v;
    }

    static boolean hasDial(Context c) {
        int[] ids = AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, DialWidget.class));
        return ids != null && ids.length > 0;
    }
}
