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

    static final long TICK_MS = 30000;              // крок циклу
    static final long ALERT_TOKEN_MS = 30000;       // з токеном alerts.in.ua
    static final long ALERT_FREE_MS = 60000;        // без токена (ubilling, рівень області)
    static final long SCHED_MS = 10 * 60000;
    static final long WEATHER_MS = 30 * 60000;

    private HandlerThread thread;
    private Handler h;
    private PowerManager.WakeLock wl;
    private long lastAlert, lastSched, lastWeather, lastEco;
    static final long ECO_MS = 2 * 60000;
    private volatile boolean force;

    public static void start(Context c, boolean refresh) {
        Intent i = new Intent(c, MonitorService.class);
        if (refresh) i.setAction(ACTION_REFRESH);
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
        if (intent != null && ACTION_REFRESH.equals(intent.getAction())) {
            force = true;
            if (h != null) { h.removeCallbacks(loop); h.post(loop); }
        }
        if (h != null) h.post(new Runnable() { public void run() { applyWakeLock(); } });
        return START_STICKY;
    }

    @Override public void onDestroy() {
        if (h != null) h.removeCallbacksAndMessages(null);
        if (thread != null) thread.quitSafely();
        if (wl != null && wl.isHeld()) wl.release();
        super.onDestroy();
    }

    private final Runnable loop = new Runnable() {
        public void run() {
            try { tick(); } catch (Throwable ignored) { }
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
        long alertEvery = Data.token(this).length() > 0 ? ALERT_TOKEN_MS : ALERT_FREE_MS;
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
        if (f || now - lastSched >= SCHED_MS) {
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
                lastSched = now - SCHED_MS + 60000; // повтор через хвилину
                st.edit().putString("sched_err", String.valueOf(ex.getMessage())).apply();
            }
        }

        // --- Погода ---
        if (f || now - lastWeather >= WEATHER_MS) {
            try {
                Data.fetchWeather(this);
                lastWeather = now;
            } catch (Exception ex) {
                lastWeather = now - WEATHER_MS + 5 * 60000;
            }
        }

        // --- EcoFlow ---
        if (Eco.enabled(this) && (f || now - lastEco >= ECO_MS)) {
            lastEco = now;
            try {
                Eco.fetch(this);
                float soc = st.getFloat("ef_soc", Float.NaN);
                if (!Float.isNaN(soc)) {
                    int lvl = soc <= 10 ? 10 : soc <= 20 ? 20 : 0;
                    int warned = st.getInt("ef_warned", 0);
                    if (lvl > 0 && (warned == 0 || lvl < warned)) {
                        st.edit().putInt("ef_warned", lvl).apply();
                        Notif.show(this, 5, Notif.CH_POWER, "🪫 EcoFlow: заряд " + Math.round(soc) + "%",
                                Eco.line(this), false);
                    } else if (soc >= 30 && warned != 0) {
                        st.edit().putInt("ef_warned", 0).apply();
                    }
                }
            } catch (Exception ex) {
                st.edit().putString("ef_err", String.valueOf(ex.getMessage())).apply();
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
        InfoWidget.updateAll(this);
        try {
            ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                    .notify(Notif.ID_SERVICE, Notif.service(this, Data.alertLine(this)));
        } catch (Throwable ignored) { }
    }
}
