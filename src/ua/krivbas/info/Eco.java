package ua.krivbas.info;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.Random;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** EcoFlow через офіційний Developer API (api-e.ecoflow.com). */
public final class Eco {
    private Eco() {}

    public static String access(Context c) { return Data.cfg(c).getString("ef_access", "").trim(); }
    public static String secret(Context c) { return Data.cfg(c).getString("ef_secret", "").trim(); }
    public static String sn(Context c) { return Data.cfg(c).getString("ef_sn", "").trim(); }
    public static String host(Context c) { return Data.cfg(c).getString("ef_host", "https://api-e.ecoflow.com").trim(); }
    public static boolean enabled(Context c) { return access(c).length() > 0 && secret(c).length() > 0; }

    static String hmac(String key, String msg) throws Exception {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(key.getBytes("UTF-8"), "HmacSHA256"));
        byte[] b = m.doFinal(msg.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format(Locale.US, "%02x", x));
        return sb.toString();
    }

    /** GET з підписом. query — відсортовані параметри "a=1&b=2" або "". */
    static JSONObject call(Context c, String path, String query) throws Exception {
        String nonce = String.valueOf(100000 + new Random().nextInt(900000));
        String ts = String.valueOf(System.currentTimeMillis());
        String base = (query.length() > 0 ? query + "&" : "") + "accessKey=" + access(c) + "&nonce=" + nonce + "&timestamp=" + ts;
        String sign = hmac(secret(c), base);
        HttpURLConnection con = (HttpURLConnection) new URL(host(c) + path + (query.length() > 0 ? "?" + query : "")).openConnection();
        con.setConnectTimeout(15000);
        con.setReadTimeout(20000);
        con.setRequestProperty("accessKey", access(c));
        con.setRequestProperty("nonce", nonce);
        con.setRequestProperty("timestamp", ts);
        con.setRequestProperty("sign", sign);
        int code = con.getResponseCode();
        java.io.InputStream in = code < 400 ? con.getInputStream() : con.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) {
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            char[] buf = new char[8192]; int n;
            while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
            r.close();
        }
        con.disconnect();
        if (code != 200) throw new Exception("EcoFlow HTTP " + code);
        JSONObject j = new JSONObject(sb.toString());
        String rc = j.optString("code", "");
        if (!"0".equals(rc)) throw new Exception("EcoFlow: " + j.optString("message", "код " + rc));
        return j;
    }

    static double pick(JSONObject d, String... keys) {
        for (String k : keys) if (d.has(k) && !d.isNull(k)) {
            double v = d.optDouble(k, Double.NaN);
            if (!Double.isNaN(v)) return v;
        }
        return Double.NaN;
    }

    public static void fetch(Context c) throws Exception {
        String s = sn(c);
        SharedPreferences.Editor cfg = Data.cfg(c).edit();
        if (s.length() == 0) {
            JSONArray list = call(c, "/iot-open/sign/device/list", "").optJSONArray("data");
            if (list == null || list.length() == 0) throw new Exception("EcoFlow: пристроїв не знайдено");
            JSONObject d0 = list.getJSONObject(0);
            s = d0.optString("sn");
            cfg.putString("ef_sn", s).apply();
            Data.st(c).edit().putString("ef_name", d0.optString("productName", d0.optString("deviceName", ""))).apply();
        }
        JSONObject d = call(c, "/iot-open/sign/device/quota/all", "sn=" + s).optJSONObject("data");
        if (d == null) throw new Exception("EcoFlow: порожня відповідь");

        double soc = pick(d, "pd.soc", "bms_emsStatus.lcdShowSoc", "bms_bmsStatus.soc", "cmsBattSoc", "bmsBattSoc", "soc", "ems.lcdShowSoc");
        double in = pick(d, "pd.wattsInSum", "inv.inputWatts", "powInSumW", "pd.inputWatts", "inputWatts");
        double out = pick(d, "pd.wattsOutSum", "inv.outputWatts", "powOutSumW", "pd.outputWatts", "outputWatts");
        double dsg = pick(d, "bms_emsStatus.dsgRemainTime", "ems.dsgRemainTime", "cmsDsgRemTime", "pd.remainTime");
        double chg = pick(d, "bms_emsStatus.chgRemainTime", "ems.chgRemainTime", "cmsChgRemTime");
        double acIn = pick(d, "inv.acInVol", "inv.acInVolt", "plugInInfoAcInVol");

        // Резерв: оцінка за залишковою ємністю батареї (мА·год × В)
        double remCap = pick(d, "bms_bmsStatus.remainCap", "bms_emsStatus.remainCap");
        double vol = pick(d, "bms_bmsStatus.vol");
        double wh = (!Double.isNaN(remCap) && !Double.isNaN(vol)) ? remCap * vol / 1e6 : Double.NaN;
        if ((Double.isNaN(dsg) || dsg <= 0 || dsg >= 5999) && !Double.isNaN(wh) && !Double.isNaN(out) && out > 5) {
            dsg = wh / out * 60.0;
        }
        SharedPreferences st = Data.st(c);
        st.edit()
            .putFloat("ef_soc", (float) soc)
            .putFloat("ef_in", (float) in)
            .putFloat("ef_out", (float) out)
            .putFloat("ef_dsg", (float) dsg)
            .putFloat("ef_chg", (float) chg)
            .putFloat("ef_acin", (float) acIn)
            .putBoolean("ef_online", true)
            .putLong("ef_updated", System.currentTimeMillis())
            .putString("ef_err", "")
            .apply();
    }

    static String dur(double min) {
        if (Double.isNaN(min) || min <= 0 || min >= 5999) return null;
        int m = (int) Math.round(min);
        int h = m / 60;
        return h > 0 ? h + " год " + (m % 60) + " хв" : m + " хв";
    }

    public static String line(Context c) {
        if (!enabled(c)) return null;
        SharedPreferences st = Data.st(c);
        if (st.getLong("ef_updated", 0) == 0) {
            String e = st.getString("ef_err", "");
            return "🔋 EcoFlow: " + (e.length() > 0 ? e : "завантаження…");
        }
        float soc = st.getFloat("ef_soc", Float.NaN), in = st.getFloat("ef_in", Float.NaN), out = st.getFloat("ef_out", Float.NaN);
        StringBuilder sb = new StringBuilder("🔋 ");
        sb.append(Float.isNaN(soc) ? "?" : String.valueOf(Math.round(soc))).append("%");
        if (!Float.isNaN(out)) sb.append(" · ⬇").append(Math.round(out)).append(" Вт");
        if (!Float.isNaN(in)) sb.append(" · ⬆").append(Math.round(in)).append(" Вт");
        boolean charging = !Float.isNaN(in) && !Float.isNaN(out) && in > out + 5;
        String t = charging ? dur(st.getFloat("ef_chg", Float.NaN)) : dur(st.getFloat("ef_dsg", Float.NaN));
        if (charging) sb.append(t != null ? " · до 100% " + t : " · заряджається");
        else if (t != null) sb.append(" · вистачить ~").append(t);
        else if (!Float.isNaN(out) && out <= 5) sb.append(" · без навантаження");
        return sb.toString();
    }

    public static String shortLine(Context c) {
        if (!enabled(c)) return null;
        SharedPreferences st = Data.st(c);
        float soc = st.getFloat("ef_soc", Float.NaN);
        if (st.getLong("ef_updated", 0) == 0 || Float.isNaN(soc)) return "🔋 …";
        float in = st.getFloat("ef_in", Float.NaN), out = st.getFloat("ef_out", Float.NaN);
        boolean charging = !Float.isNaN(in) && !Float.isNaN(out) && in > out + 5;
        String t = charging ? null : dur(st.getFloat("ef_dsg", Float.NaN));
        return (charging ? "⚡" : "🔋") + Math.round(soc) + "%" + (t != null ? " ~" + t.replace(" год ", "г").replace(" хв", "х") : "");
    }
}
