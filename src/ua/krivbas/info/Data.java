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

    /** Висота смуги графіка у віджетах, dp (налаштовується повзунком). */
    public static int barHeight(Context c) { return cfg(c).getInt("bar_h", 25); }

    public static String barSize(Context c) { return cfg(c).getString("bar_size", "mid"); }

    public static boolean opt(Context c, String key) { return cfg(c).getBoolean(key, true); }
    public static String theme(Context c) { return cfg(c).getString("w_theme", "pixel"); }
    /** Світла тема віджета (темний текст): «Світла» і «Soft». */
    public static boolean lightTheme(String t) { return "light".equals(t) || "soft".equals(t); }

    /** Режим оновлення: eco (за замовчуванням), normal, fast. */
    public static String updMode(Context c) { return cfg(c).getString("upd_mode", "eco"); }
    /** Спати, поки екран вимкнений (оновлення — при розблокуванні). Не діє у швидкому режимі. */
    public static boolean sleepWhenOff(Context c) { return false; }   // з 6.1: завжди кожні 30 хв у фоні

    /** Постійно не давати телефону засинати — лише у швидкому режимі. */
    public static boolean realtime(Context c) { return "fast".equals(updMode(c)); }

    // ---------------- HTTP ----------------
    static javax.net.ssl.SSLSocketFactory sslf;

    /**
     * Довіра: системні сертифікати + вбудовані кореневі (Let's Encrypt, Google Trust Services, GlobalSign, DigiCert, USERTrust),
     * щоб графік завантажувався й на телефонах, де в системі немає потрібного кореня.
     */
    static synchronized javax.net.ssl.SSLSocketFactory ssl(Context c) {
        if (sslf != null) return sslf;
        try {
            javax.net.ssl.TrustManagerFactory sysF = javax.net.ssl.TrustManagerFactory.getInstance(javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm());
            sysF.init((java.security.KeyStore) null);
            final javax.net.ssl.X509TrustManager sys = (javax.net.ssl.X509TrustManager) sysF.getTrustManagers()[0];
            java.security.KeyStore ks = java.security.KeyStore.getInstance(java.security.KeyStore.getDefaultType());
            ks.load(null, null);
            java.security.cert.CertificateFactory cf = java.security.cert.CertificateFactory.getInstance("X.509");
            java.io.InputStream in = new java.io.BufferedInputStream(c.getResources().openRawResource(R.raw.roots));
            int n = 0;
            for (java.security.cert.Certificate crt : cf.generateCertificates(in)) ks.setCertificateEntry("root" + (n++), crt);
            in.close();
            // сертифікати, встановлені на телефоні користувачем (AdGuard, антивірус, VPN, робочий профіль) —
            // з targetSdk 24+ Android їм за замовчуванням не довіряє, а браузер довіряє
            try {
                java.security.KeyStore user = java.security.KeyStore.getInstance("AndroidCAStore");
                user.load(null, null);
                java.util.Enumeration<String> al = user.aliases();
                while (al.hasMoreElements()) {
                    String an = al.nextElement();
                    if (an.startsWith("user:")) ks.setCertificateEntry(an, user.getCertificate(an));
                }
            } catch (Throwable ignored) { }
            javax.net.ssl.TrustManagerFactory ownF = javax.net.ssl.TrustManagerFactory.getInstance(javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm());
            ownF.init(ks);
            final javax.net.ssl.X509TrustManager own = (javax.net.ssl.X509TrustManager) ownF.getTrustManagers()[0];
            javax.net.ssl.X509TrustManager both = new javax.net.ssl.X509TrustManager() {
                public void checkClientTrusted(java.security.cert.X509Certificate[] ch, String a) throws java.security.cert.CertificateException { sys.checkClientTrusted(ch, a); }
                public void checkServerTrusted(java.security.cert.X509Certificate[] ch, String a) throws java.security.cert.CertificateException {
                    try { sys.checkServerTrusted(ch, a); }
                    catch (java.security.cert.CertificateException e) { own.checkServerTrusted(ch, a); }   // повна перевірка ланцюга, лише інший набір коренів
                }
                public java.security.cert.X509Certificate[] getAcceptedIssuers() { return sys.getAcceptedIssuers(); }
            };
            javax.net.ssl.SSLContext ctx = javax.net.ssl.SSLContext.getInstance("TLS");
            ctx.init(null, new javax.net.ssl.TrustManager[]{both}, null);
            sslf = ctx.getSocketFactory();
        } catch (Throwable t) {
            sslf = javax.net.ssl.HttpsURLConnection.getDefaultSSLSocketFactory();
        }
        return sslf;
    }

    static Context appCtx;

    /** Зрозумілий текст помилки замість технічного. */
    public static String errText(Throwable ex) {
        String m = String.valueOf(ex.getMessage());
        if (ex instanceof javax.net.ssl.SSLException || m.indexOf("CertPath") >= 0 || m.indexOf("Trust anchor") >= 0)
            return "мережа не дає захищеного з’єднання (Wi‑Fi з перевіркою трафіку?) — показано збережене";
        if (ex instanceof java.net.UnknownHostException || ex instanceof java.net.SocketTimeoutException
                || ex instanceof java.net.ConnectException) return "немає інтернету — показано збережене";
        return m;
    }

    static String get(String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        if (con instanceof javax.net.ssl.HttpsURLConnection && appCtx != null)
            ((javax.net.ssl.HttpsURLConnection) con).setSSLSocketFactory(ssl(appCtx));
        con.setConnectTimeout(10000);   // два джерела × (10+15 с) — вкладається у хвилину фонового проходу
        con.setReadTimeout(15000);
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
        appCtx = c.getApplicationContext();
        String tok = token(c);
        SharedPreferences.Editor e = st(c).edit();
        String status;
        if (tok.length() > 0) {
            String body = get("https://api.alerts.in.ua/v1/iot/active_air_raid_alerts/" + aUid(c)
                    + ".json?token=" + java.net.URLEncoder.encode(tok, "UTF-8")).trim();
            body = body.replace("\"", "");
            status = body.startsWith("A") ? "A" : body.startsWith("P") ? "P" : "N";
            e.putString("alert_src", "raion");
            e.putLong("alert_changed", 0);   // IoT-відповідь не містить часу початку
        } else {
            JSONObject j = new JSONObject(get(URL_UBILLING));
            String key = aOblast(c).equals("м. Севастополь") ? "Севастополь" : aOblast(c);
            JSONObject s = j.getJSONObject("states").optJSONObject(key);
            if (s == null) throw new Exception("для «" + aOblast(c) + "» без токена даних немає");
            status = s.optBoolean("alertnow", false) ? "A" : "N";
            e.putString("alert_src", "oblast");
            long ch = 0;
            try {
                java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
                f.setTimeZone(java.util.TimeZone.getTimeZone("Europe/Kiev"));
                ch = f.parse(s.optString("changed", "")).getTime();
            } catch (Exception ignored) { }
            e.putLong("alert_changed", ch);   // коли саме почалась/закінчилась тривога за джерелом
        }
        e.putLong("alert_checked", System.currentTimeMillis()).apply();
        return status;
    }

    // ---------------- ГРАФІК ----------------
    /** Завантажує графік і зберігає 48-символьні рядки ('1' світло, '2' нема, '0' невідомо). */
    /** Розібрана відповідь джерела графіка. */
    static final class Sched {
        String dToday = "", dTomorrow = "", today, tomorrow, groups = "", src = "main";
        boolean groupFound = true;
    }

    public static void fetchSchedule(Context c) throws Exception {
        appCtx = c.getApplicationContext();
        Sched s = null;
        Exception mainErr = null;
        try { s = fetchMain(c); } catch (Exception ex) { mainErr = ex; }
        // Основне джерело впало або не дало графіка на сьогодні — пробуємо резервне.
        if (s == null || !hasData(s.today)) {
            try {
                Sched b = fetchBackup(c);
                if (b != null && hasData(b.today)) s = b;
            } catch (Exception ignored) { }
        }
        if (s == null) throw mainErr != null ? mainErr : new Exception("немає даних");
        store(c, s);
    }

    /** Основне джерело: dtek-api.svitlo-proxy.workers.dev. */
    static Sched fetchMain(Context c) throws Exception {
        JSONObject root = new JSONObject(get(URL_SCHEDULE));
        Object b = root.opt("body");
        if (b instanceof String) root = new JSONObject((String) b);
        else if (b instanceof JSONObject) root = (JSONObject) b;

        Sched s = new Sched();
        s.dToday = root.optString("date_today", "");
        s.dTomorrow = root.optString("date_tomorrow", "");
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
        // Регіон міг бути перейменований у джерелі (12.2026: dnipropetrovska-oblast → dnipro-dnem, той самий графік ДнЕМ)
        if (reg == null) {
            String alt = regionAlias(want);
            for (int i = 0; alt != null && i < regions.length(); i++)
                if (alt.equals(regions.getJSONObject(i).optString("cpu"))) reg = regions.getJSONObject(i);
        }
        // область лишається у списку вибору, навіть якщо джерело її прибрало
        if (regList.indexOf("dnipropetrovska-oblast=") < 0) regList.append(";dnipropetrovska-oblast=Дніпропетровська область");
        st(c).edit().putString("regions_list", regList.toString()).apply();
        if (reg == null) throw new Exception("Регіон " + want + " не знайдено");
        JSONObject sched = reg.optJSONObject("schedule");
        List<String> ks = new ArrayList<String>();
        if (sched != null) { Iterator<String> it = sched.keys(); while (it.hasNext()) ks.add(it.next()); }
        s.groups = sortGroups(c, ks);
        JSONObject g = sched == null ? null : sched.optJSONObject(group(c));
        s.groupFound = g != null;
        s.today = slots(g == null ? null : g.optJSONObject(s.dToday));
        s.tomorrow = slots(g == null ? null : g.optJSONObject(s.dTomorrow));
        return s;
    }

    /** Відповідність регіону основного джерела файлу резервного (github.com/Baskerville42/outage-data-ua). */
    /** Нова назва регіону в основному джерелі (і навпаки). */
    static String regionAlias(String cpu) {
        if ("dnipropetrovska-oblast".equals(cpu)) return "dnipro-dnem";
        if ("dnipro-dnem".equals(cpu)) return "dnipropetrovska-oblast";
        return null;
    }

    static String backupFile(String cpu) {
        if ("dnipropetrovska-oblast".equals(cpu) || "dnipro-dnem".equals(cpu)) return "dnipro";
        if ("kiivska-oblast".equals(cpu) || "kyivska-oblast".equals(cpu)) return "kyiv-region";
        if ("odeska-oblast".equals(cpu)) return "odesa";
        if (cpu.startsWith("kyiv") || cpu.startsWith("kiev") || cpu.startsWith("kiiv")) return "kyiv";
        return null;
    }

    /** Резервні джерела (той самий формат), пробуються по черзі. Baskerville42/outage-data-ua переїхав у 12.2026. */
    static final String[] URL_BACKUPS = {
            "https://raw.githubusercontent.com/uapowerguardkit/outage-data-ua/main/data/",
            "https://raw.githubusercontent.com/osinniy/outage-data-ua-clean/main/data/",
    };

    /** Резервне джерело: години 1…24, значення yes / no / first (перші 30 хв без світла) / second / maybe… */
    static Sched fetchBackup(Context c) throws Exception {
        String file = backupFile(region(c));
        if (file == null) return null;
        JSONObject root = null;
        Exception last = null;
        for (String base : URL_BACKUPS) {
            try { root = new JSONObject(get(base + file + ".json")); if (root.optJSONObject("fact") != null) break; root = null; }
            catch (Exception ex) { last = ex; }
        }
        if (root == null) throw last != null ? last : new Exception("резервне джерело недоступне");
        JSONObject fact = root.getJSONObject("fact");
        JSONObject data = fact.getJSONObject("data");
        long t0 = fact.optLong("today", 0);
        if (t0 == 0) return null;
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone("Europe/Kiev"));
        Sched s = new Sched();
        s.src = "backup";
        s.dToday = f.format(new java.util.Date(t0 * 1000L));
        s.dTomorrow = f.format(new java.util.Date((t0 + 86400L) * 1000L + 7200000L));   // +2 год — на випадок переходу часу
        String key = "GPV" + group(c);
        JSONObject td = data.optJSONObject(String.valueOf(t0));
        JSONObject tm = null;
        Iterator<String> it = data.keys();
        while (it.hasNext()) {
            String k = it.next();
            try { long t = Long.parseLong(k); if (t > t0 && t - t0 < 2 * 86400L) tm = data.optJSONObject(k); } catch (Exception ignored) { }
        }
        if (td != null) {
            List<String> ks = new ArrayList<String>();
            Iterator<String> gi = td.keys();
            while (gi.hasNext()) {
                String g = gi.next();
                if (g.startsWith("GPV") && num(g.substring(3)) < 1000) ks.add(g.substring(3));
            }
            s.groups = sortGroups(c, ks);
        }
        JSONObject g = td == null ? null : td.optJSONObject(key);
        s.groupFound = g != null;
        s.today = hourSlots(g);
        s.tomorrow = hourSlots(tm == null ? null : tm.optJSONObject(key));
        return s;
    }

    static String hourSlots(JSONObject day) {
        StringBuilder sb = new StringBuilder(48);
        for (int h = 1; h <= 24; h++) {
            String v = day == null ? "" : day.optString(String.valueOf(h), "");
            char a, b;
            if ("yes".equals(v)) { a = '1'; b = '1'; }
            else if ("no".equals(v) || "maybe".equals(v)) { a = '2'; b = '2'; }
            else if ("first".equals(v) || "mfirst".equals(v)) { a = '2'; b = '1'; }
            else if ("second".equals(v) || "msecond".equals(v)) { a = '1'; b = '2'; }
            else { a = '0'; b = '0'; }
            sb.append(a).append(b);
        }
        return sb.toString();
    }

    static String sortGroups(Context c, List<String> ks) {
        java.util.Collections.sort(ks, new java.util.Comparator<String>() {
            public int compare(String a, String b2) { return Double.compare(num(a), num(b2)); }
        });
        StringBuilder groups = new StringBuilder();
        for (String k : ks) { if (groups.length() > 0) groups.append(", "); groups.append(k); }
        if (group(c).length() == 0 && !ks.isEmpty()) cfg(c).edit().putString("group", ks.get(0)).apply();
        return groups.toString();
    }

    static void store(Context c, Sched s) {
        String dToday = s.dToday, dTomorrow = s.dTomorrow, today = s.today, tomorrow = s.tomorrow;
        String want = region(c);
        SharedPreferences p = st(c);
        String gkey = want + "|" + group(c);
        boolean sameGroup = gkey.equals(p.getString("sched_group", ""));
        boolean sameDate = dToday.equals(p.getString("date_today", ""));
        String oldToday = p.getString("today", "");
        String oldTomorrow = p.getString("tomorrow", "");
        // Порожня відповідь (збій API) не вважається зміною і не затирає збережений графік.
        if (hasData(oldToday) && !hasData(today) && sameDate && sameGroup) today = oldToday;
        if (hasData(oldTomorrow) && !hasData(tomorrow) && sameDate && sameGroup) tomorrow = oldTomorrow;
        // Зміна — лише якщо змінилось те, що ще попереду (минулі півгодини не рахуються).
        Calendar cn = Calendar.getInstance();
        int nowIdx = cn.get(Calendar.HOUR_OF_DAY) * 2 + (cn.get(Calendar.MINUTE) >= 30 ? 1 : 0);
        boolean todayChanged = hasData(oldToday) && hasData(today) && today.length() == 48 && oldToday.length() == 48
                && !oldToday.substring(nowIdx).equals(today.substring(nowIdx));
        boolean tomorrowChanged = hasData(oldTomorrow) && hasData(tomorrow) && !oldTomorrow.equals(tomorrow);
        // Між джерелами можливі дрібні розбіжності — зміну рахуємо лише в межах одного джерела.
        boolean sameSrc = s.src.equals(p.getString("sched_src", "main"));
        boolean changed = sameGroup && sameDate && sameSrc && (todayChanged || tomorrowChanged);
        if (changed) {
            // що саме змінилось — текст для сповіщення і підсвітка на смузі (2 год)
            StringBuilder dt = new StringBuilder();
            String m1 = todayChanged ? diffMask(oldToday, today, nowIdx) : null;
            String m2 = tomorrowChanged ? diffMask(oldTomorrow, tomorrow, 0) : null;
            if (m1 != null) diffText(dt, "", oldToday, today, m1);
            if (m2 != null) diffText(dt, "завтра ", oldTomorrow, tomorrow, m2);
            p.edit().putString("sched_diff", dt.toString())
             .putString("chg_d1", m1 != null ? dToday : "").putString("chg_m1", m1 != null ? m1 : "")
             .putString("chg_d2", m2 != null ? dTomorrow : "").putString("chg_m2", m2 != null ? m2 : "")
             .putLong("chg_at", System.currentTimeMillis()).apply();
        }
        // «Графік на завтра» — один раз на кожну дату
        boolean tmNew = sameGroup && hasData(tomorrow) && dTomorrow.length() > 0
                && !dTomorrow.equals(p.getString("tm_notified", ""));
        if (hasData(tomorrow)) p.edit().putString("tm_notified", dTomorrow).apply();
        p.edit().putString("date_today", dToday)
         .putString("date_tomorrow", dTomorrow)
         .putString("today", today)
         .putString("tomorrow", tomorrow)
         .putString("sched_group", gkey)
         .putString("sched_src", s.src)
         .putBoolean("group_found", s.groupFound)
         .putString("groups", s.groups.length() > 0 ? s.groups : p.getString("groups", ""))
         .putLong("sched_updated", System.currentTimeMillis())
         .putBoolean("sched_changed_flag", (changed && !tmNew) || p.getBoolean("sched_changed_flag", false))
         .putBoolean("tomorrow_new", tmNew || p.getBoolean("tomorrow_new", false))
         .apply();
    }


    /** Маска змінених клітинок ('1' — змінено) з позиції from; null, якщо змін немає. */
    static String diffMask(String a, String b, int from) {
        if (a == null || b == null || a.length() != 48 || b.length() != 48) return null;
        StringBuilder m = new StringBuilder(48);
        boolean any = false;
        for (int i = 0; i < 48; i++) {
            boolean ch = i >= from && (a.charAt(i) == '2') != (b.charAt(i) == '2');
            m.append(ch ? '1' : '0');
            any |= ch;
        }
        return any ? m.toString() : null;
    }

    /** «додали 22:00–24:00; прибрали 13:00–14:00» */
    static void diffText(StringBuilder sb, String day, String a, String b, String mask) {
        StringBuilder add = new StringBuilder(), rem = new StringBuilder();
        for (int i = 0; i < 48; ) {
            if (mask.charAt(i) != '1') { i++; continue; }
            boolean added = b.charAt(i) == '2';
            int j = i;
            while (j < 48 && mask.charAt(j) == '1' && (b.charAt(j) == '2') == added) j++;
            StringBuilder t = added ? add : rem;
            if (t.length() > 0) t.append(", ");
            t.append(String.format(Locale.US, "%02d:%02d–%02d:%02d", i / 2, i % 2 * 30, j / 2 % 24 == 0 && j == 48 ? 24 : j / 2, j % 2 * 30));
            i = j;
        }
        if (add.length() > 0) { if (sb.length() > 0) sb.append("; "); sb.append(day).append("додали відкл. ").append(add); }
        if (rem.length() > 0) { if (sb.length() > 0) sb.append("; "); sb.append(day).append("прибрали ").append(rem); }
    }

    /** Маска змін для дати (yyyy-MM-dd) — 2 години після зміни графіка, інакше null. */
    public static String chgMask(Context c, String date) {
        SharedPreferences p = st(c);
        if (date == null || date.length() == 0 || System.currentTimeMillis() - p.getLong("chg_at", 0) > 2 * 3600000L) return null;
        if (date.equals(p.getString("chg_d1", ""))) return p.getString("chg_m1", null);
        if (date.equals(p.getString("chg_d2", ""))) return p.getString("chg_m2", null);
        return null;
    }

    public static String localDate(long t) { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date(t)); }

    static final String NO_MASK = "000000000000000000000000000000000000000000000000";

    /** Маска змін для смуги «сьогодні» (і «завтра» за потреби). */
    public static String todayMask(Context c) { return chgMask(c, localDate(System.currentTimeMillis())); }
    public static String tomorrowMask(Context c) { return chgMask(c, st(c).getString("date_tomorrow", "")); }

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

    /** «1 год 25 хв» */
    public static String dur(long ms) {
        long m = Math.max(1, ms / 60000L);
        return m >= 60 ? (m / 60) + " год" + (m % 60 > 0 ? " " + (m % 60) + " хв" : "") : m + " хв";
    }

    /** Підсумок графіка на завтра: «відключення 08:00–11:30, 18:00–21:00 (6.5 год)» */
    public static String offTomorrowText(Context c) {
        String t = st(c).getString("tomorrow", "");
        if (!hasData(t) || t.length() != 48) return "графік опубліковано.";
        return offList(t);
    }

    /** «відключення 06:00–07:00, 13:00–19:00 (7 год).» для 48 клітинок. */
    public static String offList(String t) {
        if (t == null || t.length() != 48) return "графіка немає.";
        StringBuilder sb = new StringBuilder();
        double h = 0;
        for (int i = 0; i < 48; ) {
            if (t.charAt(i) != '2') { i++; continue; }
            int j = i; while (j < 48 && t.charAt(j) == '2') j++;
            if (sb.length() > 0) sb.append(", ");
            sb.append(String.format(Locale.US, "%02d:%02d–%02d:%02d", i / 2, i % 2 * 30, j / 2 % 24, j % 2 * 30));
            h += (j - i) / 2.0;
            i = j;
        }
        if (sb.length() == 0) return "відключень не заплановано.";
        return "відключення " + sb + " (" + (h == Math.floor(h) ? String.valueOf((int) h) : String.valueOf(h)) + " год).";
    }

    public static boolean hasData(String s) { return s != null && (s.indexOf('1') >= 0 || s.indexOf('2') >= 0); }

    /** Інформація про поточний стан світла за графіком. */
    public static final class Power {
        public char now = '0';          // '1' є, '2' нема, '0' невідомо
        public long nextChangeAt = 0;   // мс, 0 якщо невідомо
        public char nextState = '0';
        public long nextOffAt = 0;
        public long nextOffEnd = 0;     // кінець найближчого (наступного) відключення
        public long curOffStart = 0;    // коли почалось поточне відключення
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
        if (r.nextOffAt > 0) {
            int k = (int) ((r.nextOffAt - base) / 1800000L);
            while (k < all.length() && all.charAt(k) == '2') k++;
            if (k < all.length() && all.charAt(k) != '0') r.nextOffEnd = base + k * 1800000L;
        }
        if (r.now == '2') {
            int k = idx;
            while (k > 0 && all.charAt(k - 1) == '2') k--;
            if (k > 0) r.curOffStart = base + k * 1800000L;
        }
        return r;
    }

    static String pad() { StringBuilder s = new StringBuilder(); for (int i = 0; i < 48; i++) s.append('0'); return s.toString(); }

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
        String em = "";
        if (w.now == '1') return "💡 Світло є · " + (w.nextChangeAt > 0 ? "вимкнення " + when(c, w.nextChangeAt) : "відключень не заплановано") + " · " + g + em;
        if (w.now == '2') return "🕯 Немає світла · " + (w.nextChangeAt > 0 ? "увімкнення " + when(c, w.nextChangeAt) : "до кінця доби") + " · " + g + em;
        if (p.getLong("sched_updated", 0) == 0) return "Світло: завантаження… · " + g;
        return "⚡ Графіка на зараз немає · " + g + em;
    }

    public static String updatedLine(Context c) {
        long a = st(c).getLong("alert_checked", 0);
        long s = st(c).getLong("sched_updated", 0);
        return "оновлено " + (s > 0 ? hm(s) : "—") + ("backup".equals(st(c).getString("sched_src", "main")) ? " · резервне джерело" : "");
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
    /** Кольори смуги для віджетів поточної теми (null — стандартні). */
    public static int[] widgetBarColors(Context c) {
        if ("pixel".equals(theme(c))) return Pal.barColors(Pal.widget(c));
        int on = cfg(c).getInt("bar_c_on", 0), off = cfg(c).getInt("bar_c_off", 0);
        boolean soft = "soft".equals(theme(c));
        if (soft) {
            int[] k = Soft.barColors();
            if (on != 0) k[0] = on;
            if (off != 0) k[1] = off;
            return k;
        }
        if (on == 0 && off == 0) return null;               // кольори теми за замовчуванням
        boolean light = "light".equals(theme(c));
        if (on == 0) on = Color.rgb(67, 160, 71);
        if (off == 0) off = light ? Color.rgb(205, 205, 210) : Color.rgb(55, 55, 60);
        return new int[]{on, off, light ? Color.rgb(235, 235, 238) : Color.rgb(110, 110, 110),
                light ? Color.argb(170, 0, 0, 0) : Color.argb(170, 255, 255, 255),
                light ? Color.rgb(230, 120, 0) : Color.rgb(255, 202, 40)};
    }

    /** Свої кольори смуги (лише для тем, крім «Стандартна»): 0 — колір теми. */
    public static int customOn(Context c) { return "pixel".equals(theme(c)) ? 0 : cfg(c).getInt("bar_c_on", 0); }
    public static int customOff(Context c) { return "pixel".equals(theme(c)) ? 0 : cfg(c).getInt("bar_c_off", 0); }

    public static Bitmap mainBar(Context c, int w, int h, boolean light, int labelPx) {
        int[] cols = widgetBarColors(c);
        String today = InfoWidget.currentDaySlots(c);
        String tm = tomorrowSlots(c);
        long now = System.currentTimeMillis();
        long day0 = midnight(now);
        if (rolling(c) && tm != null && today.length() == 48) {
            String all = today + tm;
            int idx = (int) ((now - day0) / 1800000L) - 4;   // 2 години = 4 клітинки
            idx = Math.max(0, Math.min(48, idx));
            String m1 = todayMask(c), m2 = tomorrowMask(c);
            String mask = m1 == null && m2 == null ? null : (m1 != null ? m1 : NO_MASK) + (m2 != null ? m2 : NO_MASK);
            return drawSlots(all.substring(idx, idx + 48), day0 + idx * 1800000L, true, w, h, light, labelPx, cols, all, idx,
                    mask == null ? null : mask.substring(idx, idx + 48));
        }
        return drawSlots(today, day0, true, w, h, light, labelPx, cols, today, 0, todayMask(c));
    }

    /** true, якщо головна смуга зараз у ковзному режимі (тоді окрема смуга «завтра» не потрібна). */
    public static boolean rollingActive(Context c) { return rolling(c) && tomorrowSlots(c) != null; }

    /** Малює 48 півгодинних клітинок, що починаються з моменту start. */
    public static Bitmap drawSlots(String slots, long start, boolean markNow, int w, int h, boolean light, int labelPx) {
        return drawSlots(slots, start, markNow, w, h, light, labelPx, null);
    }

    static double lum(int c) { return (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0; }

    /** Підписувати на смузі лише час увімкнення/вимкнення (інакше — кожні 3 години). */
    public static volatile boolean labelSwitches = true;

    /** Показувати тривалість блоків усередині смуги. */
    public static volatile boolean showDurations = true;
    /** Вигляд смуги: seg — клітинки по пів години, solid — суцільні блоки, past — блоки, минуле приглушене. */
    public static volatile String barStyle = "seg";

    public static void loadLabelMode(Context c) {
        labelSwitches = !"hours".equals(cfg(c).getString("bar_labels", "switch"));
        showDurations = cfg(c).getBoolean("bar_dur", true);
        barStyle = "solid".equals(cfg(c).getString("bar_style", "seg")) || "past".equals(cfg(c).getString("bar_style", "seg")) ? "solid" : "seg";   // «Минуле тьмяне» прибрано в 7.3
    }

    /** cols — {світло є, нема, невідомо, підписи, «зараз»} або null для стандартних кольорів. */
    public static Bitmap drawSlots(String slots, long start, boolean markNow, int w, int h, boolean light, int labelPx, int[] cols) {
        return drawSlots(slots, start, markNow, w, h, light, labelPx, cols, null, 0);
    }

    /**
     * ctx/ctxOff — ширший графік (сьогодні або сьогодні+завтра) і позиція вікна в ньому:
     * так тривалість крайніх блоків рахується до 00:00 / 24:00, а не до краю смуги.
     */
    public static Bitmap drawSlots(String slots, long start, boolean markNow, int w, int h, boolean light, int labelPx, int[] cols,
                                   String ctx, int ctxOff) {
        return drawSlots(slots, start, markNow, w, h, light, labelPx, cols, ctx, ctxOff, null);
    }

    /** mask — клітинки, змінені в останньому оновленні графіка ('1'): обводяться кольором «зараз». */
    public static Bitmap drawSlots(String slots, long start, boolean markNow, int w, int h, boolean light, int labelPx, int[] cols,
                                   String ctx, int ctxOff, String mask) {
        w = Math.max(48, w);
        h = Math.max(labelPx + 6, h);
        int barH = labelPx > 0 ? h - labelPx - 2 : h;
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cw = w / 48f;
        float r = Math.min(cw * 0.25f, 6f);
        String bst = barStyle;
        boolean blocks = "solid".equals(bst) || "past".equals(bst);
        long nowMs = System.currentTimeMillis();
        int on0c = cols != null ? cols[0] : Color.rgb(67, 160, 71);
        int off0c = cols != null ? cols[1] : light ? Color.rgb(205, 205, 210) : Color.rgb(55, 55, 60);
        int unk0c = cols != null ? cols[2] : light ? Color.rgb(235, 235, 238) : Color.rgb(110, 110, 110);
        if (!blocks) {
            for (int i = 0; i < 48; i++) {
                char ch = slots != null && slots.length() == 48 ? slots.charAt(i) : '0';
                p.setColor(ch == '1' ? on0c : ch == '2' ? off0c : unk0c);
                cv.drawRoundRect(new android.graphics.RectF(i * cw + 0.75f, 0, (i + 1) * cw - 0.75f, barH), r, r, p);
            }
        } else {
            float br = Math.min(barH * 0.3f, 14f);
            for (int i = 0; i < 48; ) {
                char ch = slots != null && slots.length() == 48 ? slots.charAt(i) : '0';
                int j = i;
                while (j < 48 && (slots != null && slots.length() == 48 ? slots.charAt(j) : '0') == ch) j++;
                int bc = ch == '1' ? on0c : ch == '2' ? off0c : unk0c;
                long bEnd = start + j * 1800000L, bStart = start + i * 1800000L;
                boolean past = "past".equals(bst) && bEnd <= nowMs;
                p.setColor(past ? Color.argb(105, Color.red(bc), Color.green(bc), Color.blue(bc)) : bc);
                android.graphics.RectF rb = new android.graphics.RectF(i * cw + 1.5f, 0, j * cw - 1.5f, barH);
                cv.drawRoundRect(rb, br, br, p);
                if ("past".equals(bst) && bStart < nowMs && nowMs < bEnd) {   // пройдена частина поточного блоку — темніша
                    float xn = (nowMs - start) / 1800000f * cw;
                    cv.save();
                    cv.clipRect(rb.left, 0, xn, barH);
                    p.setColor(light ? Color.argb(70, 255, 255, 255) : Color.argb(90, 0, 0, 0));
                    cv.drawRoundRect(rb, br, br, p);
                    cv.restore();
                }
                i = j;
            }
        }
        int txt = cols != null ? cols[3] : light ? Color.argb(170, 0, 0, 0) : Color.argb(170, 255, 255, 255);
        int acc = cols != null ? cols[4] : light ? Color.rgb(230, 120, 0) : Color.rgb(255, 202, 40);
        p.setTextSize(Math.max(1, labelPx) * 0.95f);
        p.setTextAlign(Paint.Align.CENTER);
        Calendar t = Calendar.getInstance();
        boolean sw = labelSwitches && slots != null && slots.length() == 48;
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
            if (!sw && labelPx > 0 && hr % 3 == 0) {
                p.setColor(midnightMark ? acc : txt);
                float tx = Math.min(Math.max(x, labelPx * 0.6f), w - labelPx * 0.6f);
                cv.drawText(midnightMark ? "0" : String.valueOf(hr == 0 && i == 48 ? 24 : hr), tx, h - 2, p);
            }
        }
        // Змінені клітинки — обведення кольором акценту
        if (mask != null && mask.length() == 48) {
            Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG);
            mp.setStyle(Paint.Style.STROKE);
            mp.setStrokeWidth(Math.max(2f, w / 260f));
            mp.setColor(light ? Color.rgb(230, 81, 0) : Color.rgb(255, 202, 40));
            float sw0 = mp.getStrokeWidth() / 2f;
            for (int i = 0; i < 48; ) {
                if (mask.charAt(i) != '1') { i++; continue; }
                int j = i; while (j < 48 && mask.charAt(j) == '1') j++;
                cv.drawRoundRect(new android.graphics.RectF(i * cw + sw0, sw0, j * cw - sw0, barH - sw0), r, r, mp);
                i = j;
            }
        }
        // Позначка «зараз»: яскрава, з темним обведенням — щоб не зливалася з будь-якою темою.
        if (markNow) {
            float x = (System.currentTimeMillis() - start) / 86400000f * w;
            if (x >= 0 && x <= w) {
                int mc = acc;
                int on0 = cols != null ? cols[0] : Color.rgb(67, 160, 71);
                float[] hsv = new float[3];
                Color.colorToHSV(mc, hsv);
                if (hsv[1] < 0.45f || Math.abs(lum(mc) - lum(on0)) < 0.25) mc = light ? Color.rgb(230, 81, 0) : Color.rgb(255, 179, 0);
                float mw = Math.max(2.5f, w / 200f);
                p.setColor(light ? Color.argb(200, 255, 255, 255) : Color.argb(220, 0, 0, 0));
                cv.drawRoundRect(new android.graphics.RectF(x - mw - 2, -1, x + mw + 2, barH + 1), mw + 2, mw + 2, p);
                p.setColor(mc);
                cv.drawRoundRect(new android.graphics.RectF(x - mw, 0, x + mw, barH), mw, mw, p);
            }
        }
        // Тривалість кожного блоку («3 год», «2,5 год») — всередині смуги, якщо вміщується.
        if (showDurations && slots != null && slots.length() == 48) {
            float ts = Math.min(barH * 0.58f, Math.max(labelPx, 1) * 1.05f);
            if (ts >= 7 && ts >= labelPx * 0.6f && barH >= ts + 3) {   // у тонкій смузі не вміщується — пропускаємо
                Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
                dp.setTextSize(ts);
                dp.setTextAlign(Paint.Align.CENTER);
                dp.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
                int on = cols != null ? cols[0] : Color.rgb(67, 160, 71);
                int off = cols != null ? cols[1] : light ? Color.rgb(205, 205, 210) : Color.rgb(55, 55, 60);
                int i = 0;
                while (i < 48) {
                    char ch = slots.charAt(i);
                    int j = i;
                    while (j < 48 && slots.charAt(j) == ch) j++;
                    boolean pastBlock = "past".equals(bst) && start + j * 1800000L <= nowMs;   // у минулому — без підпису
                    if ((ch == '1' || ch == '2') && !pastBlock) {
                        // межі блоку в повному графіку: до 00:00 зліва і до 24:00 (кінця відомих даних) справа
                        String cx0 = ctx != null ? ctx : slots;
                        int cOff = ctx != null ? ctxOff : 0;
                        int s0 = cOff + i, e0 = cOff + j;
                        while (s0 > 0 && cx0.charAt(s0 - 1) == ch) s0--;
                        while (e0 < cx0.length() && cx0.charAt(e0) == ch) e0++;
                        int halves = e0 - s0;
                        String full = (halves % 2 == 0 ? String.valueOf(halves / 2) : (halves / 2) + ",5") + " год";
                        String shrt = (halves % 2 == 0 ? String.valueOf(halves / 2) : (halves / 2) + ",5") + "г";
                        float bw = (j - i) * cw - 4;
                        String lab = dp.measureText(full) <= bw ? full : dp.measureText(shrt) <= bw ? shrt : null;
                        if (lab != null) {
                            int bgc = ch == '1' ? on : off;
                            double lum = (0.299 * Color.red(bgc) + 0.587 * Color.green(bgc) + 0.114 * Color.blue(bgc)) / 255.0;
                            dp.setColor(lum > 0.6 ? Color.argb(200, 0, 0, 0) : Color.argb(220, 255, 255, 255));
                            float cx = (i + j) / 2f * cw;
                            int tc = dp.getColor();
                            dp.setStyle(Paint.Style.STROKE);
                            dp.setStrokeWidth(Math.max(2f, ts * 0.18f));
                            dp.setColor(bgc);
                            cv.drawText(lab, cx, barH / 2f + ts * 0.36f, dp);   // обведення кольором блоку
                            dp.setStyle(Paint.Style.FILL);
                            dp.setColor(tc);
                            cv.drawText(lab, cx, barH / 2f + ts * 0.36f, dp);
                        }
                    }
                    i = j;
                }
            }
        }
        // Підписи лише там, де світло вмикають або вимикають (15:00, 16:30 …).
        // Близькі підписи (напр. 6:00 і 7:30) не викидаємо, а розсуваємо в боки; риска лишається на точному часі.
        if (sw && labelPx > 0) {
            p.setColor(txt);
            java.util.List<float[]> ls = new java.util.ArrayList<float[]>();   // {x, ширина, tx}
            java.util.List<String> lt = new java.util.ArrayList<String>();
            for (int i = 1; i < 48; i++) {
                char a = slots.charAt(i - 1), b = slots.charAt(i);
                if (a == b || a == '0' || b == '0') continue;
                t.setTimeInMillis(start + i * 1800000L);
                int hr = t.get(Calendar.HOUR_OF_DAY), mi = t.get(Calendar.MINUTE);
                String lab = hr + ":" + (mi < 10 ? "0" : "") + mi;   // 15:00, 16:30
                float tw = p.measureText(lab), x = i * cw;
                ls.add(new float[]{x, tw, Math.min(Math.max(x, tw / 2f + 1), w - tw / 2f - 1)});
                lt.add(lab);
            }
            float gap = labelPx * 0.3f;
            int n = ls.size();
            for (int i = 1; i < n; i++) {        // вправо — від попереднього
                float[] q = ls.get(i - 1), c0 = ls.get(i);
                c0[2] = Math.max(c0[2], q[2] + q[1] / 2f + gap + c0[1] / 2f);
            }
            for (int i = n - 1; i >= 0; i--) {   // уліво — від краю і наступного
                float[] c0 = ls.get(i);
                c0[2] = Math.min(c0[2], w - c0[1] / 2f - 1);
                if (i < n - 1) { float[] q = ls.get(i + 1); c0[2] = Math.min(c0[2], q[2] - q[1] / 2f - gap - c0[1] / 2f); }
            }
            float lastRight = -1000;
            for (int i = 0; i < n; i++) {
                float[] c0 = ls.get(i);
                float x = c0[0], tw = c0[1], tx = c0[2];
                if (tx - tw / 2f < Math.max(0, lastRight + gap * 0.5f) - 0.5f || Math.abs(tx - x) > tw * 1.3f) continue;   // не вміщується
                cv.drawRect(x - 0.75f, barH, x + 0.75f, barH + Math.max(2, labelPx * 0.2f), p);
                cv.drawText(lt.get(i), tx, h - 2, p);
                lastRight = tx + tw / 2f;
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

    /** «без світла 10 год» за сьогоднішнім графіком (порожньо, якщо відключень немає). */
    public static String offToday(Context c) {
        double h = power(c).offHoursToday;
        if (h <= 0) return "";
        String n = h == Math.floor(h) ? String.valueOf((int) h) : String.valueOf((int) h) + ",5";
        return "без світла " + n + " год";
    }

    /** Коротка тривога для смуги 4×1: «🚨 19:16» / «✅ Тиша». */
    public static String alertTiny(Context c) {
        String s = st(c).getString("alert", "?");
        long since = st(c).getLong("alert_since", 0);
        if ("A".equals(s)) return "🚨 " + (since > 0 ? hm(since) : "Тривога");
        if ("P".equals(s)) return "⚠️ " + (since > 0 ? hm(since) : "Часткова");
        if ("N".equals(s)) return "✅ Тиша";
        return "…";
    }

    /** Прибирає емодзі-значок світла на початку (його замінює намальована лампочка). */
    public static String noIcon(String t) { return t.replaceFirst("^(💡|🕯️?|⚡) ?", ""); }

    /** Значок лампочки для поточного стану: увімкнена / вимкнена / 0 — невідомо. */
    public static int bulbRes(Context c) {
        char n = power(c).now;
        return n == '1' ? R.drawable.ic_bulb_on : n == '2' ? R.drawable.ic_bulb_off : 0;
    }

    public static String powerShort(Context c) {
        if (!st(c).getBoolean("group_found", true)) return "⚡ гр.?";
        Power w = power(c);
        if (w.now == '1') return "💡 " + (w.nextChangeAt > 0 ? whenShort(c, w.nextChangeAt) : "Світло є");
        if (w.now == '2') return "🕯 " + (w.nextChangeAt > 0 ? whenShort(c, w.nextChangeAt) : "Світла нема");
        return "⚡ —";
    }

}
