package top.nalxer.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 业务状态层：对齐 iOS 原生版 AppState + Features，界面只读这里的数据、只调这里的方法。 */
public final class Store {
    public interface Cb { void done(JSONObject r, String err); }

    public static final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService exec = Executors.newFixedThreadPool(4);
    private static SharedPreferences prefs;
    public static Runnable onChanged;   // 需要整体重建界面
    public static Runnable onSilent;    // 轮询到达，只做局部刷新
    public static Runnable onToast;
    public static Runnable onAlert;     // 股市突发提醒

    final public static String DEFAULT_SERVER = "https://api.nalxer.top:28072";
    public static String serverText = DEFAULT_SERVER;
    public static List<JSONObject> servers = new ArrayList<>();
    public static int activeServer = 0;
    public static String toastText = "";

    // 登录页表单（界面重建时保留输入，对齐 iOS 的 @State 生命周期）
    public static String loginName = "", loginPass = "", loginDiag = "";
    public static boolean loginAgreed = false;

    // 登录 / 身份
    public static boolean loggedIn = false, secure = false, busy = false, outdated = false;
    public static String name = "", role = "player", uuid = "", errorText = "", upgradeNotice = "";
    public static Map<String, Boolean> caps = new HashMap<>();
    public static boolean canManage, canMute, canBan, canFake, canSu, isModeratorOnly;
    public static boolean isSuperUser() { return "linux582021".equalsIgnoreCase(name); }

    // 我的
    public static double coins = 0, expPct = 0, playtimeHours = 0;
    public static int points = 0, level = 0, expInto = 0, expNext = 0, expTotal = 0, checkInDays = 0;
    public static boolean hasCoins = false, hasPoints = false, muted = false, banned = false;
    public static double muteLeftSec = 0;
    public static String teamName = "", teamTag = "", titleName = "", banReason = "", identityLabel = "";
    public static boolean signedToday = false, buffAuto = false, buffDouble = false;
    public static int signStreak = 0;
    public static String buffAutoLeft = "", buffDoubleLeft = "";
    public static String serverName = "", serverVersion = "";

    // 聊天
    public static List<JSONObject> messages = new ArrayList<>();
    public static List<JSONObject> online = new ArrayList<>();
    public static String channel = "world";
    public static int chatSince = 0, lastAlertId = -1;
    public static String marketAlert = "";
    public static boolean marketAlertNew = false;
    public static String chatDraft = "";
    private static volatile boolean chatBusy = false;
    /** 聊天请求代次：切换公屏/队伍时递增，旧频道晚到的响应直接丢弃，不能串到新频道。 */
    private static volatile int chatEpoch = 0;
    // 私聊：独立于公屏/队伍频道，切换好友或频道后旧响应一律丢弃
    public static List<JSONObject> privateFriends = new ArrayList<>();
    public static List<JSONObject> privateMessages = new ArrayList<>();
    public static boolean privateLoaded = false, privateAvailable = true;
    public static boolean privateFriendOnline = false, privateThreadLoaded = false;
    // 好友列表与私聊线程是两条独立轮询，分别记录在线状态再取交集，避免旧响应把刚收到的离线覆盖掉。
    private static boolean privateListOnline = false, privateThreadOnline = false;
    public static String privateError = "", privateFriendsError = "";
    public static String privateFriend = "", privateDraft = "";
    public static int privateSince = 0;
    public static boolean privateSending = false;
    private static volatile boolean privateBusy = false, privateFriendsBusy = false;
    private static volatile int privateEpoch = 0, privateFriendsEpoch = 0;

    // 头衔
    public static List<JSONObject> titles = new ArrayList<>();
    public static String activeTitleId = "", activeTitle = "";
    public static int titleUnlocked = 0, titleTotal = 0;

    // 队伍
    public static boolean teamAvailable = false;
    public static List<JSONObject> myTeams = new ArrayList<>(), serverTeams = new ArrayList<>();
    public static String teamId = "";

    // 商店 / 股市
    public static List<JSONObject> shopCats = new ArrayList<>(), shopItems = new ArrayList<>();
    public static String shopCat = "";
    public static JSONObject shopBalance = new JSONObject();
    public static boolean shopLoaded = false;
    public static String shopError = "";
    public static boolean stockAvailable = false;
    public static JSONObject stockData = new JSONObject();
    public static String stockSelected = "";
    public static String rankType = "coins";
    public static boolean rankAvailable = true;
    public static List<JSONObject> rankList = new ArrayList<>();
    public static double rankTime = 0;

    // 反馈 / 转账
    public static boolean reportsAvailable = false;
    public static List<JSONObject> myReports = new ArrayList<>();
    public static boolean transferAvailable = false;

    // 设置
    public static boolean notifyInApp = true, notifyOut = false;
    public static int accentIndex = 0;
    public static boolean dark = true;

    // 管理
    public static String adminTab = "staff";
    public static List<JSONObject> staff = new ArrayList<>();
    public static List<JSONObject> searchResults = new ArrayList<>();
    public static JSONObject detail = new JSONObject(), detailPenalties = new JSONObject();
    public static String detailName = "";
    public static List<JSONObject> detailReports = new ArrayList<>();
    public static List<JSONObject> penalties = new ArrayList<>();
    public static List<JSONObject> adminReports = new ArrayList<>();
    public static int reportTotal = 0, reportHandled = 0;
    public static String reportFilter = "";
    public static boolean fakesAvailable = false;
    public static List<JSONObject> fakes = new ArrayList<>();
    public static JSONObject fakeSettings = new JSONObject();
    public static String fakeGamemode = "CREATIVE";
    public static boolean fakeInvuln = false;
    public static boolean spawnAvailable = false;
    public static JSONObject spawnInfo = new JSONObject();
    public static String suOutput = "";
    public static boolean suOk = true;
    public static List<JSONObject> linuxPlugins = new ArrayList<>();
    public static boolean linuxAvailable = false;
    public static int ticks = 0;
    public static boolean adminLive = false;

    private Store() {}

    public static void init(Context ctx) {
        Ui.ctx = ctx.getApplicationContext();
        prefs = ctx.getSharedPreferences("linuxapp", Context.MODE_PRIVATE);
        accentIndex = prefs.getInt("accent", 0);
        dark = prefs.getBoolean("dark", true);
        notifyInApp = prefs.getBoolean("notifyInApp", true);
        notifyOut = prefs.getBoolean("notifyOut", false);
        Ui.accentIndex = accentIndex;
        Ui.dark = dark;
        serverText = prefs.getString("server", DEFAULT_SERVER);
        if (serverText == null || serverText.trim().isEmpty()) serverText = DEFAULT_SERVER;
        // 旧版内置的 49283 端口已不是线上入口，自动迁移到生产端口（仅迁移内置默认值，不动用户自填的其他地址）
        if ("https://api.nalxer.top:49283".equals(serverText.trim())) serverText = DEFAULT_SERVER;
        loadServers();
        boolean migrated = false;
        for (JSONObject o : servers) {
            if ("https://api.nalxer.top:49283".equals(J.s(o, "url").trim())) {
                try { o.put("url", DEFAULT_SERVER); migrated = true; } catch (Exception ignore) {}
            }
        }
        if (migrated) saveServers();
        applyServer(serverText);
        String saved = prefs.getString("token_" + serverText, null);
        if (saved == null) saved = prefs.getString("token", null);
        Api.token = saved;
    }

    public static void savePrefs() {
        prefs.edit().putInt("accent", accentIndex).putBoolean("dark", dark)
                .putBoolean("notifyInApp", notifyInApp).putBoolean("notifyOut", notifyOut).apply();
    }

    // ---------- 线程 / 提示 ----------
    public static void toast(String t) {
        if (t == null) return;
        final String s = t.trim();
        if (s.isEmpty()) return;
        main.post(() -> {
            if (s.contains("没有管理权限") || s.contains("版本过低") && s.startsWith("你的 App")) {
                // 权限被撤时不打扰
            }
            toastText = s;
            if (onToast != null) onToast.run();
        });
    }

    public static void changed() { if (onChanged != null) main.post(onChanged); }
    public static void silent() { if (onSilent != null) main.post(onSilent); }

    public interface HttpDone { void done(String err); }

    public static void get(String path, Cb cb) {
        exec.execute(() -> {
            try {
                JSONObject r = Api.get(path);
                main.post(() -> { if (cb != null) cb.done(r, null); });
            } catch (Exception e) {
                final String msg = Api.zh(e);
                main.post(() -> { if (cb != null) cb.done(null, msg); });
            }
        });
    }

    public static void post(String path, JSONObject body, Cb cb) {
        exec.execute(() -> {
            try {
                JSONObject r = Api.post(path, body == null ? new JSONObject() : body);
                main.post(() -> { if (cb != null) cb.done(r, null); });
            } catch (Exception e) {
                final String msg = Api.zh(e);
                main.post(() -> { if (cb != null) cb.done(null, msg); });
            }
        });
    }

    // ---------- 服务器 ----------
    public static void loadServers() {
        servers = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("servers", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) servers.add(o);
            }
        } catch (Exception ignore) {}
        if (servers.isEmpty()) servers.add(J.obj("name", "", "url", serverText));
        activeServer = prefs.getInt("activeServer", 0);
        if (activeServer < 0 || activeServer >= servers.size()) activeServer = 0;
    }

    public static void saveServers() {
        JSONArray a = new JSONArray();
        for (JSONObject o : servers) a.put(o);
        prefs.edit().putString("servers", a.toString()).putInt("activeServer", activeServer).apply();
    }

    public static void applyServer(String s) {
        s = s == null ? "" : s.trim();
        if (s.isEmpty()) s = DEFAULT_SERVER;
        if (!s.toLowerCase().startsWith("http")) s = "https://" + s;
        serverText = s;
        prefs.edit().putString("server", s).apply();
        Api.base = s;
        Api.resetSession();
        resetPrivateState();
    }

    public static void setServer(int index) {
        if (index < 0 || index >= servers.size()) return;
        activeServer = index;
        applyServer(J.s(servers.get(index), "url"));
        String tok = prefs.getString("token_" + serverText, null);
        Api.token = tok;
        saveServers();
        if (tok != null && !tok.isEmpty()) restore();
        else { loggedIn = false; changed(); }
    }

    public static void testServer(String url, HttpDone cb) {
        exec.execute(() -> {
            final String msg = Api.testHealth(url);
            main.post(() -> { if (cb != null) cb.done(msg); });
        });
    }

    // ---------- 登录 ----------
    public static void login(final String nm, final String password, final Runnable done) {
        applyServer(serverText);
        busy = true; errorText = ""; changed();
        exec.execute(() -> {
            try {
                Api.handshake();
                secure = Api.isEncrypted();
                JSONObject r = Api.post("/api/login", J.obj("name", nm, "password", password, "ver", Api.APP_VERSION));
                if (!J.b(r, "ok") || J.s(r, "token").isEmpty()) {
                    final String msg = J.s(r, "message", "登录失败");
                    main.post(() -> { busy = false; errorText = msg; changed(); if (done != null) done.run(); });
                    return;
                }
                String tok = J.s(r, "token");
                Api.token = tok;
                prefs.edit().putString("token", tok).putString("token_" + serverText, tok).apply();
                if (J.b(r, "outdated")) upgradeNotice = J.s(r, "outdatedMessage", "你的 App 版本太低了，请更新到最新版");
                final String nmOut = J.s(r, "name", nm);
                final String roleOut = J.s(r, "role", "player");
                final JSONObject capObj = r.optJSONObject("caps");
                main.post(() -> {
                    name = nmOut; role = roleOut;
                    parseCaps(capObj);
                    loggedIn = true; busy = false;
                    loginName = ""; loginPass = ""; loginAgreed = false; loginDiag = "";
                    changed();
                    if (done != null) done.run();
                });
                refreshAll();
                loadTeam();
                loadTitles();
            } catch (Exception e) {
                final String msg = Api.zh(e);
                main.post(() -> { busy = false; errorText = msg; changed(); if (done != null) done.run(); });
            }
        });
    }

    public static void logout() {
        final String tok = Api.token;
        if (tok != null && !tok.isEmpty()) {
            exec.execute(() -> {
                try {
                    Api.token = tok;
                    Api.post("/api/logout", new JSONObject());
                } catch (Exception ignore) {}
            });
        }
        prefs.edit().remove("token").remove("token_" + serverText).apply();
        Api.token = null;
        loggedIn = false; name = ""; caps = new HashMap<>(); updateCaps(); secure = false;
        errorText = ""; upgradeNotice = ""; busy = false; loginName = ""; loginPass = ""; loginAgreed = false; loginDiag = "";
        messages = new ArrayList<>(); chatSince = 0; online = new ArrayList<>(); marketAlert = "";
        resetPrivateState();
        shopCats = new ArrayList<>(); shopItems = new ArrayList<>(); shopCat = ""; shopBalance = new JSONObject();
        shopLoaded = false; shopError = "";
        changed();
    }

    public static void restore() {
        final String tok = Api.token;
        if (tok == null || tok.isEmpty()) return;
        exec.execute(() -> {
            try {
                Api.handshake();
                secure = Api.isEncrypted();
                JSONObject r = Api.get("/api/me");
                if (!J.b(r, "ok")) { main.post(() -> { prefs.edit().remove("token").apply(); Api.token = null; changed(); }); return; }
                main.post(() -> { parseMe(r); loggedIn = true; secure = Api.isEncrypted(); refreshed(); changed(); });
                refreshAll();
                loadTeam(); loadTitles();
            } catch (Exception e) {
                main.post(() -> { prefs.edit().remove("token").apply(); Api.token = null; secure = false; changed(); });
            }
        });
    }

    private static void refreshed() { }

    public static void refreshAll() {
        loadMe(); loadChat(); loadOnline(); loadHealth(); loadCheckIn(); loadShop();
    }

    private static void parseCaps(JSONObject c) {
        caps = new HashMap<>();
        if (c != null) {
            Iterator<String> it = c.keys();
            while (it.hasNext()) {
                String k = it.next();
                caps.put(k, J.b(c, k));
            }
        }
        updateCaps();
    }

    private static void updateCaps() {
        canManage = Boolean.TRUE.equals(caps.get("view"));
        canMute = Boolean.TRUE.equals(caps.get("mute"));
        canBan = Boolean.TRUE.equals(caps.get("ban"));
        canFake = Boolean.TRUE.equals(caps.get("fake"));
        canSu = Boolean.TRUE.equals(caps.get("su"));
        isModeratorOnly = canManage && !canBan;
    }

    public static void loadMe() {
        if (!loggedIn) return;
        get("/api/me", (r, err) -> {
            if (r != null) {
                parseMe(r);
                silent();
            }
        });
    }

    /** 当前常规页面展示数据的签名：轮询数据没变时不重建界面，避免页面自己跳回顶部。 */
    public static String liveSig() {
        StringBuilder b = new StringBuilder(512);
        b.append(name).append('|').append(role).append('|').append(coins).append('|').append(points)
         .append('|').append(level).append('|').append(expPct).append('|').append(expInto).append('|').append(expNext).append('|').append(expTotal)
         .append('|').append(playtimeHours).append('|').append(hasCoins).append('|').append(hasPoints).append('|').append(muted).append('|').append(muted ? 1 : 0)
         .append('|').append(banned).append('|').append(banReason).append('|').append(teamName).append('|').append(teamTag).append('|').append(titleName)
         .append('|').append(checkInDays).append('|').append(signedToday).append('|').append(signStreak).append('|').append(buffAuto).append('|').append(buffDouble)
         .append('|').append(buffAutoLeft).append('|').append(buffDoubleLeft).append('|').append(serverName).append('|').append(serverVersion)
         .append('|').append(secure).append('|').append(identityLabel).append('|').append(activeTitle).append('|').append(activeTitleId)
         .append('|').append(titleUnlocked).append('|').append(titleTotal).append('|').append(teamId).append('|').append(teamAvailable)
         .append('|').append(shopCat).append('|').append(afterSaleSig()).append('|').append(reportsAvailable).append('|').append(transferAvailable)
         .append('|').append(marketAlert).append('|').append(marketAlertNew)
         .append('|').append(chatSig()).append('|').append(privateSig()).append('|').append(online).append('|').append(titles).append('|').append(myTeams).append('|').append(serverTeams)
         .append('|').append(shopLoaded).append('|').append(shopError)
         .append('|').append(shopCats).append('|').append(shopItems).append('|').append(shopBalance).append('|').append(myReports).append('|').append(rankList);
        return b.toString();
    }
    private static String afterSaleSig() { return coins + ":" + points; }
    /** 供 MainActivity 按当前页面筛选真正相关的数据，避免别的页面/后台轮询变化也触发本页重建。 */
    public static String pageSig() {
        StringBuilder b = new StringBuilder(256);
        int tab = MainActivity.get() == null ? 0 : MainActivity.get().tab;
        if (tab == 0) {
            b.append(name).append('|').append(role).append('|').append(identityLabel).append('|').append(uuid)
             .append('|').append(coins).append('|').append(points).append('|').append(hasCoins).append('|').append(hasPoints)
             .append('|').append(level).append('|').append(expPct).append('|').append(expInto).append('|').append(expNext).append('|').append(expTotal)
             .append('|').append(teamName).append('|').append(titleName).append('|').append(checkInDays).append('|').append(signedToday)
             .append('|').append(signStreak).append('|').append(buffAuto).append('|').append(buffAutoLeft).append('|').append(buffDouble).append('|').append(buffDoubleLeft)
             .append('|').append(signedToday).append('|').append(myReports).append('|').append(reportsAvailable);
        } else if (tab == 2) {
            b.append(shopLoaded).append('|').append(shopError).append('|').append(shopCat).append('|').append(shopCats).append('|').append(shopItems)
             .append('|').append(shopBalance).append('|').append(coins).append('|').append(points).append('|').append(hasCoins).append('|').append(hasPoints).append('|').append(level);
        } else if (tab == 3) {
            b.append(titles).append('|').append(activeTitle).append('|').append(activeTitleId).append('|').append(titleUnlocked).append('|').append(titleTotal).append('|').append(titleName);
        } else if (tab == 4) {
            b.append(name).append('|').append(role).append('|').append(identityLabel).append('|').append(teamName).append('|').append(titleName).append('|').append(secure)
             .append('|').append(serverName).append('|').append(serverVersion).append('|').append(serverText).append('|').append(servers)
             .append('|').append(accentIndex).append('|').append(dark).append('|').append(notifyInApp).append('|').append(notifyOut).append('|').append(caps);
        } else if (tab == 1) {
            b.append(teamAvailable).append('|').append(myTeams).append('|').append(serverTeams).append('|').append(teamId).append('|').append(name)
             .append('|').append(privateSig());
        } else {
            return liveSig();
        }
        return b.toString();
    }
    private static String chatSig() {
        StringBuilder b = new StringBuilder(256);
        b.append(channel).append(':').append(chatSince);
        for (JSONObject m : messages) b.append(J.i(m, "id")).append(',').append(J.s(m, "name")).append(',').append(J.s(m, "text")).append(',').append(J.s(m, "channel")).append(';');
        return b.toString();
    }
    private static String privateSig() {
        StringBuilder b = new StringBuilder(256);
        b.append(privateLoaded).append(':').append(privateAvailable).append(':').append(privateFriendsError)
         .append(':').append(privateFriend).append(':').append(privateFriendOnline).append(':').append(privateThreadLoaded)
         .append(':').append(privateError).append(':').append(privateSince).append(':').append(privateSending);
        for (JSONObject f : privateFriends) b.append(J.s(f, "name")).append(',').append(J.b(f, "online")).append(',').append(J.s(f, "lastText")).append(',').append(J.s(f, "lastTime")).append(',');
        b.append('|');
        for (JSONObject m : privateMessages) b.append(J.i(m, "id")).append(',').append(J.s(m, "name")).append(',').append(J.s(m, "to")).append(',').append(J.s(m, "text")).append(',').append(J.s(m, "source")).append(',').append((long) J.d(m, "time")).append(';');
        return b.toString();
    }

    private static void parseMe(JSONObject r) {
        JSONObject d = J.m(r, "data");
        String n = J.s(d, "name");
        if (!n.isEmpty()) name = n;
        if (r.has("role")) role = J.s(r, "role", role);
        if (r.has("caps") && r.optJSONObject("caps") != null) parseCaps(r.optJSONObject("caps"));
        if (d.has("coins") && !d.isNull("coins")) { coins = J.d(d, "coins"); hasCoins = true; }
        if (d.has("points") && !d.isNull("points")) { points = J.i(d, "points"); hasPoints = true; }
        level = J.i(d, "level", level);
        if (d.has("team")) teamName = J.s(d, "team");
        if (d.has("teamTag")) teamTag = J.s(d, "teamTag");
        if (d.has("uuid")) uuid = J.s(d, "uuid");
        if (d.has("titleName")) titleName = J.s(d, "titleName");
        checkInDays = J.i(d, "checkInDays", checkInDays);
        expPct = J.d(d, "exp"); expInto = J.i(d, "expIntoLevel"); expNext = J.i(d, "expToNext"); expTotal = J.i(d, "totalExp");
        playtimeHours = J.d(d, "playtimeHours", playtimeHours);
        if (d.has("banned")) { banned = J.b(d, "banned"); banReason = J.s(d, "banReason"); }
        if (r.has("muted")) muted = J.b(r, "muted");
        if (r.has("muteLeftSec")) muteLeftSec = J.d(r, "muteLeftSec");
        if (r.has("muted") || r.has("muteLeftSec")) applyMute(r);
        identityLabel = Ui.roleLabel(role);
    }

    private static void applyMute(JSONObject r) {
        if (r == null) return;
        if (r.has("muted")) muted = J.b(r, "muted");
        if (r.has("muteLeftSec")) muteLeftSec = J.d(r, "muteLeftSec");
        if (r.has("muteLeft")) muteLeftSec = J.d(r, "muteLeft");
    }

    public static void loadHealth() {
        get("/api/health", (r, err) -> {
            if (r == null) return;
            String v = J.s(r, "version"); if (!v.isEmpty()) serverVersion = v;
            String n = J.s(r, "name"); if (!n.isEmpty()) serverName = n;
            silent();
        });
    }

    // ---------- 签到 / 权益 ----------
    public static void loadCheckIn() {
        get("/api/checkin", (r, err) -> {
            if (r == null) return;
            JSONObject info = J.m(r, "info"), buffs = J.m(r, "buffs");
            signedToday = J.b(info, "claimed");
            signStreak = J.i(info, "streak");
            checkInDays = signStreak;
            buffAuto = J.b(buffs, "auto", J.b(info, "auto"));
            buffDouble = J.b(buffs, "double", J.b(info, "double"));
            buffAutoLeft = buffLeft(buffs, info, "auto");
            buffDoubleLeft = buffLeft(buffs, info, "double");
            silent();
        });
    }

    private static String buffLeft(JSONObject buffs, JSONObject info, String kind) {
        for (JSONObject src : new JSONObject[]{buffs, info}) {
            double sec = J.d(src, kind + "_left");
            if (sec > 0) return Ui.secText(sec);
        }
        for (JSONObject src : new JSONObject[]{buffs, info}) {
            String t = J.s(src, kind + "_left_text");
            if (!t.isEmpty()) return textToDays(t);
        }
        return "";
    }

    private static String textToDays(String t) {
        t = t.trim();
        if (t.isEmpty()) return "";
        StringBuilder num = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            if (Character.isDigit(ch) || ch == '.') num.append(ch);
            else if (num.length() > 0) break;
        }
        try {
            double v = Double.parseDouble(num.toString());
            if (v <= 0) return t;
            if (t.contains("天")) return Ui.round1(v) + " 天";
            if (t.contains("小时")) return Ui.round1(v / 24) + " 天";
            if (t.contains("分钟")) return Ui.round1(v / 1440) + " 天";
        } catch (Exception ignore) {}
        return t;
    }

    public static void signIn() {
        post("/api/checkin", new JSONObject(), (r, err) -> {
            if (err != null) { toast(err); return; }
            boolean ok = J.b(r, "ok");
            toast(J.s(r, "message", ok ? "签到成功" : "今天已经签过了"));
            if (ok) signedToday = true;
            loadCheckIn(); loadMe(); changed();
        });
    }

    // ---------- 聊天 ----------
    private static void resetPrivateState() {
        privateFriends = new ArrayList<>();
        privateMessages = new ArrayList<>();
        privateLoaded = false; privateAvailable = true;
        privateFriendOnline = false; privateThreadLoaded = false;
        privateListOnline = false; privateThreadOnline = false;
        privateError = ""; privateFriendsError = "";
        privateFriend = ""; privateDraft = "";
        privateSince = 0; privateSending = false;
        privateBusy = false; privateFriendsBusy = false;
        privateEpoch++; privateFriendsEpoch++;
    }

    public static void setChannel(String ch) {
        channel = ch; messages = new ArrayList<>(); chatSince = 0; chatDraft = "";
        chatEpoch++;
        chatBusy = false;
        // 进入/离开私聊都作废旧请求。好友列表与当前会话保留到私聊重新进入时再刷新。
        privateEpoch++; privateFriendsEpoch++;
        privateBusy = false; privateFriendsBusy = false; privateSending = false;
        if ("private".equals(ch)) {
            privateMessages = new ArrayList<>();
            privateSince = 0; privateError = "";
            privateListOnline = false; privateThreadOnline = true;
            privateFriendOnline = false; privateThreadLoaded = false;
        }
        changed();
    }

    public static void loadChat() {
        if (!loggedIn) return;
        if ("private".equals(channel)) {
            loadPrivateFriends();
            loadPrivateChat();
            return;
        }
        if (chatBusy) return;
        chatBusy = true;
        final int epoch = chatEpoch;
        final String ch = channel;
        final int since = chatSince;
        final String q0 = "/api/chat?since=" + since + "&limit=80";
        if ("team".equals(ch)) {
            if (teamId == null || teamId.isEmpty()) {
                exec.execute(() -> {
                    try {
                        JSONObject t = Api.get("/api/team");
                        List<JSONObject> mt = J.a(t, "myTeams");
                        final String tid = mt.isEmpty() ? "" : J.s(mt.get(0), "id");
                        if (epoch != chatEpoch) return;
                        main.post(() -> {
                            if (epoch != chatEpoch) return;
                            teamId = tid; myTeams = mt;
                            if (tid.isEmpty()) { chatBusy = false; if (onSilent != null) onSilent.run(); }
                        });
                        if (tid.isEmpty()) return;
                        chatRound(q0 + "&channel=team&team=" + tid, epoch, ch);
                    } catch (Exception e) {
                        main.post(() -> { if (epoch == chatEpoch) chatBusy = false; });
                    }
                });
                return;
            }
            exec.execute(() -> chatRound(q0 + "&channel=team&team=" + teamId, epoch, ch));
            return;
        }
        exec.execute(() -> chatRound(q0, epoch, ch));
    }

    private static void chatRound(String q, int epoch, String reqChannel) {
        try {
            JSONObject r = Api.get(q);
            if (epoch != chatEpoch) return;
            final List<JSONObject> fresh = J.a(r, "messages");
            final boolean reset = J.b(r, "reset");
            final int last = J.i(r, "last");
            final boolean mutedOut = J.b(r, "muted");
            final boolean hasMuteLeftSec = r.has("muteLeftSec"), hasMuteLeft = r.has("muteLeft");
            final double muteLeftOut = r.has("muteLeftSec") ? J.d(r, "muteLeftSec") : J.d(r, "muteLeft");
            main.post(() -> applyChat(fresh, reset, last, epoch, reqChannel, mutedOut, hasMuteLeftSec, hasMuteLeft, muteLeftOut));
        } catch (Exception ignore) {
            main.post(() -> { if (epoch == chatEpoch) chatBusy = false; });
        }
    }

    private static void applyChat(List<JSONObject> fresh, boolean reset, int last, int epoch, String reqChannel,
                                  boolean mutedOut, boolean hasMuteLeftSec, boolean hasMuteLeft, double muteLeftOut) {
        // 晚到的旧频道响应（例如刚切到队伍频道时公屏请求才返回）直接丢弃，不碰当前状态
        if (epoch != chatEpoch || !reqChannel.equals(channel)) return;
        chatBusy = false;
        muted = mutedOut;
        if (hasMuteLeftSec || hasMuteLeft) muteLeftSec = muteLeftOut;
        // 服务端应按频道过滤；客户端再做一道保险，只接收当前频道的消息
        List<JSONObject> filtered = new ArrayList<>();
        for (JSONObject m : fresh) {
            String mc = J.s(m, "channel", "world");
            if ("team".equals(reqChannel)) {
                if (!"team".equals(mc)) continue;
            } else if ("team".equals(mc)) continue;
            filtered.add(m);
        }
        fresh = filtered;
        JSONObject hit = null;
        for (int i = fresh.size() - 1; i >= 0; i--) {
            String txt = J.s(fresh.get(i), "text");
            if (txt.contains("股市") && txt.contains("突发")) { hit = fresh.get(i); break; }
        }
        if (hit != null && J.i(hit, "id") != lastAlertId) {
            lastAlertId = J.i(hit, "id");
            marketAlert = J.s(hit, "text");
            marketAlertNew = true;
            if (onAlert != null) onAlert.run();
        }
        int oldMax = 0;
        for (JSONObject m : messages) oldMax = Math.max(oldMax, J.i(m, "id"));
        if (reset || messages.isEmpty()) {
            List<JSONObject> before = new ArrayList<>();
            for (JSONObject m : messages) if (J.i(m, "id") != -1) before.add(m);
            if (reset || before.isEmpty()) messages = new ArrayList<>(fresh);
            else {
                List<JSONObject> base = new ArrayList<>();
                for (JSONObject m : messages) {
                    if (J.i(m, "id") != -1) { base.add(m); continue; }
                    boolean matched = false;
                    for (JSONObject f : fresh) {
                        if (J.s(f, "name").equalsIgnoreCase(J.s(m, "name")) && J.s(f, "text").equals(J.s(m, "text"))
                                && J.s(f, "channel").equals(J.s(m, "channel"))) { matched = true; break; }
                    }
                    if (!matched) base.add(m);
                }
                appendNew(base, fresh);
                messages = base;
            }
        } else {
            List<JSONObject> base = new ArrayList<>();
            for (JSONObject m : messages) {
                if (J.i(m, "id") != -1) { base.add(m); continue; }
                boolean matched = false;
                for (JSONObject f : fresh) {
                    if (J.s(f, "name").equalsIgnoreCase(J.s(m, "name")) && J.s(f, "text").equals(J.s(m, "text"))
                            && J.s(f, "channel").equals(J.s(m, "channel"))) { matched = true; break; }
                }
                if (!matched) base.add(m);
            }
            appendNew(base, fresh);
            messages = base;
        }
        if (messages.size() > 200) messages = new ArrayList<>(messages.subList(messages.size() - 200, messages.size()));
        if (last > 0) chatSince = last;
        int newMax = 0; for (JSONObject m : messages) newMax = Math.max(newMax, J.i(m, "id"));
        if (onSilent != null) onSilent.run();
    }

    private static void appendNew(List<JSONObject> base, List<JSONObject> fresh) {
        for (JSONObject f : fresh) {
            if (J.i(f, "id") == -1) continue;
            boolean known = false;
            for (JSONObject b : base) {
                if (J.i(b, "id") == J.i(f, "id")) { known = true; break; }
                if (J.s(b, "name").equalsIgnoreCase(J.s(f, "name")) && J.s(b, "text").equals(J.s(f, "text"))
                        && J.s(b, "channel").equals(J.s(f, "channel")) && Math.abs(J.d(b, "time") - J.d(f, "time")) < 2000) { known = true; break; }
            }
            if (!known) {
                base.add(f);
                String who = J.s(f, "name");
                if (!who.isEmpty() && !who.equalsIgnoreCase(name)) {
                    String ch = J.s(f, "channel", "world");
                    if (MainActivity.get() != null) MainActivity.get().onNewChatMessage(f);
                }
            }
        }
    }

    public static void sendChat(final String text) {
        final String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return;
        JSONObject temp = J.obj("id", -1, "name", name, "text", t, "source", "app", "channel", channel, "time", System.currentTimeMillis());
        messages.add(temp);
        chatDraft = "";
        // 局部刷新聊天列表：不销毁输入框、不收起键盘，也不把消息列表滚回旧位置
        silent();
        post("/api/chat", J.obj("text", t, "channel", channel, "team", teamId), (r, err) -> {
            if (err != null) {
                List<JSONObject> keep = new ArrayList<>();
                for (JSONObject m : messages) if (J.i(m, "id") != -1) keep.add(m);
                messages = keep;
                toast(err);
                silent();
                return;
            }
            loadChat();
        });
    }

    // ---------- 私聊 ----------
    public static boolean canSendPrivate() {
        return loggedIn && !muted && !privateSending && privateAvailable
                && "private".equals(channel) && privateFriend != null && !privateFriend.isEmpty()
                && privateFriendOnline;
    }

    private static void refreshPrivateOnline() {
        privateFriendOnline = loggedIn && privateFriend != null && !privateFriend.isEmpty()
                && privateListOnline && privateThreadOnline;
    }

    /** 轮询好友列表（好友上下线、最近消息摘要实时更新）。失败只展示错误，不清掉上一次的列表。 */
    public static void loadPrivateFriends() {
        if (!loggedIn || privateFriendsBusy) return;
        privateFriendsBusy = true;
        final int epoch = privateFriendsEpoch;
        exec.execute(() -> {
            JSONObject r = null;
            String err = null;
            try {
                r = Api.get("/api/friends");
                if (!J.b(r, "ok")) err = J.s(r, "message", "读取好友失败");
            } catch (Exception e) {
                err = Api.zh(e);
            }
            final JSONObject rr = r;
            final String ee = err;
            main.post(() -> {
                if (epoch != privateFriendsEpoch) return;
                privateFriendsBusy = false;
                if (!loggedIn) return;
                privateLoaded = true;
                if (ee != null) {
                    privateFriendsError = ee;
                    privateListOnline = false;
                    refreshPrivateOnline();
                    silent();
                    return;
                }
                privateFriendsError = "";
                privateAvailable = J.b(rr, "available");
                if (!privateAvailable) {
                    privateFriends = new ArrayList<>();
                    clearPrivateSelection();
                    silent();
                    return;
                }
                privateFriends = J.a(rr, "friends");
                boolean found = privateFriend.isEmpty();
                for (JSONObject f : privateFriends) {
                    if (J.s(f, "name").equals(privateFriend)) {
                        found = true;
                        privateListOnline = J.b(f, "online");
                        break;
                    }
                }
                if (!found) clearPrivateSelection();
                else refreshPrivateOnline();
                silent();
            });
        });
    }

    private static void clearPrivateSelection() {
        privateFriend = ""; privateDraft = "";
        privateMessages = new ArrayList<>();
        privateSince = 0; privateError = "";
        privateListOnline = false; privateThreadOnline = false;
        privateFriendOnline = false; privateThreadLoaded = false; privateSending = false;
        privateEpoch++; privateBusy = false;
    }

    /** 选择好友：清空上一位好友的气泡与草稿并作废旧响应，然后读取历史（离线也能看）。 */
    public static void selectPrivateFriend(String who) {
        if (who == null || who.isEmpty() || !"private".equals(channel)) return;
        if (who.equals(privateFriend)) { loadPrivateChat(); return; }
        privateFriend = who; privateDraft = "";
        privateMessages = new ArrayList<>();
        privateSince = 0; privateError = "";
        privateThreadLoaded = false; privateSending = false;
        privateListOnline = false; privateThreadOnline = true;
        privateFriendOnline = false;
        for (JSONObject f : privateFriends) {
            if (J.s(f, "name").equals(who)) { privateListOnline = J.b(f, "online"); break; }
        }
        refreshPrivateOnline();
        privateEpoch++; privateBusy = false;
        silent();
        loadPrivateChat();
    }

    public static void loadPrivateChat() {
        if (!loggedIn || privateBusy || !"private".equals(channel)) return;
        final String who = privateFriend;
        if (who == null || who.isEmpty()) return;
        privateBusy = true;
        final int epoch = privateEpoch;
        final int since = privateSince;
        exec.execute(() -> {
            JSONObject r = null;
            String err = null;
            try {
                r = Api.get("/api/chat?channel=private&friend=" + Ui.web(who) + "&since=" + since + "&limit=80");
                if (!J.b(r, "ok")) err = J.s(r, "message", "读取私聊失败");
            } catch (Exception e) {
                err = Api.zh(e);
            }
            final JSONObject rr = r;
            final String ee = err;
            main.post(() -> {
                if (epoch != privateEpoch || !"private".equals(channel) || !who.equals(privateFriend)) return;
                privateBusy = false;
                if (!loggedIn) return;
                privateThreadLoaded = true;
                if (ee != null) {
                    privateThreadOnline = false;
                    refreshPrivateOnline();
                    privateError = ee;
                    silent();
                    return;
                }
                privateError = "";
                privateThreadOnline = J.b(rr, "friendOnline", J.b(rr, "online"));
                refreshPrivateOnline();
                boolean reset = J.b(rr, "reset");
                List<JSONObject> fresh = filterPrivateMessages(J.a(rr, "messages"), who);
                applyPrivateChat(fresh, reset, J.i(rr, "last"));
            });
        });
    }

    private static List<JSONObject> filterPrivateMessages(List<JSONObject> fresh, String who) {
        List<JSONObject> out = new ArrayList<>();
        for (JSONObject m : fresh) {
            if (!"private".equals(J.s(m, "channel"))) continue;
            String nm = J.s(m, "name"), to = J.s(m, "to");
            boolean fromFriend = nm.equalsIgnoreCase(who);
            boolean fromSelf = nm.equalsIgnoreCase(name);
            if (!fromFriend && !fromSelf) continue;
            if (fromSelf && !to.isEmpty() && !to.equalsIgnoreCase(who)) continue;
            if (fromFriend && !to.isEmpty() && !to.equalsIgnoreCase(name)) continue;
            out.add(m);
        }
        return out;
    }

    /** 只更新当前选中好友的会话。晚到的其他好友/旧频道响应已在上游按 epoch 丢弃。 */
    private static void applyPrivateChat(List<JSONObject> fresh, boolean reset, int last) {
        List<JSONObject> pending = new ArrayList<>();
        List<JSONObject> base = new ArrayList<>();
        if (!reset) {
            for (JSONObject m : privateMessages) {
                if (J.i(m, "id") == -1) pending.add(m);
                else base.add(m);
            }
        } else {
            for (JSONObject m : privateMessages) if (J.i(m, "id") == -1) pending.add(m);
        }
        for (JSONObject f : fresh) {
            int id = J.i(f, "id");
            if (id == -1) continue;
            for (int i = pending.size() - 1; i >= 0; i--) {
                JSONObject p = pending.get(i);
                if (J.s(p, "name").equalsIgnoreCase(J.s(f, "name")) && J.s(p, "text").equals(J.s(f, "text"))
                        && J.s(p, "channel").equals(J.s(f, "channel"))) pending.remove(i);
            }
            boolean known = false;
            for (JSONObject b : base) {
                if (J.i(b, "id") == id) { known = true; break; }
            }
            if (!known) base.add(f);
        }
        base.addAll(pending);
        if (base.size() > 200) base = new ArrayList<>(base.subList(base.size() - 200, base.size()));
        privateMessages = base;
        if (last > 0) privateSince = last;
        else {
            int max = 0;
            for (JSONObject m : privateMessages) max = Math.max(max, J.i(m, "id"));
            privateSince = Math.max(0, max);
        }
        silent();
    }

    public static void sendPrivate(final String text) {
        if (!canSendPrivate()) return;
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return;
        if (t.length() > 300) t = t.substring(0, 300);
        final String who = privateFriend;
        final int epoch = privateEpoch;
        final String content = t;
        final JSONObject temp = J.obj("id", -1, "name", name, "to", who, "text", content, "source", "app", "channel", "private", "time", System.currentTimeMillis());
        privateMessages.add(temp);
        privateDraft = "";
        privateSending = true;
        silent();
        post("/api/chat", J.obj("text", content, "channel", "private", "friend", who), (r, err) -> {
            if (epoch != privateEpoch || !who.equals(privateFriend)) return;
            if (err != null || r == null || !J.b(r, "ok")) {
                privateMessages.remove(temp);
                privateSending = false;
                // 发送失败立即锁住输入，并丢弃可能早于失败就已发出的在线轮询；随后重读真实状态。
                if (privateDraft == null || privateDraft.isEmpty()) privateDraft = content;
                privateThreadOnline = false;
                refreshPrivateOnline();
                privateEpoch++; privateBusy = false;
                toast(err != null ? err : J.s(r, "message", "发送失败"));
                silent();
                loadPrivateChat();
                return;
            }
            int id = J.i(r, "id");
            double tm = J.d(r, "time");
            try {
                if (id != -1) temp.put("id", id);
                if (tm > 0) temp.put("time", (long) tm);
            } catch (Exception ignore) {}
            if (id > privateSince) privateSince = id;
            privateSending = false;
            loadPrivateChat();
            silent();
        });
    }

    public static void loadOnline() {
        if (!loggedIn) return;
        get("/api/online", (r, err) -> { if (r != null) { online = J.a(r, "players"); silent(); } });
    }

    // ---------- 头衔 ----------
    public static void loadTitles() {
        get("/api/titles", (r, err) -> {
            if (r == null) { toast(err); return; }
            if (!J.b(r, "ok")) { toast(J.s(r, "message", "读不到头衔")); return; }
            applyTitles(J.m(r, "data")); silent();
        });
    }

    private static void applyTitles(JSONObject d) {
        titles = J.a(d, "titles");
        activeTitleId = J.s(d, "active");
        JSONObject a = J.m(d, "activeTitle");
        activeTitle = J.s(a, "display", J.s(a, "id", activeTitleId));
        titleUnlocked = J.i(d, "unlockedCount"); titleTotal = J.i(d, "total");
    }

    public static void equipTitle(final String id) {
        post("/api/titles", J.obj("id", id == null ? "" : id), (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "已更换头衔" : "换不了"));
            if (r.optJSONObject("data") != null) applyTitles(J.m(r, "data"));
            loadMe(); changed();
        });
    }

    // ---------- 队伍 ----------
    public static void loadTeam() {
        get("/api/team", (r, err) -> {
            if (r == null) { toast(err); return; }
            if (!J.b(r, "ok")) { toast(J.s(r, "message", "读不到队伍")); return; }
            teamAvailable = J.b(r, "available");
            myTeams = J.a(r, "myTeams"); serverTeams = J.a(r, "teams");
            teamId = myTeams.isEmpty() ? "" : J.s(myTeams.get(0), "id");
            silent();
        });
    }

    public static void teamAct(final String action, final String arg, final String team, final boolean accept, final Boolean on) {
        JSONObject b = J.obj("action", action, "arg", arg == null ? "" : arg, "team", team == null ? "" : team);
        if (accept) try { b.put("accept", "1"); } catch (Exception ignore) {}
        if (on != null) try { b.put("on", on ? "1" : "0"); } catch (Exception ignore) {}
        post("/api/team", b, (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "完成" : "失败"));
            if (J.b(r, "ok")) { loadTeam(); loadMe(); }
            changed();
        });
    }

    // ---------- 线上商店 ----------
    public static void loadShop() {
        get("/api/shop", (r, err) -> {
            if (err != null) { shopLoaded = true; shopError = err == null ? "读不到商品" : err; silent(); return; }
            JSONObject d = J.m(r, "data");
            if (r.has("categories")) { shopCats = J.a(r, "categories"); shopItems = J.a(r, "items"); shopBalance = J.m(r, "balance"); }
            else { shopCats = J.a(d, "categories"); shopItems = J.a(d, "items"); shopBalance = J.m(d, "balance"); }
            // 与 iOS 一致：默认停留在「全部」，不擅自切到服务器返回的第一个分类
            if (shopCat != null && !shopCat.isEmpty()) {
                boolean okCat = false;
                for (JSONObject c : shopCats) if (J.s(c, "id").equals(shopCat)) okCat = true;
                if (!okCat) shopCat = "";
            }
            if (shopCat == null) shopCat = "";
            shopLoaded = true;
            shopError = "";
            silent();
        });
    }

    public static void buyShop(JSONObject item, final Runnable after) {
        post("/api/shop/buy", J.obj("id", J.s(item, "id"), "qty", 1), (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "购买成功" : "购买失败"));
            loadShop(); loadMe();
            if (after != null) after.run();
        });
    }

    // ---------- 股市 ----------
    public static void loadStock(final Runnable done) {
        get("/api/stock", (r, err) -> {
            if (err != null) { toast(err); if (done != null) done.run(); return; }
            stockAvailable = J.b(r, "available");
            stockData = J.m(r, "data");
            if (done != null) done.run();
            silent();
        });
    }

    public static void stockAction(final JSONObject body, final Cb cb) {
        post("/api/stock", body, (r, err) -> {
            if (err != null) { if (cb != null) cb.done(null, err); return; }
            stockData = J.m(r, "data");
            if (cb != null) cb.done(r, J.b(r, "ok") ? null : J.s(r, "message", "操作失败"));
            silent();
        });
    }

    // ---------- 排行榜 ----------
    public static void loadRank(final String type, final Runnable done) {
        String t = (type == null || type.isEmpty()) ? rankType : type;
        if (t == null || t.isEmpty()) t = "coins";
        final String ft = t;
        get("/api/rank?type=" + Ui.web(ft), (r, err) -> {
            if (err != null) { rankList = new ArrayList<>(); toast(err); if (done != null) done.run(); return; }
            rankType = J.s(r, "type", ft);
            rankAvailable = J.b(r, "available", true);
            rankList = J.a(r, "list"); rankTime = J.d(r, "time");
            if (done != null) done.run();
            silent();
        });
    }

    // ---------- 反馈 ----------
    public static void loadMyReports() {
        get("/api/reports", (r, err) -> {
            if (r == null) return;
            reportsAvailable = J.b(r, "available"); myReports = J.a(r, "reports"); silent();
        });
    }

    public static void submitReport(String kind, String target, String reason) {
        final String k = ("report".equals(kind) || "feedback".equals(kind)) ? kind : "bug";
        target = target == null ? "" : target.trim();
        reason = reason == null ? "" : reason.trim();
        if ("report".equals(k) && target.isEmpty()) { toast("先写要举报谁"); return; }
        if (reason.isEmpty()) { toast("report".equals(k) ? "写一下举报理由" : "把情况写清楚再提交"); return; }
        post("/api/report", J.obj("kind", k, "target", "report".equals(k) ? target : "", "reason", reason), (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "已提交" : "提交失败"));
            if (J.b(r, "ok")) loadMyReports();
        });
    }

    // ---------- 转账 ----------
    public static void loadTransfer() {
        get("/api/transfer", (r, err) -> {
            if (r == null) return;
            transferAvailable = J.b(r, "available");
            if (r.has("coins")) { coins = J.d(r, "coins"); hasCoins = true; }
            if (r.has("points")) { points = J.i(r, "points"); hasPoints = true; }
            silent();
        });
    }

    public static void transfer(String type, String target, double amount, Cb done) {
        final String t = target == null ? "" : target.trim();
        if (t.isEmpty()) { if (done != null) done.done(null, "要转给谁？"); return; }
        if (amount <= 0) { if (done != null) done.done(null, "金额要大于 0"); return; }
        if (t.equalsIgnoreCase(name)) { if (done != null) done.done(null, "不能转给自己"); return; }
        post("/api/transfer", J.obj("type", type, "target", t, "amount", amount), (r, err) -> {
            if (err != null) { if (done != null) done.done(null, err); return; }
            String msg = J.s(r, "message", J.b(r, "ok") ? "已转账" : "转账失败");
            toast(msg);
            if (J.b(r, "ok")) { loadTransfer(); loadMe(); }
            if (done != null) done.done(r, msg);
            changed();
        });
    }

    // ---------- 管理：通用 ----------
    public static void adminTab(String t) { adminTab = t; changed(); }

    public static void loadStaff() {
        if (!canManage) return;
        get("/api/admin/staff", (r, err) -> {
            if (r != null) { staff = J.a(r, "staff"); silent(); }
            else if (canManage && err != null) toast(err);
        });
    }

    public static void searchPlayers(final String q) {
        final String key = q == null ? "" : q.trim();
        if (key.isEmpty()) { toast("先写个名字"); return; }
        get("/api/admin/players?q=" + Ui.web(key), (r, err) -> {
            if (err != null) { toast(err); return; }
            List<JSONObject> hits = J.a(r, "hits");
            searchResults = hits.isEmpty() ? J.a(r, "players") : hits;
            changed();
        });
    }

    public static void loadPlayerDetail(final String nm) {
        get("/api/admin/player?name=" + Ui.web(nm), (r, err) -> {
            if (err != null) { toast(err); return; }
            if (!J.b(r, "ok")) { toast(J.s(r, "message", "读不到这个玩家")); return; }
            detail = J.m(r, "data"); detailName = nm;
            detailPenalties = J.m(r, "penalties"); detailReports = J.a(r, "reports");
            silent();
        });
    }

    public static void penalty(final String op, final String type, final String nm, final int minutes, final String reason, final Runnable after) {
        post("/api/admin/penalty", J.obj("op", op, "type", type, "name", nm, "minutes", minutes, "reason", reason == null ? "" : reason), (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "已执行" : "失败"));
            if (J.b(r, "ok")) { if ("apply".equals(op) || "release".equals(op)) loadPlayerDetail(nm); loadPenalties(); }
            if (after != null) after.run();
            changed();
        });
    }

    public static void loadPenalties() {
        get("/api/admin/penalties", (r, err) -> {
            if (r != null) { penalties = J.a(r, "penalties"); silent(); }
        });
    }

    public static void loadAdminReports() {
        get("/api/admin/reports?filter=" + Ui.web(reportFilter), (r, err) -> {
            if (r == null) return;
            adminReports = J.a(r, "reports"); reportTotal = J.i(r, "count"); reportHandled = J.i(r, "handledCount");
            silent();
        });
    }

    public static void handleReport(String op, int id, String note) {
        post("/api/admin/report", J.obj("op", op, "id", id, "note", note == null ? "" : note), (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "已处理" : "失败"));
            if (J.b(r, "ok")) loadAdminReports();
            changed();
        });
    }

    public static void ban(final String nm, final String reason, final int minutes) {
        post("/api/admin/ban", J.obj("name", nm, "reason", reason, "minutes", minutes), (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "已封禁" : "封禁失败"));
            if (J.b(r, "ok")) { loadPlayerDetail(nm); loadPenalties(); }
            changed();
        });
    }

    public static void unban(final String nm) {
        post("/api/admin/unban", J.obj("name", nm), (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "已解封" : "解封失败"));
            if (J.b(r, "ok")) loadPlayerDetail(nm);
            changed();
        });
    }

    public static void recharge(final String nm, final String currency, final double amount) {
        post("/api/admin/recharge", J.obj("name", nm, "currency", currency, "amount", amount), (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "充值成功" : "充值失败"));
            if (J.b(r, "ok")) loadPlayerDetail(nm);
            changed();
        });
    }

    // ---------- 管理：假人 ----------
    public static void loadFakes() {
        get("/api/admin/fakes", (r, err) -> {
            if (r == null) return;
            fakesAvailable = J.b(r, "available"); fakes = J.a(r, "fakes"); fakeSettings = J.m(r, "settings");
            String gm = J.s(fakeSettings, "gamemode", "CREATIVE");
            fakeGamemode = gm.isEmpty() ? "CREATIVE" : gm;
            fakeInvuln = J.b(fakeSettings, "invulnerable");
            silent();
        });
    }

    public static void fakeOp(final String op, final String nm, final String key, final Boolean on) {
        JSONObject b = J.obj("op", op);
        try {
            if (nm != null && !nm.isEmpty()) b.put("name", nm);
            if (key != null && !key.isEmpty()) b.put("key", key);
            if (on != null) b.put("on", on ? "1" : "0");
        } catch (Exception ignore) {}
        post("/api/admin/fake", b, (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "完成" : "失败"));
            if (J.b(r, "ok")) loadFakes();
            changed();
        });
    }

    private static void fakeSet(final String key, final String value) {
        post("/api/admin/fake", J.obj("op", "set", "key", key, "value", value), (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "完成" : "失败"));
            if (J.b(r, "ok")) {
                respawnAllFakes();
                loadFakes();
            }
            changed();
        });
    }

    public static void respawnAllFakes() {
        for (JSONObject f : fakes) fakeOp("respawn", J.s(f, "name"), "", null);
    }

    public static void setFakeInvulnerable(boolean on) {
        fakeInvuln = on;
        fakeSet("invulnerable", on ? "true" : "false");
    }

    public static void setFakeGamemode(String mode) {
        fakeGamemode = mode;
        fakeSet("gamemode", mode);
    }

    // ---------- 管理：刷怪 / 控制台 / Linux ----------
    public static void loadSpawn() {
        get("/api/admin/spawn", (r, err) -> {
            if (r == null) return;
            spawnAvailable = J.b(r, "available"); spawnInfo = J.m(r, "data"); silent();
        });
    }

    public static void spawnAction(JSONObject body) {
        post("/api/admin/spawn", body, (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", "已改"));
            if (r.optJSONObject("data") != null) spawnInfo = J.m(r, "data");
            changed();
        });
    }

    public static void runCommand(final String cmd, final boolean su) {
        final String c = cmd == null ? "" : cmd.trim();
        if (c.isEmpty()) return;
        post(su ? "/api/admin/su" : "/api/admin/exec", J.obj("command", c), (r, err) -> {
            if (err != null) { suOk = false; suOutput = err; changed(); return; }
            suOk = J.b(r, "ok");
            StringBuilder lines = new StringBuilder();
            JSONArray a = J.arr(r, "output");
            for (int i = 0; i < a.length(); i++) { if (i > 0) lines.append('\n'); lines.append(a.optString(i)); }
            String msg = J.s(r, "message"), body = lines.toString();
            if (msg.isEmpty()) suOutput = body;
            else if (body.isEmpty()) suOutput = msg;
            else suOutput = msg + "\n" + body;
            changed();
        });
    }

    public static void loadLinux() {
        get("/api/admin/linux", (r, err) -> {
            if (r == null) { linuxAvailable = false; linuxPlugins = new ArrayList<>(); toast(err); changed(); return; }
            linuxPlugins = J.a(r, "plugins");
            linuxAvailable = r.isNull("available") ? true : J.b(r, "available", true);
            silent();
        });
    }

    public static void linuxOp(final String nm, final String op) {
        post("/api/admin/linux/op", J.obj("name", nm, "op", op), (r, err) -> {
            if (err != null) { toast(err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "完成" : "失败"));
            loadLinux();
            changed();
        });
    }

    public static void loadLinuxConfig(final String nm, final Cb cb) {
        get("/api/admin/linux/config?name=" + Ui.web(nm), cb);
    }

    public static void saveLinuxConfig(final String nm, final String text, final Cb cb) {
        post("/api/admin/linux/config", J.obj("name", nm, "text", text), (r, err) -> {
            if (err != null) { toast(err); if (cb != null) cb.done(null, err); return; }
            toast(J.s(r, "message", J.b(r, "ok") ? "已保存" : "保存失败"));
            if (J.b(r, "ok")) loadLinux();
            if (cb != null) cb.done(r, err);
            changed();
        });
    }

    // ---------- 轮询 ----------
    public static void tick() {
        if (!loggedIn) return;
        ticks++;
        loadChat();
        if (ticks % 3 == 0) loadOnline();
        if (MainActivity.get() != null && MainActivity.get().tab == 0 && ticks % 2 == 0) loadMe();
        if (MainActivity.get() != null && MainActivity.get().tab == 0 && !MainActivity.get().adminOpen && ticks % 4 == 0) loadMyReports();
        if (MainActivity.get() != null && (MainActivity.get().tab == 2 || MainActivity.get().stockOpen) && ticks % 3 == 0) loadStock(null);
        if (canManage && adminLive) {
            if ("staff".equals(adminTab)) loadStaff();
            else if ("report".equals(adminTab) && ticks % 2 == 0) loadAdminReports();
            else if ("penalty".equals(adminTab) && ticks % 2 == 0) loadPenalties();
            else if ("fake".equals(adminTab) && ticks % 4 == 0) loadFakes();
        }
    }

    /** 获取玩家的某个有效惩罚：banmsg/banmove/banblock/all/banworld:xxx */
    public static boolean hasPenalty(String key) {
        return detailPenalties.has(key) && !detailPenalties.isNull(key) && !"false".equals(String.valueOf(detailPenalties.opt(key)));
    }
}
