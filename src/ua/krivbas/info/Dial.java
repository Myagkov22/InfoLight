package ua.krivbas.info;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.Calendar;

/** Круглий віджет 2×2: доба по колу (стилі A–D), малюється однією картинкою. */
public final class Dial {
    private Dial() {}

    public static String style(Context c) { return "D"; }          // з 6.3 — лише «Стрілка»
    public static boolean solid(Context c) {   // з 7.4 — той самий «Вигляд», що й у смуги
        String v = Data.cfg(c).getString("bar_style", "seg");
        return "solid".equals(v) || "past".equals(v);
    }

    static float ang(float hour) { return -90f + hour * 15f; }

    /** Кольори: {фон, текст, другорядний текст, світло є, нема, невідомо, «зараз»}. */
    static int[] colors(Context c) {
        String th = Data.theme(c);
        if ("pixel".equals(th)) {
            Pal.W p = Pal.widget(c);
            return new int[]{p.bg, p.fg, p.fg2, p.on, p.off, p.unk, nowColor(p.now, p.on, p.light)};
        }
        if ("soft".equals(th)) {
            int on = Data.customOn(c) != 0 ? Data.customOn(c) : Soft.ON;
            int off = Data.customOff(c) != 0 ? Data.customOff(c) : Soft.OFF;
            return new int[]{Soft.BG, Soft.FG, Soft.FG2, on, off, Soft.UNK, Soft.ACC};
        }
        boolean light = "light".equals(th);
        int bg;
        if (light) bg = Color.argb(242, 255, 255, 255);
        else if ("clear".equals(th)) bg = Color.argb(89, 0, 0, 0);
        else if ("amoled".equals(th)) bg = Color.BLACK;
        else if ("navy".equals(th)) bg = Color.argb(240, 18, 28, 51);
        else if ("graphite".equals(th)) bg = Color.argb(242, 48, 50, 54);
        else if ("forest".equals(th)) bg = Color.argb(240, 20, 42, 32);
        else bg = Color.argb(230, 32, 33, 36);
        int fg = light ? Color.rgb(32, 33, 36) : Color.WHITE;
        int fg2 = light ? Color.argb(150, 32, 33, 36) : Color.argb(160, 255, 255, 255);
        int on = Color.rgb(67, 160, 71);
        int off = light ? Color.rgb(205, 205, 210) : Color.rgb(70, 70, 76);
        int unk = light ? Color.rgb(235, 235, 238) : Color.rgb(110, 110, 110);
        if (Data.customOn(c) != 0) on = Data.customOn(c);     // свої кольори смуги
        if (Data.customOff(c) != 0) off = Data.customOff(c);
        return new int[]{bg, fg, fg2, on, off, unk, light ? Color.rgb(230, 81, 0) : Color.rgb(255, 179, 0)};
    }

    static int nowColor(int c, int on, boolean light) {
        float[] hsv = new float[3];
        Color.colorToHSV(c, hsv);
        if (hsv[1] < 0.45f || Math.abs(Data.lum(c) - Data.lum(on)) < 0.25) return light ? Color.rgb(230, 81, 0) : Color.rgb(255, 179, 0);
        return c;
    }

    /** Малює віджет розміром w×h пікселів. */
    public static Bitmap render(Context c, int w, int h) {
        w = Math.max(120, Math.min(1200, w));
        h = Math.max(120, Math.min(1200, h));
        int[] col = colors(c);
        String st = style(c);
        boolean solid = solid(c);
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float S = Math.min(w, h);
        float cx = w / 2f, cy = h / 2f;

        // фон
        String alert = Data.st(c).getString("alert", "?");
        boolean soft = "soft".equals(Data.theme(c));
        if (soft) {   // опуклий диск і вдавлений жолоб під кільцем
            float dd = c.getResources().getDisplayMetrics().density;
            android.graphics.Path disc = new android.graphics.Path();
            disc.addCircle(cx, cy, S * 0.5f - 5 * dd, android.graphics.Path.Direction.CW);
            Soft.raised(cv, disc, 4 * dd, 2 * dd, Soft.BG);
            float rr0 = S * 0.355f, rw0 = S * 0.045f;
            android.graphics.Path gr = new android.graphics.Path();
            gr.setFillType(android.graphics.Path.FillType.EVEN_ODD);
            gr.addCircle(cx, cy, rr0 + rw0 * 0.95f, android.graphics.Path.Direction.CW);
            gr.addCircle(cx, cy, rr0 - rw0 * 0.95f, android.graphics.Path.Direction.CW);
            Soft.inset(cv, gr, 2.5f * dd, 1.2f * dd, Soft.WELL);
        } else {
        p.setColor(col[0]);
        float rad = Math.min(S * 0.22f, 28 * c.getResources().getDisplayMetrics().density);
        cv.drawRoundRect(new RectF(0, 0, w, h), rad, rad, p);
        }
        // точка тривоги
        int dotC = "A".equals(alert) ? Color.rgb(229, 57, 53) : "P".equals(alert) ? Color.rgb(239, 108, 0)
                : "N".equals(alert) ? Color.rgb(67, 160, 71) : Color.rgb(120, 120, 120);

        String today = InfoWidget.currentDaySlots(c);
        String tm = Data.tomorrowSlots(c);
        Data.Power pw = Data.power(c);
        long now = System.currentTimeMillis();
        Calendar cal = Calendar.getInstance();
        float nowH = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f;
        // «Ковзне» коло: якщо є графік на завтра, то години, що минули більш ніж 2 год тому,
        // замінюються завтрашніми (той самий час доби). Межа зсувається щогодини.
        String ringS = today;
        int seam = -1;
        if (tm != null && today != null && today.length() == 48 && tm.length() == 48) {
            int b = Math.max(0, cal.get(Calendar.HOUR_OF_DAY) - 2) * 2;
            if (b > 0) { ringS = tm.substring(0, b) + today.substring(b); seam = b; }
        }

        float r, rw;
        if ("B".equals(st)) { r = S * 0.30f; rw = S * 0.055f; }
        else if ("C".equals(st)) { r = S * 0.375f; rw = S * 0.05f; }
        else if ("D".equals(st)) { r = S * 0.355f; rw = S * 0.045f; }
        else { r = S * 0.36f; rw = S * 0.07f; }

        ring(cv, cx, cy, r, rw, ringS, col, solid);
        if (seam > 0) {   // шов між завтра і сьогодні — тонкий проміжок кольору фону
            double ts = Math.toRadians(ang(seam / 2f));
            Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
            sp.setColor(col[0]); sp.setStrokeWidth(S * 0.016f);
            float a1 = r - rw * 0.7f, a2 = r + rw * 0.7f;
            cv.drawLine(cx + (float) Math.cos(ts) * a1, cy + (float) Math.sin(ts) * a1, cx + (float) Math.cos(ts) * a2, cy + (float) Math.sin(ts) * a2, sp);
        }
        if ("C".equals(st)) ring(cv, cx, cy, r - rw * 0.5f - S * 0.055f, S * 0.028f, tm != null ? tm : "", col, solid);

        // «зараз»
        if (!"D".equals(st)) {
            double t = Math.toRadians(ang(nowH));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(S * 0.026f);
            p.setColor(Data.lum(col[0]) > 0.5 ? Color.argb(200, 255, 255, 255) : Color.argb(220, 0, 0, 0));
            float r1 = r - rw * 0.75f, r2 = r + rw * 0.75f;
            cv.drawLine(cx + (float) Math.cos(t) * r1, cy + (float) Math.sin(t) * r1, cx + (float) Math.cos(t) * r2, cy + (float) Math.sin(t) * r2, p);
            p.setStrokeWidth(S * 0.014f);
            p.setColor(col[6]);
            cv.drawLine(cx + (float) Math.cos(t) * r1, cy + (float) Math.sin(t) * r1, cx + (float) Math.cos(t) * r2, cy + (float) Math.sin(t) * r2, p);
        }

        String left = pw.nextChangeAt > 0 ? hm(pw.nextChangeAt - now) : "—";
        String next = pw.now == '1' ? (pw.nextOffAt > 0 ? "відкл. " + range(pw.nextOffAt, pw.nextOffEnd) : "світло є")
                : pw.now == '2' ? (pw.nextChangeAt > 0 ? "світло о " + Data.hm(pw.nextChangeAt) : "світла нема")
                : "немає графіка";
        int bulbRes = pw.now == '1' ? R.drawable.ic_bulb_on : pw.now == '2' ? R.drawable.ic_bulb_off : 0;

        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setTextAlign(Paint.Align.CENTER);
        Typeface bold = Typeface.create("sans-serif-medium", Typeface.NORMAL);

        if ("A".equals(st)) {
            hourLabels(cv, cx, cy, r - rw * 0.5f - S * 0.06f, S * 0.05f, col[2], new int[]{0, 6, 12, 18});
            bulb(c, cv, bulbRes, cx, cy - S * 0.15f, S * 0.12f);
            text(cv, tp, left, cx, cy + S * 0.07f, S * 0.14f, col[1], bold);
            text(cv, tp, next, cx, cy + S * 0.15f, S * 0.048f, col[2], null);
        } else if ("B".equals(st)) {
            switchLabels(cv, cx, cy, r, rw, today, S, col);
            bulb(c, cv, bulbRes, cx, cy - S * 0.115f, S * 0.1f);
            String l2 = pw.nextChangeAt > 0 ? "ще " + Data.left(pw.nextChangeAt) : "—";
            text(cv, tp, l2, cx, cy + S * 0.03f, S * 0.058f, col[1], bold);
            String off = Data.offToday(c);
            text(cv, tp, off.length() > 0 ? off : "без відключень", cx, cy + S * 0.095f, S * 0.042f, col[2], null);
        } else if ("C".equals(st)) {
            bulb(c, cv, bulbRes, cx, cy - S * 0.12f, S * 0.1f);
            text(cv, tp, left, cx, cy + S * 0.05f, S * 0.11f, col[1], bold);
            String o1 = Data.offToday(c);
            text(cv, tp, "сьогодні " + (o1.length() > 0 ? o1.replace("без світла ", "") : "0 год"), cx, cy + S * 0.115f, S * 0.04f, col[2], null);
            text(cv, tp, tm != null ? "завтра " + hours(tm) : "завтра — ще немає", cx, cy + S * 0.165f, S * 0.04f, col[2], null);
        } else {   // D — годинник зі стрілкою
            switchLabels(cv, cx, cy, r, rw, ringS, S, col, seam);
            Paint tk = new Paint(Paint.ANTI_ALIAS_FLAG);
            tk.setColor(col[2]);
            for (int hh = 0; hh < 24; hh++) {
                double t = Math.toRadians(ang(hh));
                float L = hh % 6 == 0 ? S * 0.035f : S * 0.017f;
                tk.setStrokeWidth(hh % 6 == 0 ? S * 0.012f : S * 0.007f);
                float a = r - rw - S * 0.012f;
                cv.drawLine(cx + (float) Math.cos(t) * a, cy + (float) Math.sin(t) * a,
                        cx + (float) Math.cos(t) * (a - L), cy + (float) Math.sin(t) * (a - L), tk);
            }
            double t = Math.toRadians(ang(nowH));
            Paint hand = new Paint(Paint.ANTI_ALIAS_FLAG);
            hand.setStrokeCap(Paint.Cap.ROUND);
            hand.setStrokeWidth(S * 0.045f);
            hand.setColor(col[6]);
            float hl = r - rw - S * 0.07f;
            cv.drawLine(cx, cy, cx + (float) Math.cos(t) * hl, cy + (float) Math.sin(t) * hl, hand);
            cv.drawCircle(cx, cy, S * 0.035f, hand);
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setColor(col[6]);
            cv.drawCircle(cx + (float) Math.cos(t) * r, cy + (float) Math.sin(t) * r, rw * 0.62f, dot);
            // текст — у протилежній від стрілки половині, щоб стрілка не перекривала
            String l1, l2;
            if (pw.now == '1') {
                l1 = pw.nextOffAt > 0 ? "відкл. " + range(pw.nextOffAt, pw.nextOffEnd) : "відключень нема";
                l2 = "";
            } else if (pw.now == '2') {
                l1 = (pw.curOffStart > 0 ? "з " + Data.hm(pw.curOffStart) + " " : "")
                        + (pw.nextChangeAt > 0 ? "до " + Data.hm(pw.nextChangeAt) : "");
                long nOff = pw.nextOffAt > pw.nextChangeAt ? pw.nextOffAt : 0;
                l2 = nOff > 0 ? "далі " + range(nOff, pw.nextOffEnd) : "";
            } else { l1 = "немає графіка"; l2 = ""; }
            boolean up = Math.sin(t) > 0;               // стрілка вниз → текст угорі
            float rowH = S * 0.068f, lh = S * 0.052f;
            float blockH = rowH + lh * (l2.length() > 0 ? 2 : 1);
            float top = up ? cy - S * 0.055f - blockH : cy + S * 0.055f;
            float y0 = top + rowH * 0.5f;
            Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG);
            mp.setTextSize(S * 0.068f);
            mp.setTypeface(bold);
            float tw = mp.measureText(left), bs = S * 0.062f, gap = S * 0.015f;
            float x0 = cx - (bs + gap + tw) / 2;
            bulb(c, cv, bulbRes, x0 + bs / 2, y0, bs);
            tp.setTextAlign(Paint.Align.LEFT);
            text(cv, tp, left, x0 + (bulbRes != 0 ? bs + gap : (bs + gap) / 2), y0 + S * 0.024f, S * 0.068f, col[1], bold);
            tp.setTextAlign(Paint.Align.CENTER);
            text(cv, tp, l1, cx, top + rowH + lh * 0.8f, S * 0.045f, col[1], null);
            if (l2.length() > 0) text(cv, tp, l2, cx, top + rowH + lh * 1.8f, S * 0.04f, col[2], null);
        }
        return bm;
    }

    /** Кільце доби: сегменти по пів години або суцільні дуги. */
    static void ring(Canvas cv, float cx, float cy, float r, float rw, String slots, int[] col, boolean solid) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(rw);
        p.setStrokeCap(Paint.Cap.BUTT);
        RectF o = new RectF(cx - r, cy - r, cx + r, cy + r);
        boolean ok = slots != null && slots.length() == 48;
        if (!solid) {
            for (int i = 0; i < 48; i++) {
                char ch = ok ? slots.charAt(i) : '0';
                p.setColor(ch == '1' ? col[3] : ch == '2' ? col[4] : col[5]);
                cv.drawArc(o, ang(i / 2f) + 0.9f, 7.5f - 1.8f, false, p);
            }
        } else {
            int i = 0;
            while (i < 48) {
                char ch = ok ? slots.charAt(i) : '0';
                int j = i;
                while (j < 48 && (ok ? slots.charAt(j) : '0') == ch) j++;
                p.setColor(ch == '1' ? col[3] : ch == '2' ? col[4] : col[5]);
                if ((j - i) == 48) { cv.drawArc(o, ang(0), 360f, false, p); i = j; continue; }
                // заокруглені кінці: зменшуємо дугу на кут, що відповідає півтовщині, і малюємо з ROUND
                float capDeg = (float) Math.toDegrees(rw / 2f / r);
                float gap = 2.2f;
                float sweep = (j - i) * 7.5f - gap - 2 * capDeg;
                p.setStrokeCap(Paint.Cap.ROUND);
                if (sweep > 0.5f) cv.drawArc(o, ang(i / 2f) + gap / 2 + capDeg, sweep, false, p);
                else { p.setStrokeCap(Paint.Cap.BUTT); cv.drawArc(o, ang(i / 2f) + gap / 2, (j - i) * 7.5f - gap, false, p); }
                i = j;
            }
        }
    }

    static void hourLabels(Canvas cv, float cx, float cy, float r, float ts, int color, int[] hours) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(ts);
        p.setColor(color);
        for (int hh : hours) {
            double t = Math.toRadians(ang(hh));
            cv.drawText(String.valueOf(hh), cx + (float) Math.cos(t) * r, cy + (float) Math.sin(t) * r + ts * 0.36f, p);
        }
    }

    /** Підписи моментів увімкнення/вимкнення по зовнішньому краю кільця. */
    static void switchLabels(Canvas cv, float cx, float cy, float r, float rw, String s, float S, int[] col) {
        switchLabels(cv, cx, cy, r, rw, s, S, col, -1);
    }

    /** seam — індекс шва «завтра|сьогодні»: там перемикання немає; при шві 0:00 — справжня північ. */
    static void switchLabels(Canvas cv, float cx, float cy, float r, float rw, String s, float S, int[] col, int seam) {
        if (s == null || s.length() != 48) return;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(S * 0.041f);
        p.setColor(col[1]);
        float W0 = cx * 2, H0 = cy * 2;
        Paint tk = new Paint(Paint.ANTI_ALIAS_FLAG);
        tk.setColor(col[2]);
        tk.setStrokeWidth(S * 0.006f);
        double lastT = -10;
        for (int i = seam > 0 ? 0 : 1; i < 48; i++) {
            if (i == seam) continue;
            char a = s.charAt((i + 47) % 48), b = s.charAt(i);
            if (a == b || a == '0' || b == '0') continue;
            double t = Math.toRadians(ang(i / 2f));
            if (t - lastT < Math.toRadians(16)) continue;      // не накладати сусідні підписи
            lastT = t;
            float r1 = r + rw * 0.55f, r2 = r1 + S * 0.02f;
            cv.drawLine(cx + (float) Math.cos(t) * r1, cy + (float) Math.sin(t) * r1, cx + (float) Math.cos(t) * r2, cy + (float) Math.sin(t) * r2, tk);
            String lab = (i / 2) + ":" + (i % 2 == 0 ? "00" : "30");
            float tw = p.measureText(lab), th = p.getTextSize();
            // відступ від кільця з урахуванням розміру підпису в цьому напрямку
            float rl = r2 + S * 0.012f + Math.abs((float) Math.cos(t)) * tw / 2 + Math.abs((float) Math.sin(t)) * th * 0.5f;
            float lx = cx + (float) Math.cos(t) * rl, ly = cy + (float) Math.sin(t) * rl;
            float m = S * 0.02f;   // не виходити за край віджета
            lx = Math.max(m + tw / 2, Math.min(W0 - m - tw / 2, lx));
            ly = Math.max(m + th * 0.5f, Math.min(H0 - m - th * 0.5f, ly));
            cv.drawText(lab, lx, ly + th * 0.36f, p);
        }
    }

    static void bulb(Context c, Canvas cv, int res, float x, float y, float size) {
        if (res == 0) return;
        Bitmap b = BitmapFactory.decodeResource(c.getResources(), res);
        if (b == null) return;
        cv.drawBitmap(b, null, new RectF(x - size / 2, y - size / 2, x + size / 2, y + size / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
    }

    static void text(Canvas cv, Paint p, String s, float x, float y, float size, int color, Typeface tf) {
        p.setTextSize(size);
        p.setColor(color);
        p.setTypeface(tf);
        cv.drawText(s, x, y, p);
    }

    /** «15:00–18:30» */
    static String range(long a, long b) { return Data.hm(a) + (b > 0 ? "–" + Data.hm(b) : ""); }

    /** «2:15» — скільки лишилось. */
    static String hm(long ms) {
        long m = Math.max(0, (ms + 59999) / 60000);
        return (m / 60) + ":" + (m % 60 < 10 ? "0" : "") + (m % 60);
    }

    /** «13,5 год» відключень у рядку графіка. */
    static String hours(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == '2') n++;
        return (n % 2 == 0 ? String.valueOf(n / 2) : (n / 2) + ",5") + " год";
    }
}
