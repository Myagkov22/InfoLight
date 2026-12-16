package ua.krivbas.info;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/** Тема «Soft» (з 7.9): мʼякі опуклі/вдавлені поверхні на світло-сірому, помаранчевий акцент. */
public final class Soft {
    private Soft() {}

    public static final int BG = Color.rgb(228, 231, 229);
    public static final int WELL = Color.rgb(222, 225, 223);
    public static final int HI = Color.WHITE;
    public static final int LO = Color.rgb(184, 190, 186);
    public static final int FG = Color.rgb(31, 35, 33);
    public static final int FG2 = Color.rgb(124, 131, 127);
    public static final int ON = Color.rgb(255, 138, 82);
    public static final int ACC = Color.rgb(255, 122, 61);
    public static final int OFF = Color.rgb(58, 63, 61);
    public static final int UNK = Color.rgb(205, 210, 207);
    public static final int TRACK = Color.rgb(211, 215, 212);

    public static boolean on(Context c) { return "soft".equals(Data.theme(c)); }

    /** Кольори смуги: {світло є, нема, невідомо, підписи, «зараз»}. */
    public static int[] barColors() { return new int[]{ON, OFF, UNK, Color.argb(200, 31, 35, 33), FG}; }

    /** Опукла фігура: темна тінь справа-знизу, світла зліва-згори. */
    public static void raised(Canvas cv, Path shape, float blur, float d, int fill) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(fill);
        p.setShadowLayer(blur, d, d, LO);
        cv.drawPath(shape, p);
        p.setShadowLayer(blur, -d, -d, HI);
        cv.drawPath(shape, p);
        p.clearShadowLayer();
        cv.drawPath(shape, p);
    }

    /** Вдавлена фігура: внутрішні тіні. */
    public static void inset(Canvas cv, Path shape, float blur, float d, int fill) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(fill);
        cv.drawPath(shape, p);
        RectF b = new RectF();
        shape.computeBounds(b, true);
        Path ring = new Path();
        ring.setFillType(Path.FillType.EVEN_ODD);
        ring.addRect(b.left - blur * 4, b.top - blur * 4, b.right + blur * 4, b.bottom + blur * 4, Path.Direction.CW);
        ring.addPath(shape);
        cv.save();
        cv.clipPath(shape);
        p.setColor(LO);
        p.setShadowLayer(blur, d, d, LO);
        cv.drawPath(ring, p);
        p.setColor(HI);
        p.setShadowLayer(blur, -d, -d, HI);
        cv.drawPath(ring, p);
        cv.restore();
    }

    static Path rr(RectF r, float rad) { Path p = new Path(); p.addRoundRect(r, rad, rad, Path.Direction.CW); return p; }

    /** Фон віджета: опукла картка з місцем під тінь. */
    public static Bitmap card(Context c, int w, int h, float radius) {
        float d = c.getResources().getDisplayMetrics().density;
        w = Math.max(8, Math.min(1400, w));
        h = Math.max(8, Math.min(1400, h));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        float m = 4 * d;
        RectF r = new RectF(m, m, w - m, h - m);
        raised(new Canvas(b), rr(r, Math.min(radius, Math.min(r.width(), r.height()) / 2)), 3.5f * d, 1.8f * d, BG);
        return b;
    }

    /** Смуга у вдавленому жолобі (той самий розмір картинки). */
    public static Bitmap well(Context c, Bitmap bar) {
        if (bar == null) return null;
        float d = c.getResources().getDisplayMetrics().density;
        int w = bar.getWidth(), h = bar.getHeight();
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        inset(cv, rr(new RectF(0, 0, w, h), Math.min(12 * d, h / 2f)), 3 * d, 1.6f * d, WELL);
        float pad = 6 * d;
        float s = (w - 2 * pad) / (float) w;
        float bh = h * s;
        RectF dst = new RectF(pad, (h - bh) / 2f, w - pad, (h + bh) / 2f);
        cv.drawBitmap(bar, null, dst, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        return out;
    }

    /** Кільце відліку: доріжка + дуга, що лишилась; текст у центрі. */
    public static void countdownRing(Canvas cv, float cx, float cy, float r, float sw, float frac, int arc,
                                     String big, String small, float bigSize) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(sw);
        p.setColor(TRACK);
        cv.drawCircle(cx, cy, r, p);
        if (frac > 0) {
            p.setColor(arc);
            p.setStrokeCap(Paint.Cap.ROUND);
            cv.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), -90, 360f * Math.min(1f, frac), false, p);
        }
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setColor(FG);
        tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        float bs = bigSize;
        tp.setTextSize(bs);
        while (tp.measureText(big) > r * 1.6f && bs > 6) { bs -= 1; tp.setTextSize(bs); }
        boolean two = small != null && small.length() > 0;
        cv.drawText(big, cx, cy + bs * (two ? 0.2f : 0.36f), tp);
        if (two) {
            tp.setTypeface(Typeface.DEFAULT);
            tp.setColor(FG2);
            float ss = bigSize * 0.48f;
            tp.setTextSize(ss);
            while (tp.measureText(small) > r * 1.5f && ss > 5) { ss -= 0.5f; tp.setTextSize(ss); }
            cv.drawText(small, cx, cy + bs * 0.2f + ss * 1.35f, tp);
        }
    }

    /** Яка частка поточного стану (світло є / нема) ще лишилась. */
    public static float leftFrac(Context c, Data.Power pw) {
        if (pw.nextChangeAt <= 0) return 1f;
        long now = System.currentTimeMillis();
        long start = pw.curOffStart;
        if (start <= 0) {
            String s = InfoWidget.currentDaySlots(c);
            long day0 = Data.midnight(now);
            if (s.length() == 48) {
                int k = (int) ((now - day0) / 1800000L);
                char ch = s.charAt(Math.min(47, k));
                while (k > 0 && s.charAt(k - 1) == ch) k--;
                start = day0 + k * 1800000L;
            } else start = day0;
        }
        long tot = pw.nextChangeAt - start;
        if (tot <= 0) return 1f;
        return Math.max(0f, Math.min(1f, (pw.nextChangeAt - now) / (float) tot));
    }

    /** Фон для елементів застосунку: опукла або вдавлена фігура з полем під тінь. */
    public static final class Bg extends Drawable {
        final boolean in, oval; final float rad, m; final int fill;
        Bitmap cache; int cw, ch;
        public Bg(boolean inset, boolean oval, float radiusPx, float marginPx, int fill) {
            this.in = inset; this.oval = oval; this.rad = radiusPx; this.m = marginPx; this.fill = fill;
        }
        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            if (cache == null || cw != b.width() || ch != b.height()) {
                cw = b.width(); ch = b.height();
                cache = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(cache);
                RectF r = new RectF(m, m, cw - m, ch - m);
                Path p = new Path();
                if (oval) p.addOval(r, Path.Direction.CW);
                else p.addRoundRect(r, Math.min(rad, r.height() / 2), Math.min(rad, r.height() / 2), Path.Direction.CW);
                float blur = Math.max(2f, m * 0.8f), d = Math.max(1f, m * 0.4f);
                if (in) inset(cv, p, blur * 0.8f, d * 0.9f, WELL); else raised(cv, p, blur, d, fill);
            }
            canvas.drawBitmap(cache, b.left, b.top, null);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
