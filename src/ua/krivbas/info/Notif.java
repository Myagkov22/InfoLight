package ua.krivbas.info;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

/** Канали та сповіщення (канали створюються через рефлексію, бо збирається проти API 23). */
public final class Notif {
    private Notif() {}

    public static final String CH_ALERT = "alerts_msg";
    public static final String CH_POWER = "power";
    public static final String CH_QUIET = "power_quiet";

    /** Зараз тихі години? (налаштування quiet, quiet_from, quiet_to — години) */
    public static boolean quietNow(Context c) {
        if (!Data.opt(c, "quiet")) return false;
        int f = 23, t = 7;
        try { f = Integer.parseInt(Data.cfg(c).getString("quiet_from", "23")); t = Integer.parseInt(Data.cfg(c).getString("quiet_to", "7")); }
        catch (Exception ignored) { }
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return f == t ? false : f < t ? (h >= f && h < t) : (h >= f || h < t);
    }
    public static final String CH_SERVICE = "bg_min";

    public static final int ID_SERVICE = 1, ID_ALERT = 2, ID_POWER = 3, ID_SCHED = 4, ID_SWITCH = 5, ID_EMERG = 6, ID_CHARGE = 7;

    public static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        Class<?> chCls;
        java.lang.reflect.Method create;
        try {
            chCls = Class.forName("android.app.NotificationChannel");
            create = NotificationManager.class.getMethod("createNotificationChannel", chCls);
        } catch (Throwable t) { return; }

        for (String old : new String[]{"alerts", "alerts_msg"})   // тривоги прибрано з застосунку
            try { NotificationManager.class.getMethod("deleteNotificationChannel", String.class).invoke(nm, old); }
            catch (Throwable ignored) { }
        if (false) {
        // старий канал «як будильник» прибираємо (налаштування каналу змінити не можна — лише новий id)
        try { NotificationManager.class.getMethod("deleteNotificationChannel", String.class).invoke(nm, "alerts"); }
        catch (Throwable ignored) { }
        Object a = newChannel(chCls, CH_ALERT, "Повітряні тривоги", 4 /* IMPORTANCE_HIGH */);
        if (a != null) {
            // звичайний звук сповіщення, як у повідомлення
            Uri snd = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
            call(chCls, a, "setSound", new Class<?>[]{Uri.class, AudioAttributes.class}, snd, aa);
            call(chCls, a, "enableVibration", new Class<?>[]{boolean.class}, true);
            call(chCls, a, "setLockscreenVisibility", new Class<?>[]{int.class}, Notification.VISIBILITY_PUBLIC);
            invoke(create, nm, a);
        }
        }
        Object p = newChannel(chCls, CH_POWER, "Світло і графіки", 4);
        if (p != null) invoke(create, nm, p);
        Object q = newChannel(chCls, CH_QUIET, "Світло і графіки — тихі години", 2 /* IMPORTANCE_LOW: без звуку */);
        if (q != null) {
            call(chCls, q, "setSound", new Class<?>[]{Uri.class, AudioAttributes.class}, null, null);
            call(chCls, q, "enableVibration", new Class<?>[]{boolean.class}, false);
            invoke(create, nm, q);
        }
        try { NotificationManager.class.getMethod("deleteNotificationChannel", String.class).invoke(nm, "service"); }
        catch (Throwable ignored) { }
        // з 5.8 постійного сповіщення немає — канал фонової роботи прибираємо
        try { NotificationManager.class.getMethod("deleteNotificationChannel", String.class).invoke(nm, CH_SERVICE); }
        catch (Throwable ignored) { }
    }

    static Object newChannel(Class<?> cls, String id, String name, int imp) {
        try {
            return cls.getConstructor(String.class, CharSequence.class, int.class).newInstance(id, name, imp);
        } catch (Throwable t) { return null; }
    }

    static void call(Class<?> cls, Object o, String m, Class<?>[] types, Object... args) {
        try { cls.getMethod(m, types).invoke(o, args); } catch (Throwable ignored) { }
    }

    static void invoke(java.lang.reflect.Method m, Object target, Object arg) {
        try { m.invoke(target, arg); } catch (Throwable ignored) { }
    }

    static Notification.Builder builder(Context c, String ch) {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                return (Notification.Builder) Notification.Builder.class
                        .getConstructor(Context.class, String.class).newInstance(c, ch);
            } catch (Throwable ignored) { }
        }
        return new Notification.Builder(c);
    }

    static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000 /* IMMUTABLE */);
    }

    /** Постійне тихе сповіщення фонової служби (без заголовка, не звучить, не оновлюється щохвилини). */
    public static Notification service(Context c, String text) {
        Notification.Builder b = builder(c, CH_SERVICE)
                .setSmallIcon(R.drawable.ic_stat_bolt)
                .setContentText(text)
                .setOngoing(true)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setPriority(Notification.PRIORITY_MIN)
                .setContentIntent(openApp(c));
        return b.build();
    }

    public static void show(Context c, int id, String ch, String title, String text, boolean alarm) { show(c, id, ch, 0, title, text, alarm); }

    /** big — картинка-лампочка праворуч у сповіщенні (0 — без неї). */
    public static void show(Context c, int id, String ch, int big, String title, String text, boolean alarm) {
        String key = id == ID_ALERT ? "n_alert" : id == ID_POWER ? "n_outage" : id == ID_SCHED ? "n_sched" : id == ID_SWITCH ? "n_switch" : id == ID_EMERG ? "n_emerg" : id == ID_CHARGE ? "n_charge" : null;
        if (key != null && !Data.opt(c, key)) return;
        boolean quiet = id != 99 && CH_POWER.equals(ch) && quietNow(c);
        if (quiet) ch = CH_QUIET;
        Notification.Builder b = builder(c, ch)
                .setSmallIcon(R.drawable.ic_stat_bolt)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(openApp(c))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setPriority(Notification.PRIORITY_HIGH)
                .setDefaults(quiet ? 0 : Notification.DEFAULT_ALL);
        if (quiet) b.setPriority(Notification.PRIORITY_LOW);
        if (big != 0) try { b.setLargeIcon(android.graphics.BitmapFactory.decodeResource(c.getResources(), big)); } catch (Throwable ignored) { }
        if (alarm) b.setCategory(Notification.CATEGORY_MESSAGE).setColor(Color.rgb(198, 40, 40));
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(id, b.build());
    }
}
