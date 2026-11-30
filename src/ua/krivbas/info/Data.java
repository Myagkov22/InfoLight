package ua.krivbas.info;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/** Завантаження даних, кеш у SharedPreferences, допоміжні функції. */
public final class Data {
    private Data() {}

    // --- Налаштування за замовчуванням ---
    public static final String DEF_REGION = "dnipropetrovska-oblast";
    public static final String DEF_GROUP = "8.1";
    public static final String DEF_OBLAST = "Дніпропетровська область";
    public static final String DEF_RAION = "Криворізький район";

    public static String aOblast(Context c) { return cfg(c).getString("alert_oblast", DEF_OBLAST); }
    /** "" — уся область */
    public static String aRaion(Context c) { return cfg(c).getString("alert_raion", DEF_RAION); }

    /** uid alerts.in.ua для вибраного району (або області). */
    public static String aUid(Context c) {
        String[] r = Regions.oblast(aOblast(c));
        if (r == null) return "9";
        String raion = aRaion(c);
        for (int i = 2; i + 1 < r.length; i += 2) if (r[i].equals(raion)) return r[i + 1];
        return r[1];
    }

    static String shortName(String n) {
        return n.replace(" область", " обл.").replace(" район", " р-н").replace(" територіальна громада", " ТГ");
    }

    /** Назва місця, по якому реально перевіряється тривога. */
    public static String alertWhere(Context c, boolean shortForm) {
        boolean byRaion = token(c).length() > 0 && aRaion(c).length() > 0;
        String n = byRaion ? aRaion(c) : aOblast(c);
        return shortForm ? shortName(n) : n;
    }
    public static final String[][] CITIES = {
        {"Кривий Ріг", "47.9105", "33.3918"}, {"Київ", "50.4501", "30.5234"}, {"Дніпро", "48.4647", "35.0462"},
        {"Харків", "49.9935", "36.2304"}, {"Одеса", "46.4825", "30.7233"}, {"Львів", "49.8397", "24.0297"},
        {"Запоріжжя", "47.8388", "35.1396"}, {"Полтава", "49.5883", "34.5514"}, {"Кременчук", "49.0659", "33.4102"},
        {"Черкаси", "49.4444", "32.0598"}, {"Чернігів", "51.4982", "31.2893"}, {"Житомир", "50.2547", "28.6587"},
        {"Вінниця", "49.2331", "28.4682"}, {"Хмельницький", "49.4229", "26.9871"}, {"Тернопіль", "49.5535", "25.5948"},
        {"Рівне", "50.6199", "26.2516"}, {"Луцьк", "50.7472", "25.3254"}, {"Ужгород", "48.6208", "22.2879"},
        {"Івано-Франківськ", "48.9226", "24.7111"}, {"Чернівці", "48.2915", "25.9403"}, {"Кропивницький", "48.5079", "32.2623"},
        {"Миколаїв", "46.9750", "31.9946"}, {"Херсон", "46.6354", "32.6169"}, {"Суми", "50.9077", "34.7981"},
        {"Кам'янське", "48.5079", "34.6132"}, {"Нікополь", "47.5712", "34.3964"}, {"Павлоград", "48.5350", "35.8700"},
        {"Біла Церква", "49.7968", "30.1311"}, {"Бровари", "50.5110", "30.7909"}, {"Ірпінь", "50.5218", "30.2506"}
    };

    public static String[] city(Context c) {
        String n = cfg(c).getString("w_city", "Кривий Ріг");
        for (String[] x : CITIES) if (x[0].equals(n)) return x;
        return CITIES[0];
    }

    static final String URL_SCHEDULE = "https://dtek-api.svitlo-proxy.workers.dev/";
    static final String URL_UBILLING = "https://ubilling.net.ua/aerialalerts/";

    public static SharedPreferences cfg(Context c) { return c.getSharedPreferences("settings", 0); }
    public static SharedPreferences st(Context c) { return c.getSharedPreferences("state", 0); }

    public static String token(Context c) { return cfg(c).getString("token", "").trim(); }
    public static String group(Context c) { return cfg(c).getString("group", DEF_GROUP).trim(); }
    public static String region(Context c) { return cfg(c).getString("region", DEF_REGION).trim(); }
    /** Список регіонів графіків: пари {cpu, назва}. */
    public static List<String[]> regionsList(Context c) {
        List<String[]> out = new ArrayList<String[]>();
        String s = st(c).getString("regions_list", "");
        if (s.length() > 0) for (String part : s.split(";")) {
            int i = part.indexOf('=');
            if (i > 0) out.add(new String[]{part.substring(0, i), part.substring(i + 1)});
        }
        if (out.isEmpty()) out.add(new String[]{DEF_REGION, "Дніпропетровська область"});
        return out;
    }

    public static String regionName(Context c) {
        for (String[] r : regionsList(c)) if (r[0].equals(region(c))) return r[1];
        return region(c);
    }

    public static boolean countdown(Context c) { return "left".equals(cfg(c).getString("time_fmt", "at")); }

    public static String left(long at) {
        long m = Math.max(0, (at - System.currentTimeMillis() + 59999) / 60000);
        return m >= 60 ? (m / 60) + " год " + (m % 60) + " хв" : m + " хв";
    }

    /** «о 22:00» або «через 1 год 15 хв». */
    public static String when(Context c, long at) { return countdown(c) ? "через " + left(at) : "о " + hm(at); }

    /** «до 22:00» або «ще 1 год 15 хв». */
    public static String whenShort(Context c, long at) { return countdown(c) ? "ще " + left(at) : "до " + hm(at); }

    /** Графік на завтра, якщо вже опубліковано (інакше null). */
    public static String tomorrowSlots(Context c) {
        SharedPreferences p = st(c);
        String local = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date());
        String tm = p.getString("tomorrow", "");
        return local.equals(p.getString("date_today", "")) && hasData(tm) ? tm : null;
    }

    public static String barSize(Context c) { return cfg(c).getString("bar_size", "mid"); }

    public static boolean opt(Context c, String key) { return cfg(c).getBoolean(key, true); }
    public static String theme(Context c) { return cfg(c).getString("w_theme", "dark"); }

    public static boolean realtime(Context c) { return cfg(c).getBoolean("realtime", true); }

    // ---------------- HTTP ----------------
    static String get(String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(15000);
        con.setReadTimeout(20000);
        con.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) KrivbasInfo/1.0");
        con.setRequestProperty("Accept", "application/json");
        int code = con.getResponseCode();
        if (code != 200) { con.disconnect(); throw new Exception("HTTP " + code); }
        BufferedReader r = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[8192];
        int n;
        while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        r.close();
        con.disconnect();
        return sb.toString();
    }

    // ---------------- ТРИВОГА ----------------
    /** Повертає "A" (тривога), "P" (часткова), "N" (немає). Кидає виняток при помилці. */
    public static String fetchAlert(Context c) throws Exception {
        String tok = token(c);
        SharedPreferences.Editor e = st(c).edit();
        String status;
        if (tok.length() > 0) {
            String body = get("https://api.alerts.in.ua/v1/iot/active_air_raid_alerts/" + aUid(c)
                    + ".json?token=" + java.net.URLEncoder.encode(tok, "UTF-8")).trim();
            body = body.replace("\"", "");
            status = body.startsWith("A") ? "A" : body.startsWith("P") ? "P" : "N";
            e.putString("alert_src", "raion");
        } else {
            JSONObject j = new JSONObject(get(URL_UBILLING));
            String key = aOblast(c).equals("м. Севастополь") ? "Севастополь" : aOblast(c);
            JSONObject s = j.getJSONObject("states").optJSONObject(key);
            if (s == null) throw new Exception("для «" + aOblast(c) + "» без токена даних немає");
            status = s.optBoolean("alertnow", false) ? "A" : "N";
            e.putString("alert_src", "oblast");
        }
        e.putLong("alert_checked", System.currentTimeMillis()).apply();
        return status;
    }

    // ---------------- ГРАФІК ----------------
    /** Завантажує графік і зберігає 48-символьні рядки ('1' світло, '2' нема, '0' невідомо). */
    public static void fetchSchedule(Context c) throws Exception {
        JSONObject root = new JSONObject(get(URL_SCHEDULE));
        Object b = root.opt("body");
        if (b instanceof String) root = new JSONObject((String) b);
        else if (b instanceof JSONObject) root = (JSONObject) b;

        String dToday = root.optString("date_today", "");
        String dTomorrow = root.optString("date_tomorrow", "");
        JSONArray regions = root.getJSONArray("regions");
        JSONObject reg = null;
        String want = region(c);
        StringBuilder regList = new StringBuilder();
        for (int i = 0; i < regions.length(); i++) {
            JSONObject r = regions.getJSONObject(i);
            String cpu = r.optString("cpu");
            if (regList.length() > 0) regList.append(';');
            regList.append(cpu).append('=').append(r.optString("name_ua", cpu).replace(";", ",").replace("=", "-"));
            if (want.equals(cpu)) reg = r;
        }
        st(c).edit().putString("regions_list", regList.toString()).apply();
        if (reg == null) throw new Exception("Регіон " + want + " не знайдено");
        JSONObject sched = reg.optJSONObject("schedule");
        StringBuilder groups = new StringBuilder();
        if (sched != null) {
            List<String> ks = new ArrayList<String>();
            Iterator<String> it = sched.keys();
            while (it.hasNext()) ks.add(it.next());
            java.util.Collections.sort(ks, new java.util.Comparator<String>() {
                public int compare(String a, String b2) { return Double.compare(num(a), num(b2)); }
            });
            for (String k : ks) { if (groups.length() > 0) groups.append(", "); groups.append(k); }
            if (group(c).length() == 0 && !ks.isEmpty()) cfg(c).edit().putString("group", ks.get(0)).apply();
        }
        JSONObject g = sched == null ? null : sched.optJSONObject(group(c));
        String today = slots(g == null ? null : g.optJSONObject(dToday));
        String tomorrow = slots(g == null ? null : g.optJSONObject(dTomorrow));

        SharedPreferences p = st(c);
        String gkey = want + "|" + group(c);
        boolean sameGroup = gkey.equals(p.getString("sched_group", ""));
        boolean sameDate = dToday.equals(p.getString("date_today", ""));
        String oldToday = p.getString("today", "");
        String oldTomorrow = p.getString("tomorrow", "");
        boolean changed = sameGroup && sameDate && (
                (hasData(oldToday) && !oldToday.equals(today))
                || (hasData(tomorrow) && !oldTomorrow.equals(tomorrow)));
        p.edit().putString("date_today", dToday)
         .putString("date_tomorrow", dTomorrow)
         .putString("today", today)
         .putString("tomorrow", tomorrow)
         .putString("sched_group", gkey)
         .putBoolean("emergency", reg.optBoolean("emergency", false))
         .putBoolean("group_found", g != null)
         .putString("groups", groups.toString())
         .putLong("sched_updated", System.currentTimeMillis())
         .putBoolean("sched_changed_flag", changed || p.getBoolean("sched_changed_flag", false))
         .putBoolean("tomorrow_new", sameGroup && sameDate && !hasData(oldTomorrow) && hasData(tomorrow))
         .apply();
    }

    static double num(String s) { try { return Double.parseDouble(s); } catch (Exception e) { return 999; } }

    static String slots(JSONObject day) {
        StringBuilder sb = new StringBuilder(48);
        for (int h = 0; h < 24; h++) for (int m = 0; m < 60; m += 30) {
            String k = String.format(Locale.US, "%02d:%02d", h, m);
            int v = day == null ? 0 : day.optInt(k, 0);
            sb.append(v == 1 ? '1' : v == 2 ? '2' : '0');
        }
        return sb.toString();
    }

    public static boolean hasData(String s) { return s != null && (s.indexOf('1') >= 0 || s.indexOf('2') >= 0); }

    /** Інформація про поточний стан світла за графіком. */
    public static final class Power {
        public char now = '0';          // '1' є, '2' нема, '0' невідомо
        public long nextChangeAt = 0;   // мс, 0 якщо невідомо
        public char nextState = '0';
        public long nextOffAt = 0;
        public double offHoursToday = 0;
    }

    public static Power power(Context c) {
        SharedPreferences p = st(c);
        Power r = new Power();
        String today = p.getString("today", "");
        String tomorrow = p.getString("tomorrow", "");
        String dToday = p.getString("date_today", "");
        if (today.length() != 48) return r;
        Calendar now = Calendar.getInstance();
        Calendar day0 = Calendar.getInstance();
        day0.set(Calendar.HOUR_OF_DAY, 0); day0.set(Calendar.MINUTE, 0);
        day0.set(Calendar.SECOND, 0); day0.set(Calendar.MILLISECOND, 0);
        String localToday = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now.getTime());
        String all;
        if (localToday.equals(dToday)) all = today + (tomorrow.length() == 48 ? tomorrow : pad());
        else if (localToday.equals(p.getString("date_tomorrow", "")) && tomorrow.length() == 48) all = tomorrow + pad();
        else return r; // кеш застарів
        for (int i = 0; i < 48; i++) if (all.charAt(i) == '2') r.offHoursToday += 0.5;
        int idx = now.get(Calendar.HOUR_OF_DAY) * 2 + (now.get(Calendar.MINUTE) >= 30 ? 1 : 0);
        r.now = all.charAt(idx);
        long base = day0.getTimeInMillis();
        for (int j = idx + 1; j < all.length(); j++) {
            char ch = all.charAt(j);
            if (ch == '0') continue;
            if (r.nextChangeAt == 0 && r.now != '0' && ch != r.now) { r.nextChangeAt = base + j * 1800000L; r.nextState = ch; }
            if (r.nextOffAt == 0 && ch == '2' && all.charAt(j - 1) != '2') r.nextOffAt = base + j * 1800000L;
            if (r.nextChangeAt != 0 && r.nextOffAt != 0) break;
        }
        return r;
    }

    static String pad() { StringBuilder s = new StringBuilder(); for (int i = 0; i < 48; i++) s.append('0'); return s.toString(); }

    // ---------------- ПОГОДА ----------------
    public static void fetchWeather(Context c) throws Exception {
        String[] ct = city(c);
        String url = "https://api.open-meteo.com/v1/forecast?latitude=" + ct[1] + "&longitude=" + ct[2]
                + "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m"
                + "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code"
                + "&timezone=Europe%2FKyiv&forecast_days=2&wind_speed_unit=ms";
        JSONObject j = new JSONObject(get(url));
        JSONObject cur = j.getJSONObject("current");
        JSONObject d = j.getJSONObject("daily");
        st(c).edit()
            .putFloat("w_t", (float) cur.optDouble("temperature_2m"))
            .putFloat("w_feel", (float) cur.optDouble("apparent_temperature"))
            .putInt("w_code", cur.optInt("weather_code"))
            .putFloat("w_wind", (float) cur.optDouble("wind_speed_10m"))
            .putFloat("w_min", (float) d.getJSONArray("temperature_2m_min").optDouble(0))
            .putFloat("w_max", (float) d.getJSONArray("temperature_2m_max").optDouble(0))
            .putInt("w_pp", d.getJSONArray("precipitation_probability_max").optInt(0))
            .putFloat("w_min2", (float) d.getJSONArray("temperature_2m_min").optDouble(1))
            .putFloat("w_max2", (float) d.getJSONArray("temperature_2m_max").optDouble(1))
            .putInt("w_code2", d.getJSONArray("weather_code").optInt(1))
            .putInt("w_pp2", d.getJSONArray("precipitation_probability_max").optInt(1))
            .putLong("w_updated", System.currentTimeMillis())
            .apply();
    }

    public static String wIcon(int code) {
        if (code == 0) return "☀️";
        if (code <= 2) return "🌤";
        if (code == 3) return "☁️";
        if (code == 45 || code == 48) return "🌫";
        if (code >= 51 && code <= 67) return "🌧";
        if (code >= 71 && code <= 77) return "🌨";
        if (code >= 80 && code <= 82) return "🌦";
        if (code == 85 || code == 86) return "🌨";
        if (code >= 95) return "⛈";
        return "🌡";
    }

    public static String wText(int code) {
        if (code == 0) return "ясно";
        if (code <= 2) return "мінлива хмарність";
        if (code == 3) return "хмарно";
        if (code == 45 || code == 48) return "туман";
        if (code >= 51 && code <= 57) return "мряка";
        if (code >= 61 && code <= 67) return "дощ";
        if (code >= 71 && code <= 77) return "сніг";
        if (code >= 80 && code <= 82) return "зливи";
        if (code == 85 || code == 86) return "снігопад";
        if (code >= 95) return "гроза";
        return "";
    }

    public static String t(float v) { int r = Math.round(v); return (r > 0 ? "+" : "") + r + "°"; }

    // ---------------- ТЕКСТИ ----------------
    public static String hm(long ms) { return new SimpleDateFormat("HH:mm", Locale.US).format(ms); }

    public static String alertLine(Context c) {
        SharedPreferences p = st(c);
        String s = p.getString("alert", "?");
        String where = alertWhere(c, true);
        long since = p.getLong("alert_since", 0);
        if ("A".equals(s)) return "🚨 ТРИВОГА · " + where + (since > 0 ? " з " + hm(since) : "");
        if ("P".equals(s)) return "⚠️ Часткова тривога · " + where + (since > 0 ? " з " + hm(since) : "");
        if ("N".equals(s)) return "✅ Тривоги немає · " + where;
        return "… Тривога: немає даних";
    }

    public static int alertBg(Context c) {
        String s = st(c).getString("alert", "?");
        if ("A".equals(s)) return R.drawable.bg_red;
        if ("P".equals(s)) return R.drawable.bg_orange;
        if ("N".equals(s)) return R.drawable.bg_green;
        return R.drawable.bg_grey;
    }

    public static String powerLine(Context c) {
        SharedPreferences p = st(c);
        String g = "гр. " + group(c);
        if (!p.getBoolean("group_found", true)) return "Групу " + group(c) + " не знайдено. Є: " + p.getString("groups", "");
        Power w = power(c);
        String em = p.getBoolean("emergency", false) ? " · ⚠ аварійні" : "";
        if (w.now == '1') return "💡 Світло є · " + (w.nextChangeAt > 0 ? "вимкнення " + when(c, w.nextChangeAt) : "відключень не заплановано") + " · " + g + em;
        if (w.now == '2') return "🕯 Немає світла · " + (w.nextChangeAt > 0 ? "увімкнення " + when(c, w.nextChangeAt) : "до кінця доби") + " · " + g + em;
        if (p.getLong("sched_updated", 0) == 0) return "Світло: завантаження… · " + g;
        return "⚡ Графіка на зараз немає · " + g + em;
    }

    public static String weatherLine(Context c) {
        SharedPreferences p = st(c);
        if (p.getLong("w_updated", 0) == 0) return "Погода: завантаження…";
        int code = p.getInt("w_code", 0);
        return wIcon(code) + " " + t(p.getFloat("w_t", 0)) + " (" + t(p.getFloat("w_min", 0)) + "…" + t(p.getFloat("w_max", 0))
                + ") " + wText(code) + " · 💨" + Math.round(p.getFloat("w_wind", 0)) + " м/с · ☔" + p.getInt("w_pp", 0) + "%";
    }

    public static String updatedLine(Context c) {
        long a = st(c).getLong("alert_checked", 0);
        long s = st(c).getLong("sched_updated", 0);
        return "тривога " + (a > 0 ? hm(a) : "—") + " · графік " + (s > 0 ? hm(s) : "—");
    }

    // ---------------- СМУГА ГРАФІКА ----------------
    /** Малює 48 півгодинних клітинок із мітками годин і маркером «зараз». */
    public static Bitmap bar(String slots, boolean markNow, int w) { return bar(slots, markNow, w, false); }

    public static Bitmap bar(String slots, boolean markNow, int w, boolean light) {
        int h = (int) (w * 0.11f);
        return bar(slots, markNow, w, h, light, Math.max(10, (int) (h * 0.36f)));
    }

    static long midnight(long t) {
        Calendar d = Calendar.getInstance();
        d.setTimeInMillis(t);
        d.set(Calendar.HOUR_OF_DAY, 0); d.set(Calendar.MINUTE, 0);
        d.set(Calendar.SECOND, 0); d.set(Calendar.MILLISECOND, 0);
        return d.getTimeInMillis();
    }

    /** Смуга поточної доби (0–24). */
    public static Bitmap bar(String slots, boolean markNow, int w, int h, boolean light, int labelPx) {
        return drawSlots(slots, midnight(System.currentTimeMillis()), markNow, w, h, light, labelPx);
    }

    public static boolean rolling(Context c) { return "roll".equals(cfg(c).getString("bar_mode", "roll")); }

    /**
     * Головна смуга віджета. Якщо увімкнено «ковзний» режим і вже є графік на завтра —
     * показує вікно від «зараз − 2 год» на 24 години вперед, захоплюючи наступну добу.
     */
    public static Bitmap mainBar(Context c, int w, int h, boolean light, int labelPx) {
        String today = InfoWidget.currentDaySlots(c);
        String tm = tomorrowSlots(c);
        long now = System.currentTimeMillis();
        long day0 = midnight(now);
        if (rolling(c) && tm != null && today.length() == 48) {
            String all = today + tm;
            int idx = (int) ((now - day0) / 1800000L) - 4;   // 2 години = 4 клітинки
            idx = Math.max(0, Math.min(48, idx));
            return drawSlots(all.substring(idx, idx + 48), day0 + idx * 1800000L, true, w, h, light, labelPx);
        }
        return drawSlots(today, day0, true, w, h, light, labelPx);
    }

    /** true, якщо головна смуга зараз у ковзному режимі (тоді окрема смуга «завтра» не потрібна). */
    public static boolean rollingActive(Context c) { return rolling(c) && tomorrowSlots(c) != null; }

    /** Малює 48 півгодинних клітинок, що починаються з моменту start. */
    public static Bitmap drawSlots(String slots, long start, boolean markNow, int w, int h, boolean light, int labelPx) {
        w = Math.max(48, w);
        h = Math.max(labelPx + 6, h);
        int barH = labelPx > 0 ? h - labelPx - 2 : h;
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cw = w / 48f;
        float r = Math.min(cw * 0.25f, 6f);
        for (int i = 0; i < 48; i++) {
            char ch = slots != null && slots.length() == 48 ? slots.charAt(i) : '0';
            int off = light ? Color.rgb(205, 205, 210) : Color.rgb(55, 55, 60);
            int unk = light ? Color.rgb(235, 235, 238) : Color.rgb(110, 110, 110);
            p.setColor(ch == '1' ? Color.rgb(67, 160, 71) : ch == '2' ? off : unk);
            cv.drawRoundRect(new android.graphics.RectF(i * cw + 0.75f, 0, (i + 1) * cw - 0.75f, barH), r, r, p);
        }
        int txt = light ? Color.argb(170, 0, 0, 0) : Color.argb(170, 255, 255, 255);
        int acc = light ? Color.rgb(230, 120, 0) : Color.rgb(255, 202, 40);
        p.setTextSize(Math.max(1, labelPx) * 0.85f);
        p.setTextAlign(Paint.Align.CENTER);
        Calendar t = Calendar.getInstance();
        for (int i = 0; i <= 48; i++) {
            t.setTimeInMillis(start + i * 1800000L);
            int hr = t.get(Calendar.HOUR_OF_DAY), mi = t.get(Calendar.MINUTE);
            if (mi != 0) continue;
            float x = i * cw;
            boolean midnightMark = hr == 0 && i > 0 && i < 48;
            if (midnightMark) {               // межа діб
                p.setColor(txt);
                cv.drawRect(x - 1f, -2, x + 1f, barH, p);
            }
            if (labelPx > 0 && hr % 3 == 0) {
                p.setColor(midnightMark ? acc : txt);
                float tx = Math.min(Math.max(x, labelPx * 0.6f), w - labelPx * 0.6f);
                cv.drawText(midnightMark ? "0" : String.valueOf(hr == 0 && i == 48 ? 24 : hr), tx, h - 2, p);
            }
        }
        if (markNow) {
            float x = (System.currentTimeMillis() - start) / 86400000f * w;
            if (x >= 0 && x <= w) {
                p.setColor(acc);
                float mw = Math.max(2f, w / 240f);
                cv.drawRect(x - mw, 0, x + mw, barH, p);
            }
        }
        return bm;
    }

    // ---------------- КОРОТКІ ТЕКСТИ ДЛЯ КОМПАКТНИХ ВІДЖЕТІВ ----------------
    public static String alertShort(Context c) {
        String s = st(c).getString("alert", "?");
        long since = st(c).getLong("alert_since", 0);
        if ("A".equals(s)) return "🚨 Тривога" + (since > 0 ? " " + hm(since) : "");
        if ("P".equals(s)) return "⚠️ Часткова" + (since > 0 ? " " + hm(since) : "");
        if ("N".equals(s)) return "✅ Тиша";
        return "… Тривога";
    }

    public static String powerShort(Context c) {
        if (!st(c).getBoolean("group_found", true)) return "⚡ гр.?";
        Power w = power(c);
        if (w.now == '1') return "💡 " + (w.nextChangeAt > 0 ? whenShort(c, w.nextChangeAt) : "є");
        if (w.now == '2') return "🕯 " + (w.nextChangeAt > 0 ? whenShort(c, w.nextChangeAt) : "нема");
        return "⚡ —";
    }

    public static String weatherShort(Context c) {
        SharedPreferences p = st(c);
        if (p.getLong("w_updated", 0) == 0) return "🌡 …";
        return wIcon(p.getInt("w_code", 0)) + " " + t(p.getFloat("w_t", 0));
    }
}
