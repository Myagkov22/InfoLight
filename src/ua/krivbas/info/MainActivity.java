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
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    // ---- палітра застосунку ----
    int cBg, cCard, cText, cSub, cAccent, cLine, cOnAccent;
    boolean lightApp;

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
    private FrameLayout pvFull, pvStrip, pvDial;
    private EditText etToken;
    private Spinner spGroup, spOblast, spRaion, spRegion;
    private TextView tvAlertMode, tvBattery, tvMode;
    private Button btnBatt;
    private int lastBulb = -1;
    private String lastGroups = null, lastRegions = null;
    private List<String[]> regionItems = new ArrayList<String[]>();
    private final List<LinearLayout> bodies = new ArrayList<LinearLayout>();
    private final List<TextView> chevrons = new ArrayList<TextView>();

    static final String[] W_THEMES = {"pixel", "dark", "light", "clear", "amoled", "navy", "graphite", "forest"};
    static final String[] W_THEME_N = {"Pixel", "Темна", "Світла", "Прозора", "AMOLED", "Синя", "Графіт", "Ліс"};

    @Override protected void onCreate(Bundle b) {
        String appTheme = Data.cfg(this).getString("app_theme", "pixel");
        boolean pixelApp = "pixel".equals(appTheme);
        lightApp = pixelApp ? !Pal.night(this) : "light".equals(appTheme);
        if (pixelApp) setTheme(lightApp ? android.R.style.Theme_DeviceDefault_Light_NoActionBar : android.R.style.Theme_DeviceDefault_NoActionBar);
        else setTheme(lightApp ? android.R.style.Theme_Material_Light_NoActionBar : android.R.style.Theme_Material_NoActionBar);
        super.onCreate(b);
        palette(appTheme);
        dp = (int) getResources().getDisplayMetrics().density;
        getWindow().setStatusBarColor(cBg);
        getWindow().setNavigationBarColor(cBg);
        if (lightApp) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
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

        // ---------- Плитки ----------
        LinearLayout r1 = row(l);
        tAlert = tile(r1);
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
        tvErr = tv("", 12, false, Color.rgb(239, 108, 0));
        tvErr.setPadding(2 * dp, 6 * dp, 2 * dp, 0);
        l.addView(tvErr);

        // ---------- Налаштування ----------
        TextView st = tv("Налаштування", 13, true, cSub);
        st.setPadding(4 * dp, 16 * dp, 0, 4 * dp);
        l.addView(st);

        // 0 Віджети
        bWidgets = section(l, "🎨", "Віджети"); sWidgets = lastSummary;
        bWidgets.addView(hint("Додати: довге натискання на екрані → Віджети → InfoLight"));
        sub(bWidgets, "Тема");
        chips(bWidgets, W_THEME_N, W_THEMES, "w_theme", "pixel", new Runnable() { public void run() { applyWidgets(); }});
        sub(bWidgets, "Смуга графіка");
        chips(bWidgets, new String[]{"Ковзна −2…+22 год", "Доба 0–24"}, new String[]{"roll", "day"}, "bar_mode", "roll",
                new Runnable() { public void run() { applyWidgets(); }});
        bWidgets.addView(hint("Ковзна: щойно зʼявляється графік на завтра, смуга зсувається — 2 год до зараз і 22 год уперед."));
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
        bWidgets.addView(hint("Для обох віджетів. Якщо місця менше — смуга займе стільки, скільки вміщується."));
        sub(bWidgets, "Час перемикання світла");
        chips(bWidgets, new String[]{"о 22:00", "через 1 год 15 хв"}, new String[]{"at", "left"}, "time_fmt", "at",
                new Runnable() { public void run() { applyWidgets(); }});
        sub(bWidgets, "Показувати");
        sw(bWidgets, "show_alert", "Тривога", true);
        sw(bWidgets, "show_power", "Світло", true);
        sw(bWidgets, "show_bar", "Смуга графіка", true);
        sw(bWidgets, "show_tomorrow", "Окрема смуга «завтра» (4×2, режим «Доба»)", true);
        sw(bWidgets, "show_updated", "Час оновлення", true);
        sub(bWidgets, "Превʼю");
        pvFull = preview(bWidgets, "Повний 4×2", -1, 160);
        pvStrip = preview(bWidgets, "Смуга 4×1", -1, 62);
        sub(bWidgets, "Коло 2×2 — стиль");
        chips(bWidgets, new String[]{"A · Доба", "B · Перемикання", "C · Сьогодні+завтра", "D · Стрілка"},
                new String[]{"A", "B", "C", "D"}, "dial_style", "A", new Runnable() { public void run() { applyWidgets(); }});
        chips(bWidgets, new String[]{"Сегменти", "Суцільні дуги"}, new String[]{"seg", "solid"}, "dial_arcs", "seg",
                new Runnable() { public void run() { applyWidgets(); }});
        pvDial = preview(bWidgets, "Коло 2×2", 170, 170);

        // 1 Сповіщення
        LinearLayout n = section(l, "🔔", "Сповіщення"); sNotif = lastSummary;
        sw(n, "n_alert", "Тривога і відбій", false);
        sw(n, "n_outage", "За 30 хв до відключення", false);
        sw(n, "n_switch", "Коли вмикають / вимикають світло", false);
        sw(n, "n_sched", "Зміна графіка", false);
        LinearLayout nr = row(n);
        nr.addView(btn("Звук тривоги", new View.OnClickListener() { public void onClick(View v) { openAlertChannel(); }}), weight());
        nr.addView(btn("Тест", new View.OnClickListener() { public void onClick(View v) {
            Notif.show(MainActivity.this, 99, Notif.CH_ALERT, "🚨 Тест", "Сповіщення працюють.", true);
        }}), weight());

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

        // 3 Тривога
        LinearLayout a = section(l, "🚨", "Тривога"); sAlert = lastSummary;
        sub(a, "Область");
        spOblast = new Spinner(this);
        List<String> obl = new ArrayList<String>();
        for (String[] r : Regions.ALL) obl.add(r[0]);
        spOblast.setAdapter(adapter(obl));
        spOblast.setSelection(Math.max(0, obl.indexOf(Data.aOblast(this))));
        a.addView(spOblast);
        sub(a, "Район");
        spRaion = new Spinner(this); a.addView(spRaion);
        fillRaions(Data.aOblast(this));
        spOblast.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> av, View v, int pos, long id) {
                if (loading) return;
                String o = String.valueOf(av.getItemAtPosition(pos));
                if (o.equals(Data.aOblast(MainActivity.this))) return;
                cfg.edit().putString("alert_oblast", o).putString("alert_raion", "").apply();
                fillRaions(o);
                alertChanged();
            }
            public void onNothingSelected(AdapterView<?> av) { }
        });
        spRaion.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> av, View v, int pos, long id) {
                if (loading) return;
                String r = pos == 0 ? "" : String.valueOf(av.getItemAtPosition(pos));
                if (r.equals(Data.aRaion(MainActivity.this))) return;
                cfg.edit().putString("alert_raion", r).apply();
                alertChanged();
            }
            public void onNothingSelected(AdapterView<?> av) { }
        });
        tvAlertMode = hint(""); a.addView(tvAlertMode);
        sub(a, "Токен alerts.in.ua (для району)");
        etToken = field("вставте токен", cfg.getString("token", "")); a.addView(etToken);
        LinearLayout ar = row(a);
        ar.addView(btn("Зберегти", new View.OnClickListener() { public void onClick(View v) {
            cfg.edit().putString("token", etToken.getText().toString().trim()).apply();
            alertChanged(); toast("Збережено");
        }}), weight());
        ar.addView(btn("Отримати", new View.OnClickListener() { public void onClick(View v) { open("https://tally.so/r/nGYpkO"); }}), weight());

        // 6 Фон
        LinearLayout f = section(l, "⚙️", "Робота у фоні"); sBg = lastSummary;
        sub(f, "Як часто оновлювати");
        chips(f, new String[]{"Економний", "Звичайний", "Швидкий"}, new String[]{"eco", "normal", "fast"}, "upd_mode", "eco",
                new Runnable() { public void run() { MonitorService.start(MainActivity.this, true); refreshSummaries(); }});
        tvMode = hint(""); f.addView(tvMode);
        sw(f, "sleep_off", "Оновлювати лише при розблокуванні", false);
        f.addView(hint("Поки екран вимкнений — жодних запитів. Попередження за 30 хв до відключення приходить усе одно, а тривога — після розблокування."));
        tvBattery = hint(""); f.addView(tvBattery);
        btnBatt = btn("Дозволити роботу у фоні", new View.OnClickListener() { public void onClick(View v) { askBattery(); }});
        f.addView(btnBatt);

        // 7 Оформлення
        LinearLayout lk = section(l, "🖌", "Оформлення застосунку"); sLook = lastSummary;
        chips(lk, new String[]{"Pixel", "Темна", "AMOLED", "Світла"}, new String[]{"pixel", "dark", "amoled", "light"}, "app_theme", "pixel",
                new Runnable() { public void run() { recreate(); }});

        TextView foot = tv("alerts.in.ua · ubilling · svitlo.live", 11, false, cSub);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, 18 * dp, 0, 0);
        l.addView(foot);

        setContentView(sv);
        loading = false;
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
        put(pvFull, Widgets.FULL); put(pvStrip, Widgets.STRIP); put(pvDial, Widgets.DIAL);

    }

    void put(FrameLayout box, int kind) {
        try {
            box.removeAllViews();
            Bundle o = new Bundle();
            float d = getResources().getDisplayMetrics().density;
            o.putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, (int) (box.getWidth() > 0 ? box.getWidth() / d : 320));
            o.putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, (int) (box.getHeight() > 0 ? box.getHeight() / d : 150));
            View v = Widgets.build(this, kind, o).apply(this, box);
            box.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable t) {
            box.addView(hint("Превʼю недоступне"));
        }
    }

    void render() {
        Data.loadLabelMode(this);
        SharedPreferences st = Data.st(this);
        // Тривога
        String as = st.getString("alert", "?");
        long since = st.getLong("alert_since", 0);
        int aCol = "A".equals(as) ? Color.rgb(198, 40, 40) : "P".equals(as) ? Color.rgb(230, 81, 0)
                : "N".equals(as) ? Color.rgb(46, 125, 50) : Color.rgb(90, 90, 95);
        ((GradientDrawable) tAlert.getBackground()).setColor(aCol);
        tAlertBig.setText("A".equals(as) ? "🚨 Тривога" : "P".equals(as) ? "⚠️ Часткова" : "N".equals(as) ? "✅ Тиша" : "… Тривога");
        tAlertSub.setText(Data.alertWhere(this, true) + (since > 0 && !"N".equals(as) ? " · з " + Data.hm(since) : ""));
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
        ivToday.setImageBitmap(appBar(InfoWidget.currentDaySlots(this), true, w));
        String tm = st.getString("tomorrow", "");
        String local = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
        boolean tmOk = local.equals(st.getString("date_today", "")) && Data.hasData(tm);
        tvTomorrowLbl.setText(tmOk ? "Завтра" : "Завтра · ще не опубліковано");
        ivTomorrow.setVisibility(tmOk ? View.VISIBLE : View.GONE);
        if (tmOk) ivTomorrow.setImageBitmap(appBar(tm, false, w));
        // Помилки
        StringBuilder err = new StringBuilder();
        String ae = st.getString("alert_err", ""), se = st.getString("sched_err", "");
        if (ae.length() > 0) err.append("⚠ Тривога: ").append(ae).append('\n');
        if (se.length() > 0) err.append("⚠ Графік: ").append(se).append('\n');
        tvErr.setText(err.toString().trim());
        tvErr.setVisibility(err.length() > 0 ? View.VISIBLE : View.GONE);

        if (!st.getString("groups", "").equals(lastGroups)) fillGroups();
        if (!st.getString("regions_list", "").equals(lastRegions)) fillRegions();
        refreshSummaries();
        renderPreviews();
    }

    void refreshSummaries() {
        SharedPreferences c = Data.cfg(this);
        int shown = 0;
        for (String k : new String[]{"show_alert", "show_power", "show_bar", "show_tomorrow", "show_updated"}) if (c.getBoolean(k, true)) shown++;
        sWidgets.setText(W_THEME_N[Math.max(0, idx(W_THEMES, Data.theme(this)))] + " · " + shown + " з 5");
        int on = 0;
        for (String k : new String[]{"n_alert", "n_outage", "n_switch", "n_sched"}) if (c.getBoolean(k, true)) on++;
        sNotif.setText(on + " з 4 увімкнено");
        sPower.setText(Data.regionName(this) + " · " + (Data.group(this).length() > 0 ? Data.group(this) : "—"));
        boolean tok = Data.token(this).length() > 0;
        sAlert.setText(Data.alertWhere(this, true) + (tok ? "" : " · без токена"));
        boolean ib = ignoringBattery();
        String um = Data.updMode(this);
        sBg.setText((ib ? "✅ " : "⚠ ") + ("fast".equals(um) ? "Швидкий" : "normal".equals(um) ? "Звичайний" : "Економний"));
        tvMode.setText("fast".equals(um) ? "Тривога кожні 30–60 с, графік — 10 хв. Телефон не засинає — витрата батареї найбільша."
                : "normal".equals(um) ? "Тривога щохвилини, графік — 15 хв. Телефон засинає між перевірками."
                : "Тривога кожні 5 хв, графік — 30 хв. Найменша витрата батареї.");
        String at = c.getString("app_theme", "pixel");
        sLook.setText("pixel".equals(at) ? "Pixel (кольори шпалер)" : "light".equals(at) ? "Світла" : "amoled".equals(at) ? "AMOLED" : "Темна");
        String mode = "Перевіряється: " + Data.alertWhere(this, false) + " · кожні " + (MonitorService.alertEvery(this) / 1000) + " с";
        if (!tok && Data.aRaion(this).length() > 0) mode += "\nБез токена — лише по області.";
        tvAlertMode.setText(mode);
        tvBattery.setText(ib ? "✅ Роботу у фоні дозволено" : "⚠ Оптимізація батареї увімкнена");
        btnBatt.setVisibility(ib ? View.GONE : View.VISIBLE);   // кнопка лише коли ще не дозволено
    }

    android.graphics.Bitmap appBar(String slots, boolean now, int w) {
        int[] cols = null;
        if ("pixel".equals(Data.cfg(this).getString("app_theme", "pixel"))) {
            cols = new int[]{cAccent, cLine, Pal.sys(this, lightApp ? "system_neutral2_100" : "system_neutral2_700", cLine),
                    Color.argb(190, Color.red(cText), Color.green(cText), Color.blue(cText)),
                    Pal.sys(this, lightApp ? "system_accent3_500" : "system_accent3_200", Color.rgb(255, 202, 40))};
        }
        return Data.drawSlots(slots, Data.midnight(System.currentTimeMillis()), now, w, (int) (34 * dp), lightApp, (int) (11 * dp), cols);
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
            i.putExtra("android.provider.extra.CHANNEL_ID", Notif.CH_ALERT);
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
        b.setOnClickListener(cl);
        b.setMinHeight(44 * dp);
        b.setMinimumHeight(44 * dp);
        b.setPadding(12 * dp, 8 * dp, 12 * dp, 8 * dp);   // висота під текст — і з великим шрифтом системи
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
}
