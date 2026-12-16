package ua.krivbas.info;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    // ---- палітра застосунку ----
    int cBg, cCard, cText, cSub, cAccent, cLine, cOnAccent;
    boolean lightApp, soft;

    private int dp;
    private boolean loading = true;
    private final Handler ui = new Handler();

    // плитки
    private LinearLayout tAlert;
    private TextView tAlertBig, tAlertSub, tPowerBig, tPowerSub, tvErr, tvTomorrowLbl;
    private ImageView ivToday, ivTomorrow;
    // підсумки розділів
    private TextView sWidgets, sNotif, sPower, sAlert, sBg, sLook;
    private LinearLayout bWidgets;
    // поля
    private FrameLayout pvFull;
    private TextView colorRow;
    private LinearLayout colorBox;
    private final View[] colorSw = new View[2];

    static final int[] PALETTE = {
            0xFFFFFFFF, 0xFFD2D2D6, 0xFF8E8E93, 0xFF4A4A50, 0xFF2F3B4A, 0xFF1C1C1E,
            0xFF5CC56A, 0xFF2E7D32, 0xFFFFC83D, 0xFFF08C2B, 0xFFD9534F, 0xFFB71C1C,
            0xFF5AB4F0, 0xFF3D8BFD, 0xFF3CC3B0, 0xFF7A4B78, 0xFFC56CF0, 0xFFFF7AA8};

    /** Рядок «назва … [плашка кольору]»; натискання відкриває вибір кольору. */
    View colorLine(LinearLayout parent, final String name, final String key) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(android.view.Gravity.CENTER_VERTICAL);
        r.setPadding(0, 8 * dp, 0, 8 * dp);
        TextView t = tv(name, 15, false, cText);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View sq = new View(this);
        r.addView(sq, new LinearLayout.LayoutParams(40 * dp, 26 * dp));
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pickColor(name, key); }});
        parent.addView(r);
        return sq;
    }

    int currentColor(String key) {
        int v = Data.cfg(this).getInt(key, 0);
        if (v != 0) return v;
        int[] d = Dial.colors(this);   // колір теми за замовчуванням
        return "bar_c_on".equals(key) ? d[3] : d[4];
    }

    void updateColorRow() {
        if (colorRow == null) return;
        boolean show = !"pixel".equals(Data.theme(this));
        colorRow.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) colorBox.setVisibility(View.GONE);
        String[] keys = {"bar_c_on", "bar_c_off"};
        for (int i = 0; i < 2; i++) {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(7 * dp);
            g.setColor(currentColor(keys[i]));
            g.setStroke(Math.max(1, dp / 2), cLine);
            colorSw[i].setBackground(g);
        }
    }

    /** Діалог вибору кольору: 18 готових + повзунок відтінку. */
    void pickColor(String name, final String key) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(20 * dp, 12 * dp, 20 * dp, 4 * dp);
        android.widget.GridLayout grid = new android.widget.GridLayout(this);
        grid.setColumnCount(6);
        final android.app.AlertDialog[] dlg = new android.app.AlertDialog[1];
        int cell = 40 * dp, m = 5 * dp;
        for (final int col : PALETTE) {
            View c = new View(this);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            g.setColor(col);
            g.setStroke(Math.max(1, dp), col == currentColor(key) ? cAccent : cLine);
            c.setBackground(g);
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
            lp.width = cell; lp.height = cell; lp.setMargins(m, m, m, m);
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                setColor(key, col);
                if (dlg[0] != null) dlg[0].dismiss();
            }});
            grid.addView(c, lp);
        }
        box.addView(grid);
        box.addView(tv("Свій відтінок", 13, false, cSub));
        final SeekBar hue = new SeekBar(this);
        hue.setMax(360);
        float[] hsv = new float[3];
        Color.colorToHSV(currentColor(key), hsv);
        hue.setProgress((int) hsv[0]);
        final View prev = new View(this);
        prev.setBackgroundColor(currentColor(key));
        box.addView(hue);
        box.addView(prev, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 24 * dp));
        hue.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                if (!u) return;
                int c = Color.HSVToColor(new float[]{p, 0.7f, "bar_c_on".equals(key) ? 0.85f : 0.45f});
                prev.setBackgroundColor(c);
                setColor(key, c);
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        dlg[0] = new android.app.AlertDialog.Builder(this).setTitle("Колір «" + name + "»").setView(box)
                .setPositiveButton("Готово", null).show();
    }

    void setColor(String key, int col) {
        Data.cfg(this).edit().putInt(key, col).apply();
        updateColorRow();
        applyWidgets();
    }
    private TextView tvQuiet;

    /** Тихі години: спершу «з», потім «до». */
    void pickQuiet() {
        final String[] from = {"21:00", "22:00", "23:00", "00:00"}, fromV = {"21", "22", "23", "0"};
        final String[] to = {"06:00", "07:00", "08:00", "09:00"}, toV = {"6", "7", "8", "9"};
        new android.app.AlertDialog.Builder(this).setTitle("Тихо з").setItems(from, new android.content.DialogInterface.OnClickListener() {
            public void onClick(android.content.DialogInterface d, final int i) {
                new android.app.AlertDialog.Builder(MainActivity.this).setTitle("Тихо до").setItems(to, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d2, int j) {
                        Data.cfg(MainActivity.this).edit().putString("quiet_from", fromV[i]).putString("quiet_to", toV[j]).apply();
                        refreshSummaries();
                    }}).show();
            }}).show();
    }
    private EditText etToken;
    private Spinner spGroup, spOblast, spRaion, spRegion;
    private TextView tvAlertMode, tvBattery, tvMode;
    private Button btnBatt;
    private int lastBulb = -1;
    private String lastGroups = null, lastRegions = null;
    private List<String[]> regionItems = new ArrayList<String[]>();
    private final List<LinearLayout> bodies = new ArrayList<LinearLayout>();
    private final List<TextView> chevrons = new ArrayList<TextView>();

    /** Тема застосунку береться з теми віджетів: Стандартна / Світла / AMOLED, решта — темна. */
    static String appTheme(android.content.Context c) {
        String t = Data.theme(c);
        return "pixel".equals(t) || "light".equals(t) || "amoled".equals(t) || "soft".equals(t) ? t : "dark";
    }
    private String shownTheme = "";

    static final String[] W_THEMES = {"pixel", "soft", "dark", "light", "clear", "amoled", "navy", "graphite", "forest"};
    static final String[] W_THEME_N = {"Стандартна", "Soft", "Темна", "Світла", "Прозора", "AMOLED", "Синя", "Графіт", "Ліс"};

    @Override protected void onCreate(Bundle b) {
        String appTheme = appTheme(this);
        boolean pixelApp = "pixel".equals(appTheme);
        soft = "soft".equals(appTheme);
        lightApp = pixelApp ? !Pal.night(this) : Data.lightTheme(appTheme);
        if (pixelApp) setTheme(lightApp ? android.R.style.Theme_DeviceDefault_Light_NoActionBar : android.R.style.Theme_DeviceDefault_NoActionBar);
        else setTheme(lightApp ? android.R.style.Theme_Material_Light_NoActionBar : android.R.style.Theme_Material_NoActionBar);
        super.onCreate(b);
        palette(appTheme);
        shownTheme = appTheme;
        dp = (int) getResources().getDisplayMetrics().density;
        getWindow().setStatusBarColor(cBg);
        getWindow().setNavigationBarColor(cBg);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(cBg));   // Android 15+: малюємо під системними панелями
        if (lightApp) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        if (android.os.Build.VERSION.SDK_INT >= 30) try {   // Android 11+: світлі/темні значки системних панелей
            Object ic = getWindow().getClass().getMethod("getInsetsController").invoke(getWindow());
            int light = lightApp ? (8 | 16) : 0;   // APPEARANCE_LIGHT_STATUS_BARS | APPEARANCE_LIGHT_NAVIGATION_BARS
            ic.getClass().getMethod("setSystemBarsAppearance", int.class, int.class).invoke(ic, light, 8 | 16);
        } catch (Throwable ignored) { }
        Notif.ensureChannels(this);
        final SharedPreferences cfg = Data.cfg(this);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(cBg);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(14 * dp, 10 * dp, 14 * dp, 24 * dp);
        sv.addView(l);

        // ---------- Заголовок ----------
        LinearLayout top = row(l);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = tv("⚡ InfoLight", 22, true, cAccent);
        top.addView(title, weight());
        TextView refresh = tv("⟳", 22, true, cText);
        refresh.setPadding(12 * dp, 4 * dp, 6 * dp, 4 * dp);
        refresh.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            MonitorService.start(MainActivity.this, true); toast("Оновлюю…");
        }});
        top.addView(refresh);

        if (soft) buildSoftTop(l); else {
        // ---------- Плитки ----------
        LinearLayout r1 = row(l);
        tAlert = tile(r1); tAlert.setVisibility(View.GONE);
        tAlertBig = tv("…", 20, true, Color.WHITE); tAlert.addView(tAlertBig);
        tAlertSub = tv("", 12, false, Color.argb(220, 255, 255, 255)); tAlert.addView(tAlertSub);
        LinearLayout tp = tile(r1);
        tPowerBig = tv("…", 20, true, cText); tp.addView(tPowerBig);
        tPowerSub = tv("", 12, false, cSub); tp.addView(tPowerSub);
        // ---------- Графік ----------
        LinearLayout gc = card(l);
        gc.addView(tv("Сьогодні", 12, false, cSub));
        ivToday = bar(); gc.addView(ivToday);
        tvTomorrowLbl = tv("Завтра", 12, false, cSub);
        tvTomorrowLbl.setPadding(0, 8 * dp, 0, 0);
        gc.addView(tvTomorrowLbl);
        ivTomorrow = bar(); gc.addView(ivTomorrow);
        gc.addView(btn("📤 Поділитися графіком", new View.OnClickListener() { public void onClick(View v) { shareSchedule(); }}));
        }
        tvErr = tv("", 12, false, Color.rgb(239, 108, 0));
        tvErr.setPadding(2 * dp, 6 * dp, 2 * dp, 0);
        l.addView(tvErr);

        // ---------- Налаштування ----------
        View gap = new View(this);
        l.addView(gap, new LinearLayout.LayoutParams(1, 10 * dp));

        // 0 Віджети
        bWidgets = section(l, "🎨", "Віджети"); sWidgets = lastSummary;
        sub(bWidgets, "Тема");
        chips(bWidgets, W_THEME_N, W_THEMES, "w_theme", "pixel", new Runnable() { public void run() {
            applyWidgets();
            updateColorRow();
            if (!appTheme(MainActivity.this).equals(shownTheme)) recreate();   // застосунок — у темі віджетів
        }});
        // «Кольори смуги» — згорнуто; лише для тем, крім «Стандартна»
        colorRow = tv("Кольори смуги  ›", 15, false, cText);
        colorRow.setPadding(0, 10 * dp, 0, 10 * dp);
        bWidgets.addView(colorRow);
        colorBox = new LinearLayout(this);
        colorBox.setOrientation(LinearLayout.VERTICAL);
        colorBox.setVisibility(View.GONE);
        bWidgets.addView(colorBox);
        colorSw[0] = colorLine(colorBox, "Світло є", "bar_c_on");
        colorSw[1] = colorLine(colorBox, "Світла нема", "bar_c_off");
        TextView reset = tv("Скинути як було", 14, false, cAccent);
        reset.setPadding(0, 8 * dp, 0, 8 * dp);
        reset.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            Data.cfg(MainActivity.this).edit().remove("bar_c_on").remove("bar_c_off").apply();
            updateColorRow(); applyWidgets();
        }});
        colorBox.addView(reset);
        colorRow.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            boolean open = colorBox.getVisibility() != View.VISIBLE;
            colorBox.setVisibility(open ? View.VISIBLE : View.GONE);
            colorRow.setText(open ? "Кольори смуги  ⌄" : "Кольори смуги  ›");
        }});
        updateColorRow();
        sub(bWidgets, "Смуга графіка");
        chips(bWidgets, new String[]{"Ковзна −2…+22 год", "Доба 0–24"}, new String[]{"roll", "day"}, "bar_mode", "roll",
                new Runnable() { public void run() { applyWidgets(); }});
        sub(bWidgets, "Вигляд смуги і кола");
        chips(bWidgets, new String[]{"Сегменти", "Суцільні блоки"}, new String[]{"seg", "solid"}, "bar_style", "seg",
                new Runnable() { public void run() { Data.loadLabelMode(MainActivity.this); applyWidgets(); }});
        sub(bWidgets, "Підписи під смугою");
        chips(bWidgets, new String[]{"Час увімк./вимк.", "Кожні 3 год"}, new String[]{"switch", "hours"}, "bar_labels", "switch",
                new Runnable() { public void run() { Data.loadLabelMode(MainActivity.this); applyWidgets(); }});
        Switch durSw = sw(bWidgets, "bar_dur", "Тривалість світла/відключення на смузі", true);
        final TextView hLbl = tv("", 12, true, cAccent);
        hLbl.setPadding(0, 12 * dp, 0, 0);
        bWidgets.addView(hLbl);
        final android.widget.SeekBar sb = new android.widget.SeekBar(this);
        final int H_MIN = 10, H_MAX = 60;
        sb.setMax(H_MAX - H_MIN);
        sb.setProgress(Data.barHeight(this) - H_MIN);
        hLbl.setText("Висота смуги графіка: " + Data.barHeight(this) + " dp");
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar b, int p, boolean user) {
                hLbl.setText("Висота смуги графіка: " + (p + H_MIN) + " dp");
            }
            public void onStartTrackingTouch(android.widget.SeekBar b) { }
            public void onStopTrackingTouch(android.widget.SeekBar b) {
                Data.cfg(MainActivity.this).edit().putInt("bar_h", b.getProgress() + H_MIN).apply();
                applyWidgets();
            }
        });
        bWidgets.addView(sb);
        sub(bWidgets, "Час перемикання світла");
        chips(bWidgets, new String[]{"о 22:00", "через 1 год 15 хв"}, new String[]{"at", "left"}, "time_fmt", "at",
                new Runnable() { public void run() { applyWidgets(); }});
        sub(bWidgets, "Превʼю");
        chips(bWidgets, new String[]{"4×2", "4×1", "Коло 2×2", "Міні 1×1"}, new String[]{"full", "strip", "dial", "mini"}, "pv_kind", "full",
                new Runnable() { public void run() { renderPreviews(); }});
        pvFull = preview(bWidgets, "", -1, 160);

        // 1 Сповіщення
        LinearLayout n = section(l, "🔔", "Сповіщення"); sNotif = lastSummary;
        sw(n, "n_outage", "За 30 хв до відключення", false);
        sw(n, "n_switch", "Коли вмикають / вимикають світло", false);
        sw(n, "n_sched", "Зміна графіка", false);
        quietSw = sw(n, "quiet", "Тихі години — сповіщення без звуку", false);
        tvQuiet = tv("", 14, false, cAccent);
        tvQuiet.setPadding(0, 2 * dp, 0, 8 * dp);
        n.addView(tvQuiet);
        tvQuiet.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pickQuiet(); }});
        LinearLayout nr = row(n);
        nr.addView(btn("Звук", new View.OnClickListener() { public void onClick(View v) { openAlertChannel(); }}), weight());

        // 2 Відключення
        LinearLayout p = section(l, "💡", "Відключення"); sPower = lastSummary;
        sub(p, "Регіон");
        spRegion = new Spinner(this); p.addView(spRegion);
        fillRegions();
        spRegion.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> av, View v, int pos, long id) {
                if (loading || pos >= regionItems.size()) return;
                String cpu = regionItems.get(pos)[0];
                if (cpu.equals(Data.region(MainActivity.this))) return;
                cfg.edit().putString("region", cpu).putString("group", "").apply();
                Data.st(MainActivity.this).edit().putString("groups", "").putString("today", "").putString("tomorrow", "").apply();
                fillGroups();
                MonitorService.start(MainActivity.this, true);
            }
            public void onNothingSelected(AdapterView<?> av) { }
        });
        sub(p, "Черга");
        spGroup = new Spinner(this); p.addView(spGroup);
        fillGroups();
        spGroup.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                if (loading) return;
                String g = String.valueOf(a.getItemAtPosition(pos));
                if (g.startsWith("завантаж") || g.equals(Data.group(MainActivity.this))) return;
                cfg.edit().putString("group", g).apply();
                MonitorService.start(MainActivity.this, true);
            }
            public void onNothingSelected(AdapterView<?> a) { }
        });


        // Android 15+ (edge-to-edge): відступи під рядок стану і панель навігації
        final int pl = sv.getPaddingLeft(), pt = sv.getPaddingTop(), pr = sv.getPaddingRight(), pb = sv.getPaddingBottom();
        sv.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets in) {
                v.setPadding(pl + in.getSystemWindowInsetLeft(), pt + in.getSystemWindowInsetTop(),
                        pr + in.getSystemWindowInsetRight(), pb + in.getSystemWindowInsetBottom());
                return in;
            }
        });
        setContentView(sv);
        loading = false;
        // Android 13+: дозвіл на сповіщення
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 33);
        MonitorService.start(this, true);
        if (!ignoringBattery() && !Data.cfg(this).getBoolean("asked_batt", false)) {
            Data.cfg(this).edit().putBoolean("asked_batt", true).apply();
            askBattery();
        }
    }

    void palette(String t) {
        if ("pixel".equals(t)) {
            if (lightApp) {
                cBg = Pal.sys(this, "system_neutral1_10", Color.rgb(255, 248, 245));
                cCard = Pal.sys(this, "system_accent2_50", Color.rgb(255, 237, 229));
                cText = Pal.sys(this, "system_neutral1_900", Color.rgb(32, 26, 24));
                cSub = Pal.sys(this, "system_neutral2_600", Color.rgb(110, 95, 90));
                cAccent = Pal.sys(this, "system_accent1_600", Color.rgb(140, 75, 45));
                cLine = Pal.sys(this, "system_neutral2_200", Color.rgb(216, 194, 186));
                cOnAccent = Color.WHITE;
            } else {
                cBg = Pal.sys(this, "system_neutral1_900", Color.rgb(26, 17, 14));
                cCard = Pal.sys(this, "system_accent2_800", Color.rgb(72, 43, 30));
                cText = Pal.sys(this, "system_accent1_50", Color.rgb(255, 237, 229));
                cSub = Pal.sys(this, "system_accent2_200", Color.rgb(231, 189, 172));
                cAccent = Pal.sys(this, "system_accent1_200", Color.rgb(255, 181, 150));
                cLine = Pal.sys(this, "system_accent2_700", Color.rgb(98, 62, 47));
                cOnAccent = Pal.sys(this, "system_accent1_800", Color.rgb(90, 40, 20));
            }
            return;
        }
        if ("soft".equals(t)) {
            cBg = Soft.BG; cCard = Soft.BG; cText = Soft.FG; cSub = Soft.FG2; cAccent = Soft.ACC;
            cLine = Soft.UNK; cOnAccent = Color.WHITE;
            return;
        }
        if ("light".equals(t)) {
            cBg = Color.rgb(242, 243, 246); cCard = Color.WHITE; cText = Color.rgb(31, 33, 36);
            cSub = Color.rgb(100, 104, 110); cAccent = Color.rgb(224, 138, 0); cLine = Color.rgb(222, 224, 228);
        } else if ("amoled".equals(t)) {
            cBg = Color.BLACK; cCard = Color.rgb(16, 17, 19); cText = Color.rgb(240, 240, 240);
            cSub = Color.rgb(150, 154, 160); cAccent = Color.rgb(255, 196, 0); cLine = Color.rgb(40, 41, 45);
        } else {
            cBg = Color.rgb(18, 19, 22); cCard = Color.rgb(30, 31, 35); cText = Color.rgb(240, 240, 240);
            cSub = Color.rgb(154, 160, 166); cAccent = Color.rgb(255, 196, 0); cLine = Color.rgb(48, 49, 54);
        }
        cOnAccent = Color.rgb(30, 25, 10);
    }

    // ---------- Оновлення ----------
    private final Runnable refreshUi = new Runnable() { public void run() { render(); ui.postDelayed(this, 3000); } };
    @Override protected void onResume() { super.onResume(); ui.post(refreshUi); }
    @Override protected void onPause() { ui.removeCallbacks(refreshUi); super.onPause(); }

    void applyWidgets() { Widgets.updateAll(this); renderPreviews(); refreshSummaries(); }

    void renderPreviews() {
        if (bWidgets.getVisibility() != View.VISIBLE) return;
        String k = Data.cfg(this).getString("pv_kind", "full");
        int kind = "strip".equals(k) ? Widgets.STRIP : "dial".equals(k) ? Widgets.DIAL : "mini".equals(k) ? -1 : Widgets.FULL;
        int w = kind == Widgets.DIAL ? 170 * dp : kind == -1 ? 80 * dp : ViewGroup.LayoutParams.MATCH_PARENT;
        int h = kind == Widgets.DIAL ? 170 * dp : kind == -1 ? 80 * dp : kind == Widgets.STRIP ? 92 * dp : 160 * dp;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) pvFull.getLayoutParams();
        if (lp.width != w || lp.height != h) {
            lp.width = w; lp.height = h; pvFull.setLayoutParams(lp);
            pvFull.post(new Runnable() { public void run() { renderPreviews(); }});   // перемалювати з новим розміром
            return;
        }
        put(pvFull, kind);

    }

    void put(FrameLayout box, int kind) {
        try {
            box.removeAllViews();
            Bundle o = new Bundle();
            float d = getResources().getDisplayMetrics().density;
            o.putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, (int) (box.getWidth() > 0 ? box.getWidth() / d : 320));
            o.putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, (int) (box.getHeight() > 0 ? box.getHeight() / d : 150));
            View v = (kind == -1 ? MiniWidget.build(this, o) : Widgets.build(this, kind, o)).apply(this, box);
            box.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable t) {
            box.addView(hint("Превʼю недоступне"));
        }
    }

    void render() {
        Data.loadLabelMode(this);
        SharedPreferences st = Data.st(this);
        // Світло
        Data.Power pw = Data.power(this);
        int bulb = Data.bulbRes(this);
        tPowerBig.setText(bulb != 0 ? Data.noIcon(Data.powerShort(this)) : Data.powerShort(this));
        if (bulb != lastBulb) {
            lastBulb = bulb;
            if (bulb == 0) tPowerBig.setCompoundDrawables(null, null, null, null);
            else {
                android.graphics.drawable.Drawable dr = getResources().getDrawable(bulb);
                int sz = (int) (tPowerBig.getTextSize() * 1.15f);
                dr.setBounds(0, 0, sz, sz);
                tPowerBig.setCompoundDrawables(dr, null, null, null);
                tPowerBig.setCompoundDrawablePadding(6 * dp);
            }
        }
        String g = Data.group(this);
        tPowerSub.setText((g.length() > 0 ? "черга " + g : "черга —") + (pw.offHoursToday > 0 ? " · без світла " + MainActivity.fmtH(pw.offHoursToday) : ""));
        // Графік
        int w = Math.max(480, getResources().getDisplayMetrics().widthPixels - 56 * dp);
        ivToday.setImageBitmap(appBar(InfoWidget.currentDaySlots(this), true, w, Data.todayMask(this)));
        String tm = st.getString("tomorrow", "");
        String local = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
        boolean tmOk = local.equals(st.getString("date_today", "")) && Data.hasData(tm);
        tvTomorrowLbl.setText(tmOk ? "Завтра" : "Завтра · ще не опубліковано");
        ivTomorrow.setVisibility(tmOk ? View.VISIBLE : View.GONE);
        if (tmOk) ivTomorrow.setImageBitmap(appBar(tm, false, w, Data.tomorrowMask(this)));
        // Помилки
        StringBuilder err = new StringBuilder();
        String ae = st.getString("alert_err", ""), se = st.getString("sched_err", "");
                // помилку показуємо лише коли збереженого графіка на сьогодні нема або він старший за 6 год
        long upd = st.getLong("sched_updated", 0);
        boolean cacheOk = Data.power(this).now != '0' && System.currentTimeMillis() - upd < 6 * 3600000L;
        if (se.length() > 0 && !cacheOk) err.append("⚠ Графік: ").append(se).append('\n');
        tvErr.setText(err.toString().trim());
        tvErr.setVisibility(err.length() > 0 ? View.VISIBLE : View.GONE);

        if (!st.getString("groups", "").equals(lastGroups)) fillGroups();
        if (!st.getString("regions_list", "").equals(lastRegions)) fillRegions();
        if (soft) renderSoft(pw);
        refreshSummaries();
        renderPreviews();
    }

    void refreshSummaries() {
        SharedPreferences c = Data.cfg(this);
        sWidgets.setText(W_THEME_N[Math.max(0, idx(W_THEMES, Data.theme(this)))] );
        int on = 0;
        for (String k : new String[]{"n_outage", "n_switch", "n_sched"}) if (c.getBoolean(k, true)) on++;
        if (tvQuiet != null) tvQuiet.setText(c.getString("quiet_from", "23") + ":00–" + c.getString("quiet_to", "7") + ":00  ›");
        sNotif.setText(on + " з 3 увімкнено" + (c.getBoolean("quiet", true)
                ? " · тихо " + c.getString("quiet_from", "23") + ":00–" + c.getString("quiet_to", "7") + ":00" : ""));
        sPower.setText(Data.regionName(this) + " · " + (Data.group(this).length() > 0 ? Data.group(this) : "—"));
    }

    android.graphics.Bitmap appBar(String slots, boolean now, int w) { return appBar(slots, now, w, null); }

    android.graphics.Bitmap appBar(String slots, boolean now, int w, String mask) {
        int[] cols = Data.widgetBarColors(this) != null && !"pixel".equals(Data.theme(this)) ? Data.widgetBarColors(this) : null;
        if ("pixel".equals(appTheme(this))) {
            cols = new int[]{cAccent, cLine, Pal.sys(this, lightApp ? "system_neutral2_100" : "system_neutral2_700", cLine),
                    Color.argb(190, Color.red(cText), Color.green(cText), Color.blue(cText)),
                    Pal.sys(this, lightApp ? "system_accent3_500" : "system_accent3_200", Color.rgb(255, 202, 40))};
        }
        return Data.drawSlots(slots, Data.midnight(System.currentTimeMillis()), now, w, (int) (34 * dp), lightApp, (int) (11 * dp), cols,
                null, 0, mask);
    }

    // ---------- Поділитися графіком (картинка) ----------
    static final String[] MONTHS = {"січня", "лютого", "березня", "квітня", "травня", "червня", "липня", "серпня", "вересня", "жовтня", "листопада", "грудня"};

    static String dayName(String ymd) {
        try {
            String[] a = ymd.split("-");
            return Integer.parseInt(a[2]) + " " + MONTHS[Integer.parseInt(a[1]) - 1];
        } catch (Exception e) { return ymd; }
    }

    void shareSchedule() {
        SharedPreferences st = Data.st(this);
        String today = InfoWidget.currentDaySlots(this);
        if (!Data.hasData(today)) { toast("Графіка на сьогодні ще немає"); return; }
        String local = Data.localDate(System.currentTimeMillis());
        String tm = st.getString("tomorrow", "");
        boolean tmOk = local.equals(st.getString("date_today", "")) && Data.hasData(tm);
        String g = Data.group(this);
        String head = "Графік відключень · черга " + g;
        String region = Data.regionName(this);
        String tToday = "Сьогодні, " + dayName(local) + ": " + Data.offList(today);
        String tTm = tmOk ? "Завтра, " + dayName(st.getString("date_tomorrow", "")) + ": " + Data.offList(tm) : null;

        // картинка — у темі й з налаштуваннями смуги віджета 4×2
        Data.loadLabelMode(this);
        String theme = Data.theme(this);
        boolean pixel = "pixel".equals(theme);
        Pal.W pw = pixel ? Pal.widget(this) : null;
        boolean sft = "soft".equals(theme);
        boolean light = pixel ? pw.light : Data.lightTheme(theme);
        int fg = pixel ? pw.fg : sft ? Soft.FG : light ? Color.rgb(32, 33, 36) : Color.WHITE;
        int fg2 = pixel ? pw.fg2 : sft ? Soft.FG2 : light ? Color.argb(140, 32, 33, 36) : Color.argb(150, 255, 255, 255);
        int W = 1080, pad = 48;
        int barW = W - 2 * pad;
        float k = barW / 300f;                                   // масштаб: смуга віджета ~300 dp
        int lab = (int) (13 * k), barH = (int) (Data.barHeight(this) * k);
        android.graphics.Paint tp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        android.graphics.Bitmap big = android.graphics.Bitmap.createBitmap(W, 2400, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(big);
        int y = pad + 46;
        y = drawText(cv, tp, "⚡ " + head, pad, y, 46, true, fg, barW) + 46;
        y = drawText(cv, tp, region, pad, y, 32, false, fg2, barW) + 52;
        // стан світла з лампочкою, як у застосунку
        int bulbR = Data.bulbRes(this);
        int bx = pad;
        if (bulbR != 0) {
            android.graphics.drawable.Drawable bd = getResources().getDrawable(bulbR);
            int bs = 44;
            bd.setBounds(pad, y - bs + 6, pad + bs, y + 6);
            bd.draw(cv);
            bx = pad + bs + 10;
        }
        y = drawText(cv, tp, bulbR != 0 ? Data.noIcon(Data.powerLine(this)) : Data.powerLine(this), bx, y, 34, false, fg, barW - (bx - pad)) + 30;
        android.graphics.Bitmap main = Data.mainBar(this, barW, barH + lab + 2, light, lab);
        cv.drawBitmap(main, pad, y, null);
        y += main.getHeight() + 20;
        if (tmOk && !Data.rollingActive(this)) {
            y = drawText(cv, tp, "Завтра", pad, y + 30, 30, false, fg2, barW) + 14;
            android.graphics.Bitmap tb = Data.drawSlots(tm, Data.midnight(System.currentTimeMillis()), false, barW, (int) (12 * k), light, 0,
                    Data.widgetBarColors(this), null, 0, Data.tomorrowMask(this));
            cv.drawBitmap(tb, pad, y, null);
            y += tb.getHeight() + 20;
        }
        y = drawText(cv, tp, tToday, pad, y + 50, 32, false, fg, barW);
        if (tTm != null) y = drawText(cv, tp, tTm, pad, y + 46, 32, false, fg, barW);
        y = drawText(cv, tp, "InfoLight · оновлено " + Data.hm(st.getLong("sched_updated", System.currentTimeMillis())), pad, y + 56, 26, false, fg2, barW);
        int H = Math.min(2400, y + pad);
        // фон як у віджета
        android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(W, H, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas bc = new android.graphics.Canvas(bm);
        if (pixel) bc.drawColor(pw.bg);
        else if (sft) bc.drawColor(Soft.BG);
        else {
            bc.drawColor(light ? Color.WHITE : Color.rgb(24, 24, 28));     // підкладка під напівпрозорі теми
            android.graphics.drawable.Drawable bgd = getResources().getDrawable(Widgets.bgRes(theme));
            bgd.setBounds(0, 0, W, H);
            bgd.draw(bc);
        }
        bc.drawBitmap(big, new android.graphics.Rect(0, 0, W, H), new android.graphics.Rect(0, 0, W, H), null);

        try {
            java.io.FileOutputStream os = new java.io.FileOutputStream(ShareProvider.file(this));
            bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, os);
            os.close();
        } catch (Exception e) { toast("Не вдалося зберегти картинку"); return; }

        Uri u = ShareProvider.uri();
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("image/png");
        i.putExtra(Intent.EXTRA_STREAM, u);
        i.putExtra(Intent.EXTRA_TEXT, head + " (" + region + ")\n" + tToday + (tTm != null ? "\n" + tTm : ""));
        i.setClipData(android.content.ClipData.newRawUri("grafik", u));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(i, "Поділитися графіком"));
    }

    static int wrapCount(android.graphics.Paint p, String s, int size, int w) {
        p.setTextSize(size);
        return Math.max(1, wrap(p, s, w).size());
    }

    static java.util.List<String> wrap(android.graphics.Paint p, String s, int w) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String t = line.length() == 0 ? word : line + " " + word;
            if (p.measureText(t) > w && line.length() > 0) { out.add(line.toString()); line = new StringBuilder(word); }
            else { line = new StringBuilder(t); }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    /** Малює текст з переносами; повертає y останнього рядка. */
    static int drawText(android.graphics.Canvas cv, android.graphics.Paint p, String s, int x, int y, int size, boolean bold, int col, int w) {
        p.setTextSize(size);
        p.setColor(col);
        p.setTextAlign(android.graphics.Paint.Align.LEFT);
        p.setTypeface(Typeface.create("sans-serif" + (bold ? "-medium" : ""), Typeface.NORMAL));
        java.util.List<String> ls = wrap(p, s, w);
        for (int i = 0; i < ls.size(); i++) {
            cv.drawText(ls.get(i), x, y, p);
            if (i < ls.size() - 1) y += (int) (size * 1.3f);
        }
        return y;
    }

    static int idx(String[] a, String v) { for (int i = 0; i < a.length; i++) if (a[i].equals(v)) return i; return -1; }

    // ---------- Списки ----------
    ArrayAdapter<String> adapter(List<String> items) {
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return ad;
    }

    void fillRegions() {
        lastRegions = Data.st(this).getString("regions_list", "");
        regionItems = Data.regionsList(this);
        List<String> names = new ArrayList<String>();
        int sel = 0;
        for (int i = 0; i < regionItems.size(); i++) {
            names.add(regionItems.get(i)[1]);
            if (regionItems.get(i)[0].equals(Data.region(this))) sel = i;
        }
        boolean was = loading; loading = true;
        spRegion.setAdapter(adapter(names));
        spRegion.setSelection(sel);
        loading = was;
    }

    void fillGroups() {
        List<String> groups = new ArrayList<String>();
        String g = Data.st(this).getString("groups", "");
        lastGroups = g;
        if (g.length() > 0) for (String s : g.split(",\\s*")) groups.add(s.trim());
        String cur = Data.group(this);
        if (groups.isEmpty()) groups.add(cur.length() > 0 ? cur : "завантаження…");
        if (cur.length() > 0 && !groups.contains(cur)) groups.add(0, cur);
        boolean was = loading; loading = true;
        spGroup.setAdapter(adapter(groups));
        spGroup.setSelection(Math.max(0, groups.indexOf(cur)));
        loading = was;
    }

    void fillRaions(String oblast) {
        List<String> rs = new ArrayList<String>();
        rs.add("Уся область");
        String[] r = Regions.oblast(oblast);
        if (r != null) for (int i = 2; i + 1 < r.length; i += 2) rs.add(r[i]);
        boolean was = loading; loading = true;
        spRaion.setAdapter(adapter(rs));
        int i = rs.indexOf(Data.aRaion(this));
        spRaion.setSelection(i < 0 ? 0 : i);
        loading = was;
    }

    void alertChanged() {
        Data.st(this).edit().putString("alert", "?").putLong("alert_since", 0).putString("alert_err", "").apply();
        MonitorService.start(this, true);
        Widgets.updateAll(this);
        refreshSummaries();
    }

    // ---------- Дії ----------
    boolean ignoringBattery() {
        return ((PowerManager) getSystemService(POWER_SERVICE)).isIgnoringBatteryOptimizations(getPackageName());
    }

    void askBattery() {
        if (ignoringBattery()) { toast("Вже дозволено"); return; }
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
        } catch (Throwable t) {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    void openAlertChannel() {
        try {
            Intent i = new Intent("android.settings.CHANNEL_NOTIFICATION_SETTINGS");
            i.putExtra("android.provider.extra.APP_PACKAGE", getPackageName());
            i.putExtra("android.provider.extra.CHANNEL_ID", Notif.CH_POWER);
            startActivity(i);
        } catch (Throwable t) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        }
    }

    void open(String url) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    static String fmtH(double h) { return (h == Math.floor(h) ? String.valueOf((int) h) : String.valueOf(h)) + " год"; }

    // ---------- Побудова інтерфейсу ----------
    private TextView lastSummary;

    GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * dp);
        return g;
    }

    LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(14 * dp, 12 * dp, 14 * dp, 12 * dp);
        c.setBackground(round(cCard, 18));
        softBg(c, false, 22);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 8 * dp;
        parent.addView(c, lp);
        return c;
    }

    LinearLayout tile(LinearLayout rowL) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(14 * dp, 12 * dp, 12 * dp, 12 * dp);
        t.setBackground(round(cCard, 18));
        softBg(t, false, 22);
        t.setMinimumHeight(74 * dp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp.setMargins(rowL.getChildCount() == 0 ? 0 : 4 * dp, 8 * dp, rowL.getChildCount() == 0 ? 4 * dp : 0, 0);
        rowL.addView(t, lp);
        return t;
    }

    /** Розділ-акордеон: заголовок з підсумком, тіло ховається. */
    LinearLayout section(LinearLayout parent, String icon, String title) {
        final LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(cCard, 16));
        softBg(c, false, 20);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 6 * dp;
        parent.addView(c, lp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(14 * dp, 12 * dp, 12 * dp, 12 * dp);
        TextView ic = tv(icon, 18, false, cText);
        ic.setPadding(0, 0, 12 * dp, 0);
        head.addView(ic);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(tv(title, 15, true, cText));
        lastSummary = tv("", 12, false, cSub);
        lastSummary.setSingleLine(true);
        txt.addView(lastSummary);
        head.addView(txt, weight());
        final TextView chev = tv("›", 22, false, cSub);
        head.addView(chev);
        c.addView(head);

        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(14 * dp, 0, 14 * dp, 14 * dp);
        body.setVisibility(View.GONE);
        c.addView(body);
        bodies.add(body);
        chevrons.add(chev);
        final int index = bodies.size() - 1;
        head.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (body.getVisibility() == View.VISIBLE) { body.setVisibility(View.GONE); chev.setRotation(0); }
            else openOnly(index);
        }});
        return body;
    }

    void openOnly(int index) {
        for (int i = 0; i < bodies.size(); i++) {
            boolean o = i == index;
            bodies.get(i).setVisibility(o ? View.VISIBLE : View.GONE);
            chevrons.get(i).setRotation(o ? 90 : 0);
        }
        if (bodies.get(index) == bWidgets) ui.post(new Runnable() { public void run() { renderPreviews(); }});
    }

    void sub(LinearLayout l, String s) {
        TextView t = tv(s, 12, true, cAccent);
        t.setPadding(0, 12 * dp, 0, 4 * dp);
        l.addView(t);
    }

    TextView hint(String s) {
        TextView t = tv(s, 12, false, cSub);
        t.setPadding(0, 4 * dp, 0, 2 * dp);
        return t;
    }

    /** Ряд «чипів» для вибору одного значення. */
    void chips(LinearLayout l, String[] names, final String[] values, final String key, String def, final Runnable onChange) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(r);
        l.addView(hs);
        final String cur = Data.cfg(this).getString(key, def);
        for (int i = 0; i < names.length; i++) {
            final TextView c = tv(names[i], 13, false, cText);
            c.setPadding(14 * dp, 7 * dp, 14 * dp, 7 * dp);
            c.setTag(values[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = 6 * dp;
            r.addView(c, lp);
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                Data.cfg(MainActivity.this).edit().putString(key, (String) v.getTag()).apply();
                styleChips(r, (String) v.getTag());
                onChange.run();
            }});
        }
        styleChips(r, cur);
    }

    void styleChips(LinearLayout r, String sel) {
        for (int i = 0; i < r.getChildCount(); i++) {
            TextView c = (TextView) r.getChildAt(i);
            boolean on = sel.equals(c.getTag());
            GradientDrawable g = round(on ? cAccent : cCard, 16);
            if (!on) g.setStroke(dp, cLine);
            if (soft) {
                if (c.getTag(R.id.root) == null) { c.setTag(R.id.root, 1); c.setPadding(c.getPaddingLeft() + 4 * dp, c.getPaddingTop() + 4 * dp, c.getPaddingRight() + 4 * dp, c.getPaddingBottom() + 4 * dp); }
                c.setBackground(on ? new android.graphics.drawable.InsetDrawable(round(cAccent, 16), 4 * dp) : new Soft.Bg(false, false, 16 * dp, 4 * dp, Soft.BG));
            } else
            c.setBackground(g);
            c.setTextColor(on ? cOnAccent : cText);
        }
    }

    Switch sw(LinearLayout l, final String key, String title, final boolean widget) {
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextSize(14);
        s.setTextColor(cText);
        s.setPadding(0, 6 * dp, 0, 6 * dp);
        s.setChecked(Data.cfg(this).getBoolean(key, true));
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) {
                Data.cfg(MainActivity.this).edit().putBoolean(key, on).apply();
                Data.loadLabelMode(MainActivity.this);
                if (widget) applyWidgets(); else refreshSummaries();
                if (key.startsWith("n_")) MonitorService.start(MainActivity.this, true);
            }
        });
        l.addView(s);
        return s;
    }

    FrameLayout preview(LinearLayout l, String label, int wDp, int hDp) {
        TextView t = tv(label, 11, false, cSub);
        t.setPadding(0, 6 * dp, 0, 2 * dp);
        l.addView(t);
        FrameLayout wall = new FrameLayout(this);
        wall.setBackground(round(lightApp ? Color.rgb(120, 150, 185) : Color.rgb(44, 62, 84), 14));
        wall.setPadding(8 * dp, 8 * dp, 8 * dp, 8 * dp);
        FrameLayout box = new FrameLayout(this);
        wall.addView(box, new FrameLayout.LayoutParams(wDp < 0 ? ViewGroup.LayoutParams.MATCH_PARENT : wDp * dp, hDp * dp, Gravity.CENTER));
        l.addView(wall);
        return box;
    }

    LinearLayout row(LinearLayout l) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        l.addView(r);
        return r;
    }

    LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(2 * dp, 6 * dp, 2 * dp, 0);
        return lp;
    }

    TextView tv(String s, int sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    Button btn(String s, View.OnClickListener cl) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(cText);
        b.setBackground(round(lightApp ? Color.rgb(232, 234, 238) : Color.rgb(44, 45, 50), 12));
        if (soft) b.setBackground(new Soft.Bg(false, false, 16 * dp, 6 * dp, Soft.BG));
        b.setOnClickListener(cl);
        b.setMinHeight(44 * dp);
        b.setMinimumHeight(44 * dp);
        b.setPadding(12 * dp, 8 * dp, 12 * dp, 8 * dp);   // висота під текст — і з великим шрифтом системи
        if (soft) { b.setPadding(18 * dp, 14 * dp, 18 * dp, 14 * dp); b.setMinHeight(56 * dp); b.setMinimumHeight(56 * dp); }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 6 * dp;
        b.setLayoutParams(lp);
        return b;
    }

    EditText field(String hint, String val) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(val);
        e.setTextSize(14);
        e.setTextColor(cText);
        e.setHintTextColor(cSub);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        return e;
    }

    ImageView bar() {
        ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        iv.setPadding(0, 4 * dp, 0, 0);
        return iv;
    }

    // ---------- Тема «Soft» ----------
    private Switch quietSw;
    private TextView tvDate, tvTime, tvBadge, tvPct, tvRingCap;
    private ImageView ivDial, ivCapsule, ivToggle, ivRing;
    private String dialKey = "";

    /** Опуклий (або вдавлений) фон із полем під тінь — лише в темі «Soft». */
    void softBg(View v, boolean inset, int radiusDp) {
        if (!soft) return;
        int m = 7 * dp;
        v.setBackground(new Soft.Bg(inset, false, radiusDp * dp, m, Soft.BG));
        v.setPadding(v.getPaddingLeft() + m, v.getPaddingTop() + m, v.getPaddingRight() + m, v.getPaddingBottom() + m);
    }

    TextView roundBtn(String s, View.OnClickListener cl) {
        TextView t = tv(s, 13, true, cText);
        t.setGravity(Gravity.CENTER);
        t.setBackground(new Soft.Bg(false, true, 0, 5 * dp, Soft.BG));
        t.setOnClickListener(cl);
        return t;
    }

    void buildSoftTop(LinearLayout l) {
        // дата, час, черга, поділитися + «зараз»
        LinearLayout hc = card(l);
        LinearLayout hr = new LinearLayout(this);
        hr.setOrientation(LinearLayout.HORIZONTAL);
        hc.addView(hr);
        LinearLayout dt = new LinearLayout(this);
        dt.setOrientation(LinearLayout.VERTICAL);
        tvDate = tv("", 30, true, cText); tvDate.setIncludeFontPadding(false);
        tvTime = tv("", 30, true, cText); tvTime.setIncludeFontPadding(false);
        dt.addView(tvDate); dt.addView(tvTime);
        hr.addView(dt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView grp = roundBtn(Data.group(this).length() > 0 ? Data.group(this) : "—", new View.OnClickListener() { public void onClick(View v) { openOnly(2); }});
        hr.addView(grp, new LinearLayout.LayoutParams(48 * dp, 48 * dp));
        TextView sh = roundBtn("📤", new View.OnClickListener() { public void onClick(View v) { shareSchedule(); }});
        hr.addView(sh, new LinearLayout.LayoutParams(48 * dp, 48 * dp));

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(10 * dp, 4 * dp, 4 * dp, 4 * dp);
        softBg(pill, true, 26);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = 8 * dp;
        hc.addView(pill, plp);
        LinearLayout pt = new LinearLayout(this);
        pt.setOrientation(LinearLayout.VERTICAL);
        tPowerSub = tv("", 11, false, cSub);
        pt.addView(tPowerSub);
        LinearLayout st = new LinearLayout(this);
        st.setOrientation(LinearLayout.HORIZONTAL);
        st.setGravity(Gravity.CENTER_VERTICAL);
        tPowerBig = tv("…", 18, true, cText);
        st.addView(tPowerBig);
        tvBadge = tv("", 11, true, Soft.ACC);
        tvBadge.setPadding(7 * dp, 2 * dp, 7 * dp, 2 * dp);
        tvBadge.setBackground(round(Color.rgb(243, 220, 207), 8));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = 8 * dp;
        st.addView(tvBadge, blp);
        pt.addView(st);
        pill.addView(pt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pill.addView(roundBtn("🔔", new View.OnClickListener() { public void onClick(View v) { openOnly(1); }}),
                new LinearLayout.LayoutParams(48 * dp, 48 * dp));

        // коло
        ivDial = new ImageView(this);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(250 * dp, 250 * dp);
        dlp.gravity = Gravity.CENTER_HORIZONTAL;
        dlp.topMargin = 10 * dp;
        l.addView(ivDial, dlp);

        // смуга у вдавленій картці
        LinearLayout gc = new LinearLayout(this);
        gc.setOrientation(LinearLayout.VERTICAL);
        gc.setPadding(10 * dp, 6 * dp, 10 * dp, 8 * dp);
        softBg(gc, true, 18);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = 8 * dp;
        l.addView(gc, glp);
        gc.addView(tv("Сьогодні", 12, false, cSub));
        ivToday = bar(); gc.addView(ivToday);
        tvTomorrowLbl = tv("Завтра", 12, false, cSub);
        tvTomorrowLbl.setPadding(0, 8 * dp, 0, 0);
        gc.addView(tvTomorrowLbl);
        ivTomorrow = bar(); gc.addView(ivTomorrow);

        // відсоток | тихі години + відлік
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        l.addView(r);
        LinearLayout pc = tile(r);
        pc.setGravity(Gravity.CENTER_HORIZONTAL);
        tvPct = tv("—", 22, true, cText);
        pc.addView(tvPct);
        TextView pcap = tv("зі світлом сьогодні", 11, false, cSub);
        pcap.setGravity(Gravity.CENTER);
        pc.addView(pcap);
        ivCapsule = new ImageView(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(48 * dp, 96 * dp);
        clp.topMargin = 8 * dp;
        pc.addView(ivCapsule, clp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colp.leftMargin = 4 * dp;
        r.addView(col, colp);
        LinearLayout qc = card(col);
        qc.addView(tv("Тихі години", 13, true, cText));
        tvQuietCap = tv("", 11, false, cSub);
        qc.addView(tvQuietCap);
        ivToggle = new ImageView(this);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(64 * dp, 32 * dp);
        tlp.topMargin = 6 * dp;
        qc.addView(ivToggle, tlp);
        qc.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            boolean q = !Data.cfg(MainActivity.this).getBoolean("quiet", true);
            Data.cfg(MainActivity.this).edit().putBoolean("quiet", q).apply();
            if (quietSw != null) quietSw.setChecked(q);
            render();
        }});
        LinearLayout rc = card(col);
        rc.setOrientation(LinearLayout.HORIZONTAL);
        rc.setGravity(Gravity.CENTER_VERTICAL);
        ivRing = new ImageView(this);
        rc.addView(ivRing, new LinearLayout.LayoutParams(56 * dp, 56 * dp));
        tvRingCap = tv("", 11, false, cSub);
        tvRingCap.setPadding(8 * dp, 0, 0, 0);
        rc.addView(tvRingCap);

        // для спільного коду render()
        tAlert = new LinearLayout(this);
        tAlertBig = tv("", 1, false, cText); tAlertSub = tv("", 1, false, cText);
    }
    private TextView tvQuietCap;

    void renderSoft(Data.Power pw) {
        long now = System.currentTimeMillis();
        tvDate.setText(new java.text.SimpleDateFormat("dd.MM", java.util.Locale.US).format(now));
        tvTime.setText(Data.hm(now));
        tPowerBig.setText(pw.now == '1' ? "Світло є" : pw.now == '2' ? "Світла нема" : "Немає графіка");
        String g = Data.group(this);
        tPowerSub.setText("Зараз" + (g.length() > 0 ? " · черга " + g : ""));
        String badge = pw.now == '0' ? "" : pw.nextChangeAt > 0 ? "до " + Data.hm(pw.nextChangeAt) : pw.now == '1' ? "без відключень" : "до кінця доби";
        tvBadge.setText(badge);
        tvBadge.setVisibility(badge.length() > 0 ? View.VISIBLE : View.GONE);

        String today = InfoWidget.currentDaySlots(this);
        int px = 250 * dp;
        String key = Data.hm(now) + today + Data.tomorrowSlots(this) + Data.cfg(this).getAll().hashCode();
        if (!key.equals(dialKey)) { dialKey = key; ivDial.setImageBitmap(Dial.render(this, px, px)); }

        int on = 0, known = 0;
        for (int i = 0; i < today.length(); i++) { char ch = today.charAt(i); if (ch == '1') on++; if (ch == '1' || ch == '2') known++; }
        float frac = known > 0 ? on / (float) known : 0f;
        tvPct.setText(known > 0 ? Math.round(frac * 100) + "%" : "—");
        ivCapsule.setImageBitmap(capsule(48 * dp, 96 * dp, frac));

        boolean q = Data.cfg(this).getBoolean("quiet", true);
        tvQuietCap.setText(Data.cfg(this).getString("quiet_from", "23") + ":00–" + Data.cfg(this).getString("quiet_to", "7") + ":00");
        ivToggle.setImageBitmap(toggle(64 * dp, 32 * dp, q));

        int ringPx = 56 * dp;
        android.graphics.Bitmap rb = android.graphics.Bitmap.createBitmap(ringPx, ringPx, android.graphics.Bitmap.Config.ARGB_8888);
        int arc = pw.now == '2' ? Soft.OFF : Soft.ACC;
        String big = pw.nextChangeAt > 0 ? Dial.hm(pw.nextChangeAt - now) : "—";
        Soft.countdownRing(new android.graphics.Canvas(rb), ringPx / 2f, ringPx / 2f, ringPx * 0.4f, ringPx * 0.09f,
                pw.now == '0' ? 0f : Soft.leftFrac(this, pw), arc, big, null, ringPx * 0.22f);
        ivRing.setImageBitmap(rb);
        tvRingCap.setText(pw.nextChangeAt <= 0 ? "змін\nнемає" : pw.now == '2' ? "до\nувімкнення" : "до\nвимкнення");
    }

    android.graphics.Bitmap capsule(int w, int h, float frac) {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(b);
        android.graphics.RectF r = new android.graphics.RectF(2 * dp, 2 * dp, w - 2 * dp, h - 2 * dp);
        Soft.inset(cv, Soft.rr(r, r.width() / 2), 3 * dp, 1.5f * dp, Soft.WELL);
        float in = 5 * dp;
        android.graphics.RectF f = new android.graphics.RectF(r.left + in, r.bottom - in - (r.height() - 2 * in) * frac, r.right - in, r.bottom - in);
        if (frac > 0.02f) {
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            p.setColor(Soft.ON);
            float rad = Math.min(f.width() / 2, f.height() / 2);
            cv.drawRoundRect(f, rad, rad, p);
        }
        return b;
    }

    android.graphics.Bitmap toggle(int w, int h, boolean on) {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(b);
        android.graphics.RectF r = new android.graphics.RectF(1 * dp, 1 * dp, w - 1 * dp, h - 1 * dp);
        Soft.inset(cv, Soft.rr(r, r.height() / 2), 2.5f * dp, 1.2f * dp, Soft.WELL);
        float k = r.height() - 8 * dp;
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        if (on) {
            p.setColor(Soft.ACC);
            cv.drawRoundRect(new android.graphics.RectF(r.left + 4 * dp, r.top + 4 * dp, r.right - 4 * dp, r.bottom - 4 * dp), k / 2, k / 2, p);
        }
        float cx = on ? r.right - 4 * dp - k / 2 : r.left + 4 * dp + k / 2;
        android.graphics.Path knob = new android.graphics.Path();
        knob.addCircle(cx, r.centerY(), k / 2, android.graphics.Path.Direction.CW);
        Soft.raised(cv, knob, 2 * dp, 1 * dp, Soft.BG);
        return b;
    }
}
