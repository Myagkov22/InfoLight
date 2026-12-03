package ua.krivbas.info;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.PowerManager;

/**
 * Фонова робота без постійної служби і без постійного сповіщення (з 5.8).
 * Усе запускає будильник → {@link TickReceiver} → короткий прохід у фоновому потоці:
 *  • кожні 30 хв — перевірка графіка (будить телефон; у режимі «лише при розблокуванні» — не будить);
 *  • точно за 30 хв до відключення і в момент перемикання — сповіщення з кешованого графіка;
 *  • щохвилини, поки телефон не спить, — перемальовування кола / відліку (не будить телефон).
 */
public final class MonitorService {
    private MonitorService() {}

    public static final String ACTION_REFRESH = "ua.krivbas.info.REFRESH";
    public static final String ACTION_TICK = "ua.krivbas.info.TICK";
    public static final String ACTION_WARN = "ua.krivbas.info.WARN";
    public static final String ACTION_MINUTE = "ua.krivbas.info.MINUTE";

    static final long SCHED_EVERY = 30 * 60000L;

    private static final java.util.concurrent.ExecutorService EXEC = java.util.concurrent.Executors.newSingleThreadExecutor();
    private static String lastWidgetSig = "";

    public static void start(Context c, boolean refresh) { start(c, refresh ? ACTION_REFRESH : ACTION_TICK); }

    /** Запустити прохід (через TickReceiver — щоб робота йшла у фоні з goAsync). */
    public static void start(Context c, String action) {
        try { c.sendBroadcast(new Intent(c, TickReceiver.class).setAction(action == null ? ACTION_TICK : action)); }
        catch (Throwable ignored) { }
    }

    /** Викликається з TickReceiver: виконати прохід у фоновому потоці й завершити broadcast. */
    static void handle(Context ctx, final String action, final BroadcastReceiver.PendingResult pr) {
        final Context c = ctx.getApplicationContext();
        EXEC.execute(new Runnable() { public void run() {
            try { runPass(c, action); } catch (Throwable ignored) { }
            try { scheduleWake(c); } catch (Throwable ignored) { }
            if (pr != null) try { pr.finish(); } catch (Throwable ignored) { }
        }});
    }

    static boolean screenOn(Context c) {
        try { return ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isInteractive(); }
        catch (Throwable t) { return true; }
    }

    static void runPass(Context c, String action) {
        Notif.ensureChannels(c);
        // прибрати старе постійне сповіщення (від версій до 5.8)
        try { ((android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(Notif.ID_SERVICE); }
        catch (Throwable ignored) { }
        if (ACTION_REFRESH.equals(action)) lastWidgetSig = "";
        if (!ACTION_WARN.equals(action)) maybeFetch(c, ACTION_REFRESH.equals(action));
        warnCheck(c);
        updateWidgetsIfChanged(c);
    }

    /** Перевірка графіка, якщо настав час (або примусово). */
    static void maybeFetch(Context c, boolean force) {
        SharedPreferences st = Data.st(c);
        long now = System.currentTimeMillis();
        if (!force && now < st.getLong("sched_next", 0)) return;
        if (!force && !screenOn(c) && Data.sleepWhenOff(c)) return;   // режим «лише при розблокуванні»
        try {
            Data.fetchSchedule(c);
            st.edit().putString("sched_err", "").putLong("sched_next", now + SCHED_EVERY).apply();
            if (st.getBoolean("emergency_new", false)) {
                st.edit().putBoolean("emergency_new", false).apply();
                Notif.show(c, Notif.ID_EMERG, Notif.CH_POWER, "⚠ Екстрені відключення",
                        Data.regionName(c) + ": діють екстрені відключення — графік черги " + Data.group(c) + " зараз може не діяти.", false);
            }
            if (st.getBoolean("tomorrow_new", false)) {
                st.edit().putBoolean("tomorrow_new", false).putBoolean("sched_changed_flag", false).apply();
                Notif.show(c, Notif.ID_SCHED, Notif.CH_POWER, "📅 Графік на завтра",
                        "Група " + Data.group(c) + ": " + Data.offTomorrowText(c), false);
            } else if (st.getBoolean("sched_changed_flag", false)) {
                st.edit().putBoolean("sched_changed_flag", false).apply();
                String diff = st.getString("sched_diff", "");
                Notif.show(c, Notif.ID_SCHED, Notif.CH_POWER, "📅 Графік змінено",
                        "Група " + Data.group(c) + ": " + (diff.length() > 0 ? diff + "." : Data.noIcon(Data.powerLine(c))), false);
            }
        } catch (Exception ex) {
            st.edit().putString("sched_err", Data.errText(ex)).putLong("sched_next", now + 2 * 60000L).apply();   // повтор через 2 хв
        }
    }

    /** Підпис усього, що видно на віджетах: якщо не змінився — перемальовувати не треба. */
    static String widgetSig(Context c) {
        SharedPreferences st = Data.st(c);
        long now = System.currentTimeMillis();
        long step = minuteTicks(c) ? 60000L : 1800000L;
        return st.getString("today", "") + st.getString("tomorrow", "") + st.getString("date_today", "") + "|" + Data.group(c)
                + st.getString("sched_err", "") + st.getBoolean("emergency", false) + st.getString("sched_src", "") + "|"
                + Pal.widget(c).bg + "|" + (now / step) + "|" + st.getLong("sched_updated", 0);
    }

    /** Чи потрібне щохвилинне оновлення віджетів (коло показує хвилини, або обрано відлік). */
    static boolean minuteTicks(Context c) { return Data.countdown(c) || Widgets.hasDial(c); }

    static void updateWidgetsIfChanged(Context c) {
        String sig = widgetSig(c);
        if (!sig.equals(lastWidgetSig)) {
            lastWidgetSig = sig;
            Widgets.updateAll(c);
        }
    }

    static PendingIntent pi(Context c, int code, String action) {
        return PendingIntent.getBroadcast(c, code, new Intent(c, TickReceiver.class).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000 /* IMMUTABLE */);
    }

    static void exact(AlarmManager am, int type, long at, PendingIntent p) {
        try { am.setExactAndAllowWhileIdle(type, at, p); }
        catch (Throwable t) { am.set(type, at, p); }
    }

    /** Будильники: попередження/перемикання, перевірка графіка, щохвилинне перемальовування. */
    static void scheduleWake(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        long now = System.currentTimeMillis();
        SharedPreferences st = Data.st(c);

        // 1) Попередження за 30 хв і момент перемикання — будить телефон, працює без інтернету.
        Data.Power pw = Data.power(c);
        PendingIntent wpi = pi(c, 8, ACTION_WARN);
        boolean warned = st.getLong("warned_off", 0) == pw.nextOffAt;
        long at = Long.MAX_VALUE;
        boolean chargeDue = Data.opt(c, "n_charge") && st.getLong("charge_warned", 0) != pw.nextOffAt;
        if (pw.nextOffAt - now >= 60000L && pw.now != '2' && ((!warned && Data.opt(c, "n_outage")) || chargeDue))
            at = Math.max(pw.nextOffAt - 30 * 60000L, now + 5000);
        if (pw.nextChangeAt > now)
            at = Math.min(at, pw.nextChangeAt + 20000L);              // трохи після перемикання (і віджети перемалювати)
        if (at != Long.MAX_VALUE) exact(am, AlarmManager.RTC_WAKEUP, at, wpi);
        else am.cancel(wpi);

        // 2) Перевірка графіка кожні 30 хв.
        PendingIntent tpi = pi(c, 7, ACTION_TICK);
        long next = Math.max(st.getLong("sched_next", 0), now + 15000);
        if (Data.sleepWhenOff(c)) {
            // не будимо телефон: спрацює, щойно він прокинеться (увімкнення екрана); поки екран вимкнений — не частіше ніж раз на 5 хв
            if (!screenOn(c)) next = Math.max(next, now + 5 * 60000L);
            am.setExact(AlarmManager.RTC, next, tpi);
        } else exact(am, AlarmManager.RTC_WAKEUP, next, tpi);

        // 3) Щохвилини — коло/відлік; не будить телефон (поки екран вимкнений, чекає).
        PendingIntent mpi = pi(c, 9, ACTION_MINUTE);
        if (minuteTicks(c)) am.setExact(AlarmManager.RTC, (now / 60000L + 1) * 60000L + 1000, mpi);
        else am.cancel(mpi);
    }

    /** Попередження за 30 хв до відключення і момент перемикання (з кешованого графіка, без інтернету). */
    static void warnCheck(Context c) {
        long now = System.currentTimeMillis();
        SharedPreferences st = Data.st(c);
        Data.Power p = Data.power(c);

        // 1) момент перемикання за графіком — лише коли настав очікуваний час зміни (не при правці графіка)
        char prev = st.getString("pw_state", "0").charAt(0);
        long expected = st.getLong("pw_next", 0);
        if (Data.opt(c, "n_switch") && prev != '0' && p.now != '0' && p.now != prev
                && expected > 0 && expected <= now + 60000L && now - expected < 15 * 60000L) {
            if (p.now == '2')
                Notif.show(c, Notif.ID_SWITCH, Notif.CH_POWER, R.drawable.ic_bulb_off, "Відключення за графіком",
                        "Світла нема" + (p.nextChangeAt > 0 ? " до " + Data.hm(p.nextChangeAt) : "") + " (група " + Data.group(c) + ").", false);
            else
                Notif.show(c, Notif.ID_SWITCH, Notif.CH_POWER, R.drawable.ic_bulb_on, "Світло за графіком",
                        "Увімкнення о " + Data.hm(expected) + (p.nextOffAt > 0 ? ". Наступне відкл. " + Dial.range(p.nextOffAt, p.nextOffEnd) : "") + ".", false);
        }
        st.edit().putString("pw_state", String.valueOf(p.now)).putLong("pw_next", p.nextChangeAt).apply();

        // 2) попередження за 30 хв (і нагадування зарядитися)
        if (p.nextOffAt <= 0 || p.now == '2') return;
        long left = p.nextOffAt - now;
        if (left < 60000L || left > 31 * 60000L) return;
        chargeCheck(c, p, left);
        if (!Data.opt(c, "n_outage")) return;
        if (st.getLong("warned_off", 0) == p.nextOffAt) return;
        st.edit().putLong("warned_off", p.nextOffAt).apply();
        String end = p.nextOffEnd > 0 ? " до " + Data.hm(p.nextOffEnd) : "";
        Notif.show(c, Notif.ID_POWER, Notif.CH_POWER, "⚡ Через " + Math.round(left / 60000.0) + " хв відключення",
                "З " + Data.hm(p.nextOffAt) + end + " (група " + Data.group(c) + ").", false);
    }

    /** Мало заряду перед відключенням і телефон не заряджається — нагадати. */
    static void chargeCheck(Context c, Data.Power p, long left) {
        if (!Data.opt(c, "n_charge")) return;
        SharedPreferences st = Data.st(c);
        if (st.getLong("charge_warned", 0) == p.nextOffAt) return;
        int lvl = -1; boolean charging = false;
        try {
            android.os.BatteryManager bm = (android.os.BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
            lvl = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
            charging = bm.isCharging();
        } catch (Throwable ignored) { }
        st.edit().putLong("charge_warned", p.nextOffAt).apply();
        int lim = 50;
        try { lim = Integer.parseInt(Data.cfg(c).getString("charge_min", "50")); } catch (Exception ignored) { }
        if (lvl < 0 || lvl >= lim || charging) return;
        String dur = p.nextOffEnd > p.nextOffAt ? " на " + MainActivity.fmtH((p.nextOffEnd - p.nextOffAt) / 3600000.0) : "";
        Notif.show(c, Notif.ID_CHARGE, Notif.CH_POWER, "🔋 Постав телефон на зарядку",
                "Через " + Math.round(left / 60000.0) + " хв без світла" + dur
                        + (p.nextOffEnd > 0 ? " (до " + Data.hm(p.nextOffEnd) + ")" : "") + ". Заряд " + lvl + "%.", false);
    }
}
