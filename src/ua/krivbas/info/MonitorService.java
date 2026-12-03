package ua.krivbas.info;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;

/** Фоновий сервіс: опитує тривоги, графік і погоду, оновлює віджет і надсилає сповіщення. */
public class MonitorService extends Service {
    public static final String ACTION_REFRESH = "ua.krivbas.info.REFRESH";

    public static final String ACTION_TICK = "ua.krivbas.info.TICK";
    public static final String ACTION_WARN = "ua.krivbas.info.WARN";
    private volatile boolean screenOn = true;
    static final long TICK_MS = 30000;              // крок циклу, поки телефон не спить

    /** Інтервал перевірки тривоги залежно від режиму. */
    static long alertEvery(Context c) {
        String m = Data.updMode(c);
        if ("fast".equals(m)) return Data.token(c).length() > 0 ? 30000 : 60000;
        if ("normal".equals(m)) return 60000;
        return 5 * 60000L;
    }

    /** Інтервал оновлення графіка. */
    static long schedEvery(Context c) {
        String m = Data.updMode(c);
        return "fast".equals(m) ? 10 * 60000L : "normal".equals(m) ? 15 * 60000L : 30 * 60000L;
    }

    private HandlerThread thread;
    private Handler h;
    private PowerManager.WakeLock wl, tickWl;
    private String lastWidgetSig = "", lastNotifText = "";
    private android.content.BroadcastReceiver screenRx;
    private long lastAlert, lastSched;
    private volatile boolean force;

    public static void start(Context c, boolean refresh) { start(c, refresh ? ACTION_REFRESH : null); }

    public static void start(Context c, String action) {
        Intent i = new Intent(c, MonitorService.class);
        if (action != null) i.setAction(action);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i);
            } else {
                c.startService(i);
            }
        } catch (Throwable t) {
            try { c.startService(i); } catch (Throwable ignored) { }
        }
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        Notif.ensureChannels(this);
        startForeground(Notif.ID_SERVICE, Notif.service(this, "Запуск…"));
        thread = new HandlerThread("monitor");
        thread.start();
        h = new Handler(thread.getLooper());
        applyWakeLock();
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        tickWl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "krivbas:tick");
        tickWl.setReferenceCounted(false);
        screenOn = pm.isInteractive();
        // Екран увімк. — перемалювати віджети; розблокування — оновити дані; вимк. — заснути.
        screenRx = new android.content.BroadcastReceiver() {
            @Override public void onReceive(Context c, final Intent i) {
                if (h == null) return;
                h.post(new Runnable() { public void run() {
                    String a = i.getAction();
                    if (Intent.ACTION_SCREEN_OFF.equals(a)) { screenOn = false; scheduleWake(); return; }
                    if (Intent.ACTION_CONFIGURATION_CHANGED.equals(a)) { lastWidgetSig = ""; updateWidgetsIfChanged(); return; }
                    screenOn = true;
                    if (Intent.ACTION_USER_PRESENT.equals(a) && Data.sleepWhenOff(MonitorService.this)) force = true;
                    lastWidgetSig = "";
                    h.removeCallbacks(loop);
                    h.post(loop);
                }});
            }
        };
        android.content.IntentFilter flt = new android.content.IntentFilter(Intent.ACTION_SCREEN_ON);
        flt.addAction(Intent.ACTION_SCREEN_OFF);
        flt.addAction(Intent.ACTION_USER_PRESENT);
        flt.addAction(Intent.ACTION_CONFIGURATION_CHANGED);   // нові шпалери / темна тема → нові кольори Pixel
        registerReceiver(screenRx, flt);
        h.post(loop);
    }

    void applyWakeLock() {
        boolean want = Data.realtime(this);
        if (want && wl == null) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "krivbas:monitor");
            wl.setReferenceCounted(false);
            wl.acquire();
        } else if (!want && wl != null) {
            wl.release();
            wl = null;
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(Notif.ID_SERVICE, Notif.service(this, serviceText()));
        String act = intent == null ? null : intent.getAction();
        if (ACTION_WARN.equals(act)) {
            if (tickWl != null) tickWl.acquire(20000);
            if (h != null) h.post(new Runnable() { public void run() {
                warnCheck();
                lastWidgetSig = "";
                updateWidgetsIfChanged();
                scheduleWake();
                if (tickWl != null && tickWl.isHeld()) tickWl.release();
            }});
            return START_STICKY;
        }
        if (ACTION_REFRESH.equals(act) || ACTION_TICK.equals(act)) {
            if (ACTION_REFRESH.equals(act)) { force = true; lastWidgetSig = ""; }
            if (ACTION_TICK.equals(act) && tickWl != null) tickWl.acquire(60000); // не дати заснути під час запитів
            if (h != null) { h.removeCallbacks(loop); h.post(loop); }
        }
        if (h != null) h.post(new Runnable() { public void run() { applyWakeLock(); } });
        return START_STICKY;
    }

    @Override public void onDestroy() {
        if (h != null) h.removeCallbacksAndMessages(null);
        if (thread != null) thread.quitSafely();
        if (wl != null && wl.isHeld()) wl.release();
        if (tickWl != null && tickWl.isHeld()) tickWl.release();
        try { unregisterReceiver(screenRx); } catch (Throwable ignored) { }
        super.onDestroy();
    }

    private final Runnable loop = new Runnable() {
        public void run() {
            try { tick(); } catch (Throwable ignored) { }
            scheduleWake();
            if (tickWl != null && tickWl.isHeld()) tickWl.release();
            h.removeCallbacks(this);
            h.postDelayed(this, TICK_MS);
        }
    };

    void tick() {
        long now = System.currentTimeMillis();
        boolean f = force;
        force = false;
        SharedPreferences st = Data.st(this);
        if (!f && !screenOn && Data.sleepWhenOff(this)) {   // режим сну: поки екран вимкнений — жодних запитів
            warnCheck();
            return;
        }

        // --- Тривога ---
        long alertEvery = alertEvery(this);
        if (f || now - lastAlert >= alertEvery - 1000) {
            lastAlert = now;
            try {
                String nw = Data.fetchAlert(this);
                String old = st.getString("alert", "");
                String where = Data.alertWhere(this, false);
                // змінили область/район/токен — це не тривога і не відбій, лише новий стан без сповіщення
                String ow = st.getString("alert_where", "");
                boolean sameWhere = ow.length() == 0 || where.equals(ow);   // після оновлення з 4.x поле ще пусте
                boolean known = old.length() > 0 && sameWhere;
                boolean oldOn = "A".equals(old) || "P".equals(old);
                boolean newOn = "A".equals(nw) || "P".equals(nw);
                SharedPreferences.Editor e = st.edit().putString("alert", nw).putString("alert_err", "")
                        .putString("alert_where", where);
                long src = st.getLong("alert_changed", 0);             // час зміни за джерелом
                boolean srcOk = src > 0 && src <= now + 60000L;
                if (newOn && !oldOn) {
                    long since = srcOk ? Math.min(src, now) : now;
                    e.putLong("alert_since", since).apply();
                    if (known) {
                        boolean late = now - since > 10 * 60000L;       // помітили із запізненням (сон, нема мережі)
                        Notif.show(this, Notif.ID_ALERT, Notif.CH_ALERT,
                                "A".equals(nw) ? "🚨 Повітряна тривога" : "⚠️ Часткова тривога",
                                where + (late ? " — триває з " : " — з ") + Data.hm(since)
                                        + (late ? "" : ". Пройдіть в укриття."), true);
                    }
                } else if (!newOn && oldOn) {
                    long since = st.getLong("alert_since", 0);
                    long end = srcOk && src > since ? Math.min(src, now) : now;
                    e.putLong("alert_since", 0).apply();
                    if (known) {
                        String dur = since > 0 && end > since ? " (тривала " + Data.dur(end - since) + ")" : "";
                        Notif.show(this, Notif.ID_ALERT, Notif.CH_ALERT, "✅ Відбій тривоги",
                                where + " — відбій о " + Data.hm(end) + dur, false);
                    }
                } else {
                    if (newOn && srcOk && src <= now) e.putLong("alert_since", src);
                    e.apply();
                }
            } catch (Exception ex) {
                st.edit().putString("alert_err", String.valueOf(ex.getMessage())).apply();
            }
        }

        // --- Графік ---
        if (f || now - lastSched >= schedEvery(this)) {
            try {
                Data.fetchSchedule(this);
                lastSched = now;
                st.edit().putString("sched_err", "").apply();
                if (st.getBoolean("tomorrow_new", false)) {
                    st.edit().putBoolean("tomorrow_new", false).putBoolean("sched_changed_flag", false).apply();
                    Notif.show(this, Notif.ID_SCHED, Notif.CH_POWER, "📅 Графік на завтра",
                            "Група " + Data.group(this) + ": " + Data.offTomorrowText(this), false);
                } else if (st.getBoolean("sched_changed_flag", false)) {
                    st.edit().putBoolean("sched_changed_flag", false).apply();
                    Notif.show(this, Notif.ID_SCHED, Notif.CH_POWER, "📅 Графік змінено",
                            "Група " + Data.group(this) + ". " + Data.powerLine(this), false);
                }
            } catch (Exception ex) {
                lastSched = now - schedEvery(this) + 60000; // повтор через хвилину
                st.edit().putString("sched_err", String.valueOf(ex.getMessage())).apply();
            }
        }

        warnCheck();

        // --- Оновлення віджета і сервісного сповіщення ---
        updateWidgetsIfChanged();
    }

    /** Підпис усього, що видно на віджетах: якщо не змінився — перемальовувати не треба. */
    String widgetSig() {
        SharedPreferences st = Data.st(this);
        long now = System.currentTimeMillis();
        long step = Data.countdown(this) || Widgets.hasDial(this) ? 60000L : 1800000L;   // коло показує хвилини   // відлік — щохвилини, інакше — щопівгодини
        return st.getString("alert", "") + st.getLong("alert_since", 0) + "|" + st.getString("today", "")
                + st.getString("tomorrow", "") + st.getString("date_today", "") + "|" + Data.group(this)
                + st.getString("sched_err", "") + "|" + Pal.widget(this).bg + "|" + (now / step) + "|" + st.getLong("alert_checked", 0) / 600000L;
    }

    /** Будильник, що розбудить телефон до наступної перевірки, навіть у глибокому сні. */
    void scheduleWake() {
        android.app.AlarmManager am0 = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
        // Будильник попередження: за 30 хв до найближчого відключення (працює і в режимі сну).
        Data.Power pw = Data.power(this);
        Intent wi = new Intent(this, TickReceiver.class).setAction(ACTION_WARN);
        android.app.PendingIntent wpi = android.app.PendingIntent.getBroadcast(this, 8, wi,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000);
        long nowMs = System.currentTimeMillis();
        boolean warned = Data.st(this).getLong("warned_off", 0) == pw.nextOffAt;
        long at = Long.MAX_VALUE;
        if (pw.nextOffAt - nowMs >= 60000L && pw.now != '2' && !warned && Data.opt(this, "n_outage"))
            at = Math.max(pw.nextOffAt - 30 * 60000L, nowMs + 5000);
        if (pw.nextChangeAt > nowMs && Data.opt(this, "n_switch"))
            at = Math.min(at, pw.nextChangeAt + 20000L);              // трохи після перемикання
        if (at != Long.MAX_VALUE) {
            try { am0.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, wpi); }
            catch (Throwable t) { am0.set(android.app.AlarmManager.RTC_WAKEUP, at, wpi); }
        } else am0.cancel(wpi);

        Intent ti = new Intent(this, TickReceiver.class);
        android.app.PendingIntent tpi = android.app.PendingIntent.getBroadcast(this, 7, ti,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000);
        if (!screenOn && Data.sleepWhenOff(this)) { am0.cancel(tpi); return; }   // спимо до розблокування

        long next = Math.min(lastAlert + alertEvery(this), lastSched + schedEvery(this));
        next = Math.max(next, System.currentTimeMillis() + 15000);
        Intent i = new Intent(this, TickReceiver.class);
        android.app.PendingIntent pi = android.app.PendingIntent.getBroadcast(this, 7, i,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000);
        android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
        try { am.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, next, pi); }
        catch (Throwable t) { am.set(android.app.AlarmManager.RTC_WAKEUP, next, pi); }
    }

    /** Попередження за 30 хв до відключення (з кешованого графіка, без інтернету). */
    void warnCheck() {
        long now = System.currentTimeMillis();
        SharedPreferences st = Data.st(this);
        Data.Power p = Data.power(this);

        // 1) момент перемикання за графіком — лише коли настав очікуваний час зміни (не при правці графіка)
        char prev = st.getString("pw_state", "0").charAt(0);
        long expected = st.getLong("pw_next", 0);
        if (Data.opt(this, "n_switch") && prev != '0' && p.now != '0' && p.now != prev
                && expected > 0 && expected <= now + 60000L && now - expected < 15 * 60000L) {
            if (p.now == '2')
                Notif.show(this, Notif.ID_SWITCH, Notif.CH_POWER, "🕯 Відключення за графіком",
                        "Світла нема" + (p.nextChangeAt > 0 ? " до " + Data.hm(p.nextChangeAt) : "") + " (група " + Data.group(this) + ").", false);
            else
                Notif.show(this, Notif.ID_SWITCH, Notif.CH_POWER, "💡 Світло за графіком",
                        "Увімкнення о " + Data.hm(expected) + (p.nextOffAt > 0 ? ". Наступне відкл. " + Dial.range(p.nextOffAt, p.nextOffEnd) : "") + ".", false);
        }
        st.edit().putString("pw_state", String.valueOf(p.now)).putLong("pw_next", p.nextChangeAt).apply();

        // 2) попередження за 30 хв
        if (!Data.opt(this, "n_outage")) return;
        if (p.nextOffAt <= 0 || p.now == '2') return;
        long left = p.nextOffAt - now;
        if (left < 60000L || left > 31 * 60000L) return;
        if (st.getLong("warned_off", 0) == p.nextOffAt) return;
        st.edit().putLong("warned_off", p.nextOffAt).apply();
        String end = p.nextOffEnd > 0 ? " до " + Data.hm(p.nextOffEnd) : "";
        Notif.show(this, Notif.ID_POWER, Notif.CH_POWER, "⚡ Через " + Math.round(left / 60000.0) + " хв відключення",
                "З " + Data.hm(p.nextOffAt) + end + " (група " + Data.group(this) + ").", false);
    }

    /** Текст постійного сповіщення: якщо сповіщення про тривогу вимкнені — без тривоги, лише світло. */
    String serviceText() {
        // без зворотного відліку — текст змінюється лише при перемиканні світла чи тривоги
        Data.Power p = Data.power(this);
        String pw = p.now == '1' ? "💡 Світло є" + (p.nextOffAt > 0 ? " · відкл. " + Data.hm(p.nextOffAt) : "")
                : p.now == '2' ? "🕯 Світла нема" + (p.nextChangeAt > 0 ? " · до " + Data.hm(p.nextChangeAt) : "")
                : "Графіка на зараз немає";
        String a = Data.st(this).getString("alert", "");
        if (Data.opt(this, "n_alert") && ("A".equals(a) || "P".equals(a))) return Data.alertShort(this) + " · " + pw;
        return pw;
    }

    void updateWidgetsIfChanged() {
        // --- Віджети і сповіщення сервісу — лише коли щось змінилося ---
        String sig = widgetSig();
        if (!sig.equals(lastWidgetSig)) {
            lastWidgetSig = sig;
            Widgets.updateAll(this);
        }
        String nt = serviceText();
        if (!nt.equals(lastNotifText)) {
            lastNotifText = nt;
            try {
                ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                        .notify(Notif.ID_SERVICE, Notif.service(this, nt));
            } catch (Throwable ignored) { }
        }
    }
}
