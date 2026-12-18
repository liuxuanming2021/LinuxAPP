package top.nalxer.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 服务端返回自由格式 JSON，统一按需取值，缺字段给默认值。 */
public final class J {
    private J() {}

    public static String s(JSONObject o, String k) { return s(o, k, ""); }
    public static String s(JSONObject o, String k, String def) {
        if (o == null || o.isNull(k)) return def;
        Object v = o.opt(k);
        if (v instanceof String) return (String) v;
        if (v instanceof Number || v instanceof Boolean) return String.valueOf(v);
        return def;
    }

    public static int i(JSONObject o, String k) { return i(o, k, 0); }
    public static int i(JSONObject o, String k, int def) {
        if (o == null || o.isNull(k)) return def;
        Object v = o.opt(k);
        if (v instanceof Number) return ((Number) v).intValue();
        if (v instanceof String) {
            try { return Integer.parseInt(((String) v).trim()); } catch (Exception e) { return def; }
        }
        return def;
    }

    public static double d(JSONObject o, String k) { return d(o, k, 0); }
    public static double d(JSONObject o, String k, double def) {
        if (o == null || o.isNull(k)) return def;
        Object v = o.opt(k);
        if (v instanceof Number) return ((Number) v).doubleValue();
        if (v instanceof String) {
            try { return Double.parseDouble(((String) v).trim()); } catch (Exception e) { return def; }
        }
        return def;
    }

    public static boolean b(JSONObject o, String k) { return b(o, k, false); }
    public static boolean b(JSONObject o, String k, boolean def) {
        if (o == null || o.isNull(k)) return def;
        Object v = o.opt(k);
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Number) return ((Number) v).doubleValue() != 0;
        if (v instanceof String) return "1".equals(v) || "true".equalsIgnoreCase((String) v);
        return def;
    }

    public static JSONObject m(JSONObject o, String k) {
        if (o == null) return new JSONObject();
        JSONObject r = o.optJSONObject(k);
        return r == null ? new JSONObject() : r;
    }

    public static JSONArray arr(JSONObject o, String k) {
        if (o == null) return new JSONArray();
        JSONArray r = o.optJSONArray(k);
        return r == null ? new JSONArray() : r;
    }

    public static List<JSONObject> a(JSONObject o, String k) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray a = arr(o, k);
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null) out.add(x);
        }
        return out;
    }

    public static JSONObject obj(Object... kv) {
        JSONObject o = new JSONObject();
        try {
            for (int i = 0; i + 1 < kv.length; i += 2) o.put(String.valueOf(kv[i]), kv[i + 1]);
        } catch (Exception ignore) {}
        return o;
    }

    public static String plain(String s) {
        if (s == null) return "";
        if (s.indexOf('\u00a7') < 0) return s;
        StringBuilder sb = new StringBuilder();
        boolean skip = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (skip) { skip = false; continue; }
            if (c == '\u00a7') { skip = true; continue; }
            sb.append(c);
        }
        return sb.toString();
    }
}
