package top.nalxer.app;

import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;

/** 与 LinuxAPP 插件通信：RSA-2048 握手换取 AES-256-GCM 会话密钥，之后请求/响应体加密。 */
public final class Api {
    public static final String APP_VERSION = "26.13.95";
    public static final String CLIENT = "LinuxAPP-Android";

    public static String base = "https://api.nalxer.top:28072";
    public static String token = null;
    private static PrivateKey privKey;
    private static SecretKeySpec aesKey;
    private static String sessionId;

    private Api() {}

    public static class ApiError extends Exception {
        public final int status;
        public final String code;
        public ApiError(int status, String code, String msg) { super(msg); this.status = status; this.code = code == null ? "" : code; }
    }

    public static void resetSession() { aesKey = null; sessionId = null; }

    /** 当前是否已经完成 RSA 握手并持有 AES-256-GCM 会话密钥。 */
    public static boolean isEncrypted() { return aesKey != null && sessionId != null; }

    public static synchronized void handshake() throws Exception {
        if (privKey == null) {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(2048, new SecureRandom());
            KeyPair kp = g.generateKeyPair();
            privKey = kp.getPrivate();
            pubSpki = Base64.encodeToString(kp.getPublic().getEncoded(), Base64.NO_WRAP);
        }
        byte[] sidBytes = new byte[8];
        new SecureRandom().nextBytes(sidBytes);
        StringBuilder sid = new StringBuilder();
        for (byte b : sidBytes) sid.append(String.format("%02x", b));
        sessionId = sid.toString();
        JSONObject payload = J.obj("id", sessionId, "pub", pubSpki);
        byte[] data = rawRequest("/api/session", "POST", payload.toString().getBytes(StandardCharsets.UTF_8), false, false);
        JSONObject obj = new JSONObject(new String(data, StandardCharsets.UTF_8));
        String keyB64 = obj.optString("key", "");
        if (keyB64.isEmpty()) throw new ApiError(0, "crypto", "服务端没有返回会话密钥");
        byte[] wrapped = Base64.decode(keyB64, Base64.DEFAULT);
        Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
        OAEPParameterSpec spec = new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);
        rsa.init(Cipher.DECRYPT_MODE, privKey, spec);
        byte[] plain = rsa.doFinal(wrapped);
        aesKey = new SecretKeySpec(plain, "AES");
    }
    private static String pubSpki;

    public static JSONObject get(String path) throws Exception { return call(path, "GET", null); }
    public static JSONObject post(String path, JSONObject body) throws Exception { return call(path, "POST", body); }

    private static JSONObject call(String path, String method, JSONObject body) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                if (aesKey == null || sessionId == null) handshake();
                boolean enc = aesKey != null && sessionId != null;
                byte[] payload = body == null ? null : body.toString().getBytes(StandardCharsets.UTF_8);
                byte[] data = rawRequest(path, method, payload, enc, true);
                String text = new String(data, StandardCharsets.UTF_8);
                JSONObject obj = new JSONObject(text);
                if ("session_expired".equals(obj.optString("code")) && attempt == 0) {
                    aesKey = null; sessionId = null;
                    continue;
                }
                return obj;
            } catch (ApiError e) {
                last = e;
                if (e.status == 409 && attempt == 0) { aesKey = null; sessionId = null; try { handshake(); } catch (Exception ignore) {} continue; }
                break;
            } catch (Exception e) {
                last = e;
                break;
            }
        }
        if (last instanceof ApiError) throw last;
        throw last == null ? new Exception("网络不通") : last;
    }

    private static byte[] rawRequest(String path, String method, byte[] json, boolean encrypted, boolean auth) throws Exception {
        URL url = new URL(base.endsWith("/") ? base.substring(0, base.length() - 1) + path : base + path);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(12000);
        conn.setReadTimeout(16000);
        conn.setRequestMethod(method);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("X-Client", CLIENT);
        conn.setRequestProperty("X-App-Version", APP_VERSION);
        if (auth && token != null) conn.setRequestProperty("Authorization", "Bearer " + token);
        conn.setInstanceFollowRedirects(false);
        if (!encrypted) conn.setRequestProperty("X-No-Enc", "1");
        if (json != null) {
            if (encrypted && aesKey != null && sessionId != null) {
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                byte[] nonce = new byte[12];
                new SecureRandom().nextBytes(nonce);
                c.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(128, nonce));
                byte[] out = c.doFinal(json);
                byte[] combined = new byte[nonce.length + out.length];
                System.arraycopy(nonce, 0, combined, 0, nonce.length);
                System.arraycopy(out, 0, combined, nonce.length, out.length);
                conn.setRequestProperty("X-Enc", "1");
                conn.setRequestProperty("X-Session", sessionId);
                conn.setDoOutput(true);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(Base64.encodeToString(combined, Base64.NO_WRAP).getBytes(StandardCharsets.UTF_8));
                }
            } else {
                conn.setDoOutput(true);
                try (OutputStream os = conn.getOutputStream()) { os.write(json); }
            }
        }
        int code = conn.getResponseCode();
        InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        byte[] data = is == null ? new byte[0] : readAll(is);
        String encResp = conn.getHeaderField("X-Enc");
        boolean respEncrypted = "1".equals(encResp);
        if (respEncrypted) {
            if (aesKey == null || data.length == 0) data = new byte[0];
            else {
                byte[] raw = Base64.decode(new String(data, StandardCharsets.UTF_8), Base64.DEFAULT);
                if (raw.length < 28) throw new ApiError(0, "crypto", "响应解密失败");
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(128, raw, 0, 12));
                data = c.doFinal(raw, 12, raw.length - 12);
            }
        }
        if (code >= 400) {
            String msg = "HTTP " + code;
            String ec = "";
            try {
                JSONObject o = new JSONObject(new String(data, StandardCharsets.UTF_8));
                if (o.has("message") && !o.optString("message").isEmpty()) msg = o.optString("message");
                ec = o.optString("code", "");
            } catch (Exception ignore) {}
            throw new ApiError(code, ec, msg);
        }
        return data;
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        try (InputStream is = in) {
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    public static String zh(Throwable e) {
        if (e == null) return "网络不通";
        if (e instanceof ApiError) {
            ApiError a = (ApiError) e;
            String m = a.getMessage() == null ? "" : a.getMessage();
            if (a.status == 0 || m.startsWith("HTTP") || m.equals("网络不通")) return m.isEmpty() ? "网络不通" : m;
            if (a.status == 401) return m.isEmpty() ? "登录已过期，请重新登录" : m;
            if (a.status == 403 && m.isEmpty()) return "没有权限";
            return m;
        }
        String m = e.getMessage() == null ? "" : e.getMessage();
        String low = m.toLowerCase();
        if (low.contains("timeout") || low.contains("timed out")) return "请求超时：服务器没有响应（可能正在重启或网络不通），过一会儿再试";
        if (low.contains("unknownhost") || low.contains("nodename") || low.contains("name or service")) return "找不到这个服务器地址：检查地址里的域名 / IP 有没有写错";
        if (low.contains("refused") || low.contains("failed to connect")) return "连不上服务器：端口没开、被防火墙拦了，或者插件没启动";
        if (low.contains("ssl") || low.contains("certificate") || low.contains("tls")) return "安全连接失败（SSL / 证书问题）：确认地址是 https、端口对，服务器证书没过期；如果服务器正在重启，等它起来再试";
        return m.isEmpty() ? "网络不通" : m;
    }

    /** 测试连接：明文 GET /api/health，返回描述文本。 */
    public static String testHealth(String baseUrl) {
        try {
            String u = baseUrl.endsWith("/") ? baseUrl + "api/health" : baseUrl + "/api/health";
            HttpURLConnection conn = (HttpURLConnection) new URL(u).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("X-No-Enc", "1");
            int code = conn.getResponseCode();
            InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String text = is == null ? "" : new String(readAll(is), StandardCharsets.UTF_8);
            if (code == 200) {
                JSONObject o = new JSONObject(text);
                return "连接成功：HTTP 200，服务端版本 " + J.s(o, "version", "?");
            }
            return "服务器有响应，但状态是 HTTP " + code;
        } catch (Exception e) {
            return "连不上：" + zh(e);
        }
    }
}
