package ua.krivbas.info;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;

/**
 * Системна палітра Material You (Android 12+) — ті самі кольори, що в годинника й погоди Pixel,
 * підібрані під шпалери. На старіших Android — спокійні запасні кольори.
 */
public final class Pal {
    private Pal() {}

    /** Колір системної палітри за назвою, напр. "system_accent1_200". */
    public static int sys(Context c, String name, int fallback) {
        if (Build.VERSION.SDK_INT < 31) return fallback;
        try {
            int id = c.getResources().getIdentifier(name, "color", "android");
            return id == 0 ? fallback : c.getResources().getColor(id);
        } catch (Throwable t) { return fallback; }
    }

    public static boolean night(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Кольори віджета в темі Pixel. */
    public static final class W {
        public int bg, fg, fg2, on, off, unk, now, calm;
        public boolean light;
    }

    public static W widget(Context c) {
        W p = new W();
        p.light = !night(c);
        if (p.light) {
            p.bg = sys(c, "system_accent2_50", Color.rgb(255, 237, 229));
            p.fg = sys(c, "system_accent2_900", Color.rgb(44, 22, 13));
            p.fg2 = sys(c, "system_accent2_600", Color.rgb(132, 84, 64));
            p.on = sys(c, "system_accent1_500", Color.rgb(171, 97, 63));
            p.off = sys(c, "system_accent2_100", Color.rgb(255, 219, 204));
            p.unk = sys(c, "system_neutral2_100", Color.rgb(240, 223, 216));
            p.now = sys(c, "system_accent3_500", Color.rgb(140, 120, 40));
            p.calm = sys(c, "system_accent1_600", Color.rgb(140, 75, 45));
        } else {
            p.bg = sys(c, "system_accent2_800", Color.rgb(72, 43, 30));
            p.fg = sys(c, "system_accent1_100", Color.rgb(255, 219, 204));
            p.fg2 = sys(c, "system_accent2_200", Color.rgb(231, 189, 172));
            p.on = sys(c, "system_accent1_200", Color.rgb(255, 181, 150));
            p.off = sys(c, "system_accent2_700", Color.rgb(98, 62, 47));
            p.unk = sys(c, "system_neutral2_700", Color.rgb(85, 70, 64));
            p.now = sys(c, "system_accent3_200", Color.rgb(230, 210, 140));
            p.calm = sys(c, "system_accent1_200", Color.rgb(255, 181, 150));
        }
        return p;
    }

    /** Кольори смуги: {світло є, нема, невідомо, підписи, позначка «зараз»}. */
    public static int[] barColors(W p) {
        return new int[]{p.on, p.off, p.unk, Color.argb(190, Color.red(p.fg), Color.green(p.fg), Color.blue(p.fg)), p.now};
    }

    /** Заокруглений фон потрібного розміру (RemoteViews не вміють фарбувати фон динамічним кольором). */
    public static Bitmap roundBg(int color, int wPx, int hPx, float radiusPx) {
        wPx = Math.max(8, Math.min(1400, wPx));
        hPx = Math.max(8, Math.min(1400, hPx));
        Bitmap b = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        new Canvas(b).drawRoundRect(new RectF(0, 0, wPx, hPx), radiusPx, radiusPx, p);
        return b;
    }
}
