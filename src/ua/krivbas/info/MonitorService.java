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
    static final long TICK_MS = 30000;              // крок циклу, поки телефон не спить

    /** Інтервал перевірки тривоги залежно від режиму. */
    static long alertEvery(Context c) {
        String m = Data.updMode(c);
        if ("fast".equals(m)) return Data.token(c).length() > 0 ? 30000 : 60000;
        if ("normal".equals(m)) return 60000;
        return 120000;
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
        // Коли екран вмикається — одразу оновити віджети (позначка «зараз», відлік).
        screenRx = new android.content.BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (h != null) h.post(new Runnable() { public void run() { lastWidgetSig = ""; tick(); } });
            }
        };
        registerReceiver(screenRx, new android.content.IntentFilter(Intent.ACTION_SCREEN_ON));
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
        startForeground(Notif.ID_SERVICE, Notif.service(this, Data.alertLine(this)));
        String act = intent == null ? null : intent.getAction();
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

        // --- Тривога ---
        long alertEvery = alertEvery(this);
        if (f || now - lastAlert >= alertEvery - 1000) {
            lastAlert = now;
            try {
                String nw = Data.fetchAlert(this);
                String old = st.getString("alert", "");
                boolean oldOn = "A".equals(old) || "P".equals(old);
                boolean newOn = "A".equals(nw) || "P".equals(nw);
                SharedPreferences.Editor e = st.edit().putString("alert", nw).putString("alert_err", "");
                if (newOn && !oldOn) {
                    e.putLong("alert_since", now).apply();
                    String where = Data.alertWhere(this, false);
                    Notif.show(this, Notif.ID_ALERT, Notif.CH_ALERT,
                            "A".equals(nw) ? "🚨 ПОВІТРЯНА ТРИВОГА" : "⚠️ Часткова тривога",
                            where + " — " + Data.hm(now) + ". Негайно пройдіть в укриття!", true);
                } else if (!newOn && oldOn) {
                    long since = st.getLong("alert_since", 0);
                    e.putLong("alert_since", 0).apply();
                    String dur = since > 0 ? " (тривала " + ((now - since) / 60000) + " хв)" : "";
                    Notif.show(this, Notif.ID_ALERT, Notif.CH_POWER, "✅ Відбій тривоги",
                            "Відбій о " + Data.hm(now) + dur, false);
                } else {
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
                            "Опубліковано графік на завтра для групи " + Data.group(this) + ". Відкрийте, щоб переглянути.", false);
                } else if (st.getBoolean("sched_changed_flag", false)) {
                    st.edit().putBoolean("sched_changed_flag", false).apply();
                    Notif.show(this, Notif.ID_SCHED, Notif.CH_POWER, "📅 Графік змінено",
                            "ДТЕК оновив графік для групи " + Data.group(this) + ". " + Data.powerLine(this), false);
                }
            } catch (Exception ex) {
                lastSched = now - schedEvery(this) + 60000; // повтор через хвилину
                st.edit().putString("sched_err", String.valueOf(ex.getMessage())).apply();
            }
        }

        // --- Попередження за 30 хв до відключення ---
        Data.Power p = Data.power(this);
        if (p.nextOffAt > 0) {
            long left = p.nextOffAt - now;
            if (left > 0 && left <= 31 * 60000L && st.getLong("warned_off", 0) != p.nextOffAt) {
                st.edit().putLong("warned_off", p.nextOffAt).apply();
                Notif.show(this, Notif.ID_POWER, Notif.CH_POWER, "⚡ Через " + Math.max(1, left / 60000) + " хв відключення",
                        "За графіком о " + Data.hm(p.nextOffAt) + " (група " + Data.group(this) + "). Зарядіть телефон і павербанк.", false);
            }
        }

        // --- Оновлення віджета і сервісного сповіщення ---
        // --- Віджети і сповіщення сервісу — лише коли щось змінилося ---
        String sig = widgetSig();
        if (!sig.equals(lastWidgetSig)) {
            lastWidgetSig = sig;
            Widgets.updateAll(this);
        }
        String nt = Data.alertLine(this);
        if (!nt.equals(lastNotifText)) {
            lastNotifText = nt;
            try {
                ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                        .notify(Notif.ID_SERVICE, Notif.service(this, nt));
            } catch (Throwable ignored) { }
        }
    }

    /** Підпис усього, що видно на віджетах: якщо не змінився — перемальовувати не треба. */
    String widgetSig() {
        SharedPreferences st = Data.st(this);
        long now = System.currentTimeMillis();
        long step = Data.countdown(this) ? 60000L : 1800000L;   // відлік — щохвилини, інакше — щопівгодини
        return st.getString("alert", "") + st.getLong("alert_since", 0) + "|" + st.getString("today", "")
                + st.getString("tomorrow", "") + st.getString("date_today", "") + "|" + Data.group(this)
                + st.getString("sched_err", "") + "|" + (now / step) + "|" + st.getLong("alert_checked", 0) / 600000L;
    }

    /** Будильник, що розбудить телефон до наступної перевірки, навіть у глибокому сні. */
    void scheduleWake() {
        long next = Math.min(lastAlert + alertEvery(this), lastSched + schedEvery(this));
        next = Math.max(next, System.currentTimeMillis() + 15000);
        Intent i = new Intent(this, TickReceiver.class);
        android.app.PendingIntent pi = android.app.PendingIntent.getBroadcast(this, 7, i,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000);
        android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
        try { am.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, next, pi); }
        catch (Throwable t) { am.set(android.app.AlarmManager.RTC_WAKEUP, next, pi); }
    }
}
