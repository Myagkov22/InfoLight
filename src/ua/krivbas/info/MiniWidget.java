package ua.krivbas.info;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.widget.RemoteViews;

/** Міні-віджет 1×1: лампочка і час до перемикання. */
public class MiniWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, build(c, m.getAppWidgetOptions(id)));
        MonitorService.start(c, false);
    }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) {
        m.updateAppWidget(id, build(c, o));
    }

    @Override public void onEnabled(Context c) { MonitorService.start(c, true); }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, MiniWidget.class));
        if (ids == null) return;
        for (int id : ids) m.updateAppWidget(id, build(c, m.getAppWidgetOptions(id)));
    }

    static RemoteViews build(Context c, Bundle o) {
        float d = c.getResources().getDisplayMetrics().density;
        int wDp = 70, hDp = 70;
        if (o != null) {
            if (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) > 0) wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            if (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) > 0) hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        }
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_mini);
        v.setImageViewBitmap(R.id.iv_mini, render(c, (int) (wDp * d), (int) (hDp * d)));
        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 15, open,
                PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000 /* IMMUTABLE */));
        return v;
    }

    static Bitmap render(Context c, int w, int h) {
        int S = Math.max(60, Math.min(w, h));
        Bitmap bm = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        String theme = Data.theme(c);
        boolean std = "pixel".equals(theme);
        Pal.W pw = std ? Pal.widget(c) : null;
        boolean light = std ? pw.light : "light".equals(theme);
        int fg = std ? pw.fg : light ? Color.rgb(32, 33, 36) : Color.WHITE;
        int fg2 = std ? pw.fg2 : light ? Color.argb(140, 32, 33, 36) : Color.argb(150, 255, 255, 255);
        // фон як у інших віджетів
        if ("soft".equals(theme)) { }
        else if (std) cv.drawBitmap(Pal.roundBg(pw.bg, S, S, S * 0.28f), 0, 0, null);
        else {
            Drawable bg = c.getResources().getDrawable(Widgets.bgRes(theme));
            bg.setBounds(0, 0, S, S);
            bg.draw(cv);
        }
        Data.Power p = Data.power(c);
        if ("soft".equals(theme)) return renderSoft(c, bm, cv, S, p);
        int bulb = Data.bulbRes(c);
        float iconS = S * 0.34f;
        if (bulb != 0) {
            Drawable b = c.getResources().getDrawable(bulb);
            int l = (int) ((S - iconS) / 2f), t = (int) (S * 0.1f);
            b.setBounds(l, t, l + (int) iconS, t + (int) iconS);
            b.draw(cv);
        }
        String big, small;
        if (p.nextChangeAt > 0) {
            if (Data.countdown(c)) {
                long m = Math.max(0, (p.nextChangeAt - System.currentTimeMillis() + 59999) / 60000);
                big = m >= 60 ? (m / 60) + ":" + (m % 60 < 10 ? "0" : "") + (m % 60) : m + " хв";
                small = p.now == '2' ? "до світла" : "до вимк.";
            } else {
                big = Data.hm(p.nextChangeAt);
                small = p.now == '2' ? "увімкнення" : "вимкнення";
            }
        } else {
            big = p.now == '2' ? "Світла нема" : p.now == '1' ? "Світло є" : "—";
            small = p.now == '0' ? "немає графіка" : "до кінця доби";
        }
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tp.setColor(fg);
        float bs = S * 0.25f;
        tp.setTextSize(bs);
        while (tp.measureText(big) > S * 0.86f && bs > 8) { bs -= 1; tp.setTextSize(bs); }
        cv.drawText(big, S / 2f, S * 0.71f, tp);
        tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        tp.setColor(fg2);
        float ss = S * 0.13f;
        tp.setTextSize(ss);
        while (tp.measureText(small) > S * 0.86f && ss > 6) { ss -= 0.5f; tp.setTextSize(ss); }
        cv.drawText(small, S / 2f, S * 0.88f, tp);
        return bm;
    }

    /** «Soft»: опуклий квадрат і кільце відліку. */
    static Bitmap renderSoft(Context c, Bitmap bm, Canvas cv, int S, Data.Power p) {
        float d = c.getResources().getDisplayMetrics().density;
        float m = Math.min(5 * d, S * 0.07f);
        android.graphics.Path sq = new android.graphics.Path();
        sq.addRoundRect(new android.graphics.RectF(m, m, S - m, S - m), S * 0.26f, S * 0.26f, android.graphics.Path.Direction.CW);
        Soft.raised(cv, sq, 3.5f * d, 1.8f * d, Soft.BG);
        String big, small;
        if (p.nextChangeAt > 0) {
            if (Data.countdown(c)) {
                long mm = Math.max(0, (p.nextChangeAt - System.currentTimeMillis() + 59999) / 60000);
                big = mm >= 60 ? (mm / 60) + ":" + (mm % 60 < 10 ? "0" : "") + (mm % 60) : mm + " хв";
                small = "до " + Data.hm(p.nextChangeAt);
            } else {
                big = Data.hm(p.nextChangeAt);
                small = p.now == '2' ? "увімкнення" : "вимкнення";
            }
        } else {
            big = p.now == '2' ? "нема" : p.now == '1' ? "є" : "—";
            small = p.now == '0' ? "немає графіка" : "світло";
        }
        int arc = p.now == '2' ? (Data.customOff(c) != 0 ? Data.customOff(c) : Soft.OFF) : (Data.customOn(c) != 0 ? Data.customOn(c) : Soft.ACC);
        Soft.countdownRing(cv, S / 2f, S / 2f, S * 0.31f, S * 0.06f, p.now == '0' ? 0f : Soft.leftFrac(c, p), arc, big, small, S * 0.17f);
        return bm;
    }
}
