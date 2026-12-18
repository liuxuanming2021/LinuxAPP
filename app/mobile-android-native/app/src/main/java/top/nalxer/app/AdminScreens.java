package top.nalxer.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 管理页（原生控件实现，字段与 iOS AdminView 完全对齐）。 */
public final class AdminScreens {
    private AdminScreens() {}

    public static final String[] WORLD_KEYS = {"survival", "mcworld", "hub", "lost_xland"};
    public static final String[] WORLD_NAMES = {"粘液世界", "纯净世界", "主城（hub）", "LostXland"};
    private static final String[] SPAWN_CATS = {"monster", "creature", "water-creature", "ambient"};
    private static final String[] SPAWN_CAT_NAMES = {"怪物", "动物", "水生", "环境"};

    public static String openPlayer = null, openFake = null;
    static int tabIdx = 0;
    static boolean searchMode = false;
    static String searchQuery = "";
    static String consoleCmd = "";
    private static String autoKey = "";
    private static String lastHash = "";

    interface Sink { void on(String s); }
    interface BoolSink { void on(boolean b); }

    private static void watch(EditText e, final Sink cb) {
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { cb.on(s.toString()); }
        });
    }

    private static void gap(LinearLayout p, View c, float top) { Ui.addSpaced(p, c, top); }

    private static Button pbtn(String text, Runnable r) {
        Button b = Ui.accentBtn(text);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    private static Button gbtn(String text, Runnable r) {
        Button b = Ui.ghostBtn(text);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    private static Button dbtn(String text, Runnable r) {
        Button b = Ui.btn(text, Ui.chip(), Ui.red());
        b.setOnClickListener(v -> r.run());
        return b;
    }

    private static void err(TextView t, String msg) {
        t.setText(msg == null ? "" : msg);
        t.setVisibility(msg == null || msg.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private static LinearLayout.LayoutParams w1(int leftMarginDp) {
        LinearLayout.LayoutParams lp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (leftMarginDp > 0) lp.leftMargin = Ui.dp(leftMarginDp);
        return lp;
    }

    private static AlertDialog formDialog(final MainActivity a, String title, View content) {
        ScrollView sc = new ScrollView(a);
        LinearLayout wrap = Ui.col();
        wrap.setPadding(Ui.dp(18), Ui.dp(10), Ui.dp(18), Ui.dp(6));
        wrap.addView(content, Ui.match());
        sc.addView(wrap);
        AlertDialog d = Dialogs.b(a).setTitle(title).setView(sc).setNegativeButton("取消", null).create();
        if (a instanceof MainActivity) {
            final MainActivity m = (MainActivity) a;
            m.dialogOpen = true;
            d.setOnDismissListener(x -> m.dialogOpen = false);
        }
        d.show();
        return d;
    }

    // ================= 入口与页签 =================

    private static List<String[]> tabs() {
        List<String[]> ts = new ArrayList<>();
        ts.add(new String[]{"玩家", "staff"});
        ts.add(new String[]{"反馈与惩罚", "report"});
        if (Store.canFake) ts.add(new String[]{"假人", "fake"});
        if (Store.canManage) ts.add(new String[]{"刷怪", "spawn"});
        if (Store.canSu) ts.add(new String[]{"控制台", "console"});
        if (Store.isSuperUser()) ts.add(new String[]{"插件", "linux"});
        return ts;
    }

    private static void loadTab(String key, boolean force) {
        if ("staff".equals(key)) { Store.loadOnline(); Store.loadStaff(); }
        else if ("report".equals(key)) { Store.loadAdminReports(); Store.loadPenalties(); }
        else if ("fake".equals(key)) Store.loadFakes();
        else if ("spawn".equals(key)) Store.loadSpawn();
        else if ("linux".equals(key)) Store.loadLinux();
    }

    private static String hash() {
        if (openPlayer != null) return "P|" + openPlayer + "|" + Store.detail + "|" + Store.detailName + "|" + Store.detailPenalties + "|" + Store.detailReports;
        if (openFake != null) return "F|" + openFake + "|" + Store.fakes + "|" + Store.fakeInvuln + "|" + Store.fakeGamemode + "|" + Store.fakeSettings;
        StringBuilder sb = new StringBuilder();
        sb.append("T|").append(tabIdx).append('|').append(Store.staff).append(Store.online).append(Store.searchResults)
                .append(searchMode).append(searchQuery)
                .append(Store.penalties).append(Store.adminReports).append(Store.reportTotal).append(Store.reportHandled).append(Store.reportFilter)
                .append(Store.fakes).append(Store.fakeInvuln).append(Store.fakeGamemode).append(Store.fakeSettings)
                .append(Store.spawnInfo).append(Store.spawnAvailable)
                .append(Store.suOutput).append(Store.suOk)
                .append(Store.linuxAvailable).append(Store.linuxPlugins);
        return sb.toString();
    }

    private static void arm(final MainActivity a) {
        if (!(a instanceof MainActivity)) return;
        final MainActivity m = (MainActivity) a;
        m.liveUpdater = () -> {
            if (!m.adminOpen || m.dialogOpen) return;
            if (m.getCurrentFocus() instanceof EditText) return;
            String h = hash();
            if (!h.equals(lastHash)) {
                lastHash = h;
                m.rebuild(false);
            }
        };
    }

    static void resetState() {
        openPlayer = null; openFake = null; searchMode = false; autoKey = ""; lastHash = "";
    }

    public static View build(final MainActivity a) {
        LinearLayout root = Ui.col();
        root.setBackgroundColor(Ui.bg());
        if (openPlayer != null) {
            View v = playerDetail(a);
            lastHash = hash();
            arm(a);
            return v;
        }
        if (openFake != null) {
            View v = fakeDetail(a);
            lastHash = hash();
            arm(a);
            return v;
        }
        final List<String[]> ts = tabs();
        if (tabIdx < 0 || tabIdx >= ts.size()) tabIdx = 0;
        String key = ts.get(tabIdx)[1];
        Store.adminTab = key;

        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout strip = Ui.row();
        strip.setPadding(Ui.dp(12), Ui.dp(4), Ui.dp(12), Ui.dp(8));
        for (int i = 0; i < ts.size(); i++) {
            final int idx = i;
            boolean sel = i == tabIdx;
            TextView chip = Ui.tv(ts.get(i)[0], 13, sel ? Ui.accent() : Ui.text2(), sel);
            chip.setPadding(Ui.dp(13), Ui.dp(7), Ui.dp(13), Ui.dp(7));
            chip.setBackground(Ui.round(sel ? Ui.accentSoft() : Ui.chip(), 16));
            LinearLayout.LayoutParams lp = Ui.wrap();
            lp.rightMargin = Ui.dp(6);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                tabIdx = idx;
                searchMode = false;
                Store.adminTab = ts.get(idx)[1];
                loadTab(Store.adminTab, true);
                a.rebuild(true);
            });
            strip.addView(chip);
        }
        hs.addView(strip);
        root.addView(hs, Ui.match());

        ScrollView sc = new ScrollView(a);
        sc.setFillViewport(true);
        LinearLayout body = Ui.col();
        body.setPadding(Ui.dp(12), Ui.dp(4), Ui.dp(12), Ui.dp(20));
        sc.addView(body);
        root.addView(sc, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        if (!key.equals(autoKey)) {
            autoKey = key;
            loadTab(key, false);
        }
        if ("staff".equals(key)) playersBody(a, body);
        else if ("report".equals(key)) reportsBody(a, body);
        else if ("fake".equals(key)) fakesBody(a, body);
        else if ("spawn".equals(key)) spawnBody(a, body);
        else if ("console".equals(key)) consoleBody(a, body);
        else if ("linux".equals(key)) linuxBody(a, body);

        lastHash = hash();
        arm(a);
        return root;
    }

    // ================= 玩家 =================

    private static void playersBody(final MainActivity a, LinearLayout body) {
        LinearLayout sc = Ui.card(14);
        sc.setLayoutParams(Ui.match());
        sc.addView(Ui.label("搜玩家名字"));
        final EditText q = Ui.edit("玩家名字", searchQuery);
        watch(q, s -> searchQuery = s);
        gap(sc, q, 6);
        LinearLayout br = Ui.row();
        Button sb = pbtn("搜索", () -> {
            String v = searchQuery.trim();
            if (v.isEmpty()) { Store.toast("先写个名字"); return; }
            searchMode = true;
            Store.searchPlayers(v);
            a.rebuild(true);
        });
        br.addView(sb, w1(0));
        if (searchMode) {
            Button back = gbtn("返回", () -> {
                searchMode = false; searchQuery = "";
                Store.searchResults.clear();
                a.rebuild(true);
            });
            br.addView(back, w1(8));
        }
        gap(sc, br, 10);
        gap(body, sc, 0);

        if (searchMode) {
            LinearLayout card = Ui.card(14);
            card.setLayoutParams(Ui.match());
            gap(body, card, 12);
            card.addView(Ui.title("搜索结果（" + Store.searchResults.size() + "）", 16));
            if (Store.searchResults.isEmpty()) gap(card, Ui.small("没有找到这个名字"), 8);
            for (JSONObject p : Store.searchResults) {
                final String nm = J.s(p, "name", J.s(p, "id"));
                LinearLayout r = Ui.row();
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
                r.addView(Ui.tv(nm, 15, Ui.text(), true), w1(0));
                if (J.b(p, "banned")) {
                    LinearLayout.LayoutParams blp = Ui.wrap();
                    blp.rightMargin = Ui.dp(8);
                    r.addView(Ui.badge("已封禁", Ui.red()), blp);
                }
                r.addView(Ui.tv(J.b(p, "online") ? "在线" : "离线", 12, J.b(p, "online") ? Ui.green() : Ui.muted()));
                r.setOnClickListener(v -> openPlayerPage(a, nm));
                card.addView(r);
                card.addView(Ui.divider());
            }
            return;
        }

        LinearLayout oc = Ui.card(14);
        oc.setLayoutParams(Ui.match());
        gap(body, oc, 12);
        oc.addView(Ui.title("在线玩家（" + Store.online.size() + "）", 16));
        if (Store.online.isEmpty()) gap(oc, Ui.small("现在没人在线"), 8);
        for (JSONObject p : Store.online) {
            final String nm = J.s(p, "name", J.s(p, "id"));
            LinearLayout r = Ui.row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
            View dot = new View(a);
            dot.setBackground(Ui.round(Ui.green(), 99));
            r.addView(dot, new LinearLayout.LayoutParams(Ui.dp(8), Ui.dp(8)));
            LinearLayout.LayoutParams nlp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            nlp.leftMargin = Ui.dp(9);
            r.addView(Ui.tv(nm, 15, Ui.text(), true), nlp);
            String role = J.s(p, "role", "player");
            r.addView(Ui.tv(Ui.roleLabel(role), 12, Ui.muted()), Ui.margins(Ui.wrap(), 0, 0, 8, 0));
            r.addView(Ui.tv("›", 16, Ui.muted()));
            r.setOnClickListener(v -> openPlayerPage(a, nm));
            oc.addView(r);
            oc.addView(Ui.divider());
        }

        LinearLayout st = Ui.card(14);
        st.setLayoutParams(Ui.match());
        gap(body, st, 12);
        st.addView(Ui.title("管理层（" + Store.staff.size() + " 人，在不在线都列）", 16));
        if (Store.staff.isEmpty()) gap(st, Ui.small("没拿到管理层名单"), 8);
        for (JSONObject s : Store.staff) {
            final String nm = J.s(s, "name");
            int rank = J.i(s, "rank");
            String icon = rank == 1 ? "👑" : rank == 2 ? "🎖" : rank == 3 ? "🛡" : "🔧";
            boolean on = J.b(s, "online");
            LinearLayout r = Ui.row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
            r.addView(Ui.tv(icon, 15, Ui.text()), Ui.margins(Ui.wrap(), 0, 0, 6, 0));
            r.addView(Ui.tv(nm, 15, Ui.text(), true), w1(0));
            r.addView(Ui.tv(Ui.roleLabel(J.s(s, "role", "player")), 12, Ui.muted()), Ui.margins(Ui.wrap(), 0, 0, 8, 0));
            r.addView(Ui.tv(on ? "在线" : "离线", 12, on ? Ui.green() : Ui.muted()));
            r.setOnClickListener(v -> openPlayerPage(a, nm));
            st.addView(r);
            st.addView(Ui.divider());
        }
    }

    private static void openPlayerPage(MainActivity a, String nm) {
        openPlayer = nm;
        openFake = null;
        Store.detail = new JSONObject();
        Store.detailPenalties = new JSONObject();
        Store.detailReports = new ArrayList<>();
        Store.detailName = "";
        lastHash = "";
        Store.loadPlayerDetail(nm);
        a.rebuild(true);
    }

    private static View playerDetail(final MainActivity a) {
        ScrollView sc = new ScrollView(a);
        sc.setFillViewport(true);
        LinearLayout box = Ui.col();
        box.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(24));
        sc.addView(box);
        final String nm = openPlayer;
        TextView back = Ui.action("‹ 返回列表", Ui.accent());
        back.setOnClickListener(v -> { openPlayer = null; lastHash = ""; a.rebuild(true); });
        box.addView(back, Ui.wrap());

        boolean loading = Store.detailName.isEmpty() || !nm.equalsIgnoreCase(Store.detailName) || Store.detail.length() == 0;
        if (loading) {
            gap(box, Ui.title(nm, 20), 8);
            gap(box, Ui.small("正在读取玩家详情…"), 12);
            return sc;
        }
        JSONObject d = Store.detail;

        LinearLayout head = Ui.card(16);
        head.setLayoutParams(Ui.match());
        gap(box, head, 8);
        LinearLayout hr = Ui.row();
        hr.setGravity(Gravity.CENTER_VERTICAL);
        hr.addView(Ui.avatar(nm));
        LinearLayout hc = Ui.col();
        hc.setPadding(Ui.dp(12), 0, 0, 0);
        hc.addView(Ui.tv(nm, 20, Ui.text(), true));
        String idLabel = J.s(J.m(d, "identity"), "label");
        String roleRaw = !idLabel.isEmpty() ? idLabel : J.s(d, "role", "player");
        hc.addView(Ui.small(Ui.roleLabel(roleRaw)));
        hr.addView(hc, w1(0));
        boolean online = J.b(d, "online");
        hr.addView(Ui.badge(online ? "在线" : "离线", online ? Ui.green() : Ui.muted()));
        head.addView(hr);
        gap(box, Ui.small("玩家详情"), 2);

        LinearLayout info = Ui.card(14);
        info.setLayoutParams(Ui.match());
        gap(box, info, 12);
        info.addView(Ui.title("资料", 16));
        info.addView(Ui.infoRow("状态", online ? "在线" : "离线", online ? Ui.green() : Ui.muted()));
        info.addView(Ui.infoRow("身份", Ui.roleLabel(roleRaw)));
        info.addView(Ui.infoRow("金币", J.b(d, "hasCoins") ? Ui.money(J.d(d, "coins")) : "—"));
        info.addView(Ui.infoRow("点券", J.b(d, "hasPoints") ? String.valueOf(J.i(d, "points")) : "—"));
        info.addView(Ui.infoRow("等级", String.valueOf(J.i(d, "level"))));
        info.addView(Ui.infoRow("在线时长", Ui.round1(J.d(d, "playtimeHours")) + " 小时"));
        String team = J.plain(J.s(d, "team"));
        if (!team.isEmpty()) info.addView(Ui.infoRow("队伍", team));
        String titleName = J.plain(J.s(d, "titleName"));
        if (!titleName.isEmpty()) info.addView(Ui.infoRow("头衔", titleName));
        boolean banned = J.b(d, "banned");
        if (banned) info.addView(Ui.infoRow("封禁", J.s(d, "banReason", "已封禁"), Ui.red()));

        // 惩罚
        LinearLayout pen = Ui.card(14);
        pen.setLayoutParams(Ui.match());
        gap(box, pen, 12);
        pen.addView(Ui.title("惩罚", 16));
        final List<String> active = new ArrayList<>();
        for (String k : new String[]{"banmsg", "banmove", "banblock", "all"}) if (Store.hasPenalty(k)) active.add(k);
        for (String w : WORLD_KEYS) if (Store.hasPenalty("banworld:" + w)) active.add("banworld:" + w);
        if (active.isEmpty()) {
            if (Store.canBan || Store.canMute) gap(pen, pbtn("惩罚该玩家", () -> showPenaltyDialog(a, nm)), 10);
            else gap(pen, Ui.small("没有处罚权限"), 8);
        } else {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < active.size(); i++) { if (i > 0) sb.append("、"); sb.append(Ui.penaltyTitle(active.get(i))); }
            gap(pen, Ui.tv("生效中：" + sb, 14, Ui.orange(), true), 8);
            LinearLayout pr = Ui.row();
            Button rel = gbtn("解除惩罚", () -> {
                for (String k : active) Store.penalty("release", k, nm, 0, "", null);
            });
            Button again = pbtn("再惩罚一次", () -> showPenaltyDialog(a, nm));
            pr.addView(rel, w1(0));
            pr.addView(again, w1(10));
            gap(pen, pr, 10);
        }
        if (Store.canBan) {
            LinearLayout br = Ui.row();
            if (banned) {
                Button ub = gbtn("解封这个玩家", () -> Dialogs.confirm(a, "解封玩家", "确定解封 " + nm + "？", () -> Store.unban(nm)));
                br.addView(ub, w1(0));
            } else {
                Button bb = dbtn("封禁这个玩家", () -> showBanDialog(a, nm));
                br.addView(bb, w1(0));
            }
            Button wb = gbtn("禁止进入世界", () -> showWorldBanDialog(a, nm));
            br.addView(wb, w1(10));
            gap(pen, br, 10);
        }

        // 充值
        if (Store.canManage && !Store.isModeratorOnly) {
            LinearLayout rc = Ui.card(14);
            rc.setLayoutParams(Ui.match());
            gap(box, rc, 12);
            rc.addView(Ui.title("充值", 16));
            gap(rc, Ui.small("充值成功后该玩家会收到到账提示。"), 4);
            LinearLayout rr = Ui.row();
            Button rcCoin = pbtn("充值金币", () -> showRechargeDialog(a, nm, "coins"));
            Button rcPoint = pbtn("充值点卷", () -> showRechargeDialog(a, nm, "points"));
            rr.addView(rcCoin, w1(0));
            rr.addView(rcPoint, w1(10));
            gap(rc, rr, 10);
        }

        if (!Store.detailReports.isEmpty()) {
            LinearLayout rep = Ui.card(14);
            rep.setLayoutParams(Ui.match());
            gap(box, rep, 12);
            rep.addView(Ui.title("最近被举报", 16));
            for (int i = 0; i < Store.detailReports.size(); i++) {
                JSONObject r = Store.detailReports.get(i);
                boolean handled = J.b(r, "handled");
                String result = J.s(r, "result");
                LinearLayout top = Ui.row();
                top.setGravity(Gravity.TOP);
                top.addView(Ui.tv("#" + J.i(r, "id") + " " + J.s(r, "reason"), 14, Ui.text(), true), w1(0));
                String lab; int lc;
                if (!handled) { lab = "待处理"; lc = Ui.muted(); }
                else if ("reject".equals(result)) { lab = "已驳回"; lc = Ui.red(); }
                else { lab = "已接受"; lc = Ui.green(); }
                top.addView(Ui.tv(lab, 12, lc, true));
                gap(rep, top, i == 0 ? 8 : 12);
                rep.addView(Ui.small(reportTime(r)));
                String handler = J.s(r, "handler"), note = J.s(r, "note");
                StringBuilder meta = new StringBuilder();
                if (!handler.isEmpty()) meta.append("处理人 ").append(handler);
                if (!note.isEmpty()) { if (meta.length() > 0) meta.append(" · "); meta.append(note); }
                if (meta.length() > 0) rep.addView(Ui.small(meta.toString()));
            }
        }
        return sc;
    }

    private static void showPenaltyDialog(final MainActivity a, final String name) {
        final List<String> types = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        if (Store.canBan) {
            types.add("banmsg"); labels.add("禁言");
            types.add("banmove"); labels.add("禁止移动");
            types.add("banblock"); labels.add("禁止交互");
            types.add("all"); labels.add("全部限制");
        } else if (Store.canMute) {
            types.add("banmsg"); labels.add("禁言");
        } else {
            Store.toast("没有处罚权限");
            return;
        }
        LinearLayout box = Ui.col();
        box.addView(Ui.label("惩罚类型"));
        final int[] sel = {0};
        String[] lab = labels.toArray(new String[0]);
        gap(box, Ui.seg(lab, 0, i -> sel[0] = i), 6);
        box.addView(Ui.label("时长（分钟）"));
        final EditText minutes = Ui.numEdit("分钟", "10");
        gap(box, minutes, 6);
        box.addView(Ui.label("原因"));
        final EditText reason = Ui.edit("原因，比如：刷屏骂人", "");
        gap(box, reason, 6);
        gap(box, Ui.small(Store.canBan ? "管理员可填 1~43200 分钟；填 0 表示永久。" : "协管只能填 1~43200 分钟（最长 30 天），原因必须写。"), 8);
        final TextView err = Ui.tv("", 13, Ui.red());
        err.setVisibility(View.GONE);
        gap(box, err, 6);
        final AlertDialog[] holder = new AlertDialog[1];
        Button ok = pbtn("确定执行", () -> {
            int mval;
            try { mval = Integer.parseInt(minutes.getText().toString().trim()); }
            catch (Exception e) { err(err, "分钟数要填整数"); return; }
            String why = reason.getText().toString().trim();
            if (Store.canBan) {
                if (mval != 0 && (mval < 1 || mval > 43200)) { err(err, "管理员可填 1~43200 分钟；填 0 表示永久"); return; }
            } else {
                if (mval < 1 || mval > 43200) { err(err, "协管只能填 1~43200 分钟（最长 30 天）"); return; }
                if (why.isEmpty()) { err(err, "原因必须写"); return; }
            }
            Store.penalty("apply", types.get(sel[0]), name, mval, why.isEmpty() ? "App 操作" : why, null);
            if (holder[0] != null) holder[0].dismiss();
        });
        gap(box, ok, 12);
        holder[0] = formDialog(a, "惩罚 " + name, box);
    }

    private static void showWorldBanDialog(final MainActivity a, final String name) {
        LinearLayout box = Ui.col();
        box.addView(Ui.label("禁止进入的世界"));
        final int[] widx = {0};
        gap(box, Ui.seg(WORLD_NAMES, 0, i -> widx[0] = i), 6);
        box.addView(Ui.label("时长（分钟，留空 = 永久）"));
        final EditText minutes = Ui.numEdit("分钟，留空 = 永久", "");
        gap(box, minutes, 6);
        box.addView(Ui.label("原因"));
        final EditText reason = Ui.edit("原因", "禁止进入世界");
        gap(box, reason, 6);
        gap(box, Ui.small(Store.isModeratorOnly ? "协管只能填 1~43200 分钟（最长 30 天）。" : "分钟数留空 = 永久。被禁止的玩家无论是传送、res tp 还是插件传送，进入后都会被遣返主城并全屏提示。"), 8);
        final TextView err = Ui.tv("", 13, Ui.red());
        err.setVisibility(View.GONE);
        gap(box, err, 6);
        final AlertDialog[] holder = new AlertDialog[1];
        Button ok = pbtn("确定禁止", () -> {
            String ms = minutes.getText().toString().trim();
            int mval = 0;
            if (!ms.isEmpty()) {
                try { mval = Integer.parseInt(ms); } catch (Exception e) { err(err, "分钟数要填整数"); return; }
            }
            if (Store.isModeratorOnly) {
                if (mval < 1 || mval > 43200) { err(err, "协管只能填 1~43200 分钟（最长 30 天）"); return; }
            } else {
                if (mval != 0 && (mval < 1 || mval > 43200)) { err(err, "分钟数填 1~43200，留空或 0 为永久"); return; }
            }
            String why = reason.getText().toString().trim();
            if (why.isEmpty()) why = "禁止进入世界";
            Store.penalty("apply", "banworld:" + WORLD_KEYS[widx[0]], name, mval, why, null);
            if (holder[0] != null) holder[0].dismiss();
        });
        gap(box, ok, 12);
        holder[0] = formDialog(a, "禁止进入世界 · " + name, box);
    }

    private static void showRechargeDialog(final MainActivity a, final String name, String initCurrency) {
        LinearLayout box = Ui.col();
        box.addView(Ui.label("货币"));
        final String[] cur = {"points".equals(initCurrency) ? "points" : "coins"};
        gap(box, Ui.seg(new String[]{"金币（eco give）", "点卷（p give）"}, "points".equals(cur[0]) ? 1 : 0, i -> cur[0] = i == 0 ? "coins" : "points"), 6);
        box.addView(Ui.label("数量"));
        final EditText amount = Ui.numEdit("数量", "100");
        gap(box, amount, 6);
        gap(box, Ui.small("充值成功后该玩家会收到到账提示广播；点卷数量必须是整数。"), 8);
        final TextView err = Ui.tv("", 13, Ui.red());
        err.setVisibility(View.GONE);
        gap(box, err, 6);
        final AlertDialog[] holder = new AlertDialog[1];
        Button ok = pbtn("确认充值", () -> {
            double amt;
            try { amt = Double.parseDouble(amount.getText().toString().trim()); } catch (Exception e) { err(err, "数量要填数字"); return; }
            if (!(amt > 0)) { err(err, "数量必须大于 0"); return; }
            if ("points".equals(cur[0]) && amt != Math.rint(amt)) { err(err, "点卷数量必须是整数"); return; }
            Store.recharge(name, cur[0], amt);
            if (holder[0] != null) holder[0].dismiss();
        });
        gap(box, ok, 12);
        holder[0] = formDialog(a, "充值 · " + name, box);
    }

    private static void showBanDialog(final MainActivity a, final String name) {
        LinearLayout box = Ui.col();
        box.addView(Ui.label("封禁原因"));
        final EditText reason = Ui.edit("封禁原因（必填）", "");
        gap(box, reason, 6);
        box.addView(Ui.label("时长（分钟，0 = 永久）"));
        final EditText minutes = Ui.numEdit("分钟", "0");
        gap(box, minutes, 6);
        gap(box, Ui.small("分钟数留空按 0 算：0 表示永久封禁（只有管理员能永久，协管只能 1~43200 分钟）。"), 8);
        final TextView err = Ui.tv("", 13, Ui.red());
        err.setVisibility(View.GONE);
        gap(box, err, 6);
        final AlertDialog[] holder = new AlertDialog[1];
        Button ok = dbtn("确认封禁", () -> {
            String why = reason.getText().toString().trim();
            if (why.isEmpty()) { err(err, "封禁原因必填"); return; }
            String ms = minutes.getText().toString().trim();
            int mval = 0;
            if (!ms.isEmpty()) {
                try { mval = Integer.parseInt(ms); } catch (Exception e) { err(err, "分钟数要填整数"); return; }
            }
            if (Store.isModeratorOnly) {
                if (mval < 1 || mval > 43200) { err(err, "协管只能封 1~43200 分钟"); return; }
            } else if (mval != 0 && (mval < 1 || mval > 43200)) { err(err, "分钟数填 1~43200，0 为永久"); return; }
            Store.ban(name, why, mval);
            if (holder[0] != null) holder[0].dismiss();
        });
        gap(box, ok, 12);
        holder[0] = formDialog(a, "封禁 " + name, box);
    }

    // ================= 反馈与惩罚 =================

    private static String expireText(JSONObject p) {
        String expire = J.s(p, "expire");
        if (expire.isEmpty() || "永久".equals(expire) || "-1".equals(expire)) return "永久";
        return "到期 " + expire;
    }

    private static String kindLabel(JSONObject r) {
        String kt = J.s(r, "kindText");
        if (!kt.isEmpty()) return kt;
        String k = J.s(r, "kind");
        switch (k) {
            case "bug": return "问题反馈";
            case "feedback": return "建议";
            case "report": return "举报";
            default: return "其他";
        }
    }

    private static void reportsBody(final MainActivity a, LinearLayout body) {
        LinearLayout pc = Ui.card(14);
        pc.setLayoutParams(Ui.match());
        pc.addView(Ui.title("生效中的惩罚（" + Store.penalties.size() + "）", 16));
        if (Store.penalties.isEmpty()) gap(pc, Ui.small("现在没有生效中的惩罚"), 8);
        for (JSONObject p : Store.penalties) {
            final String who = J.s(p, "player");
            final String type = J.s(p, "type");
            LinearLayout r = Ui.row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
            LinearLayout col = Ui.col();
            col.addView(Ui.tv(who, 15, Ui.text(), true));
            col.addView(Ui.tv(Ui.penaltyTitle(type) + " · " + J.s(p, "reason"), 13, Ui.text2()));
            col.addView(Ui.small("执行者 " + J.s(p, "operator", "—") + " · " + expireText(p)));
            r.addView(col, w1(0));
            Button rel = dbtn("解除", () -> Store.penalty("release", type, who, 0, "", null));
            r.addView(rel, Ui.margins(Ui.wrap(), 8, 0, 0, 0));
            pc.addView(r);
            pc.addView(Ui.divider());
        }
        gap(body, pc, 0);

        final String[] fkeys = {"all", "pending", "handled"};
        final String[] flabels = {"全部", "待处理", "已处理"};
        int fsel = 0;
        for (int i = 0; i < fkeys.length; i++) if (fkeys[i].equals(Store.reportFilter)) fsel = i;
        gap(body, Ui.seg(flabels, fsel, i -> {
            Store.reportFilter = fkeys[i];
            Store.loadAdminReports();
            a.rebuild(true);
        }), 12);

        LinearLayout rc = Ui.card(14);
        rc.setLayoutParams(Ui.match());
        gap(body, rc, 12);
        rc.addView(Ui.title("反馈 · 共 " + Store.reportTotal + " 条 · 已处理 " + Store.reportHandled, 16));
        if (Store.adminReports.isEmpty()) gap(rc, Ui.small("没有反馈"), 8);
        for (int i = 0; i < Store.adminReports.size(); i++) {
            final JSONObject r = Store.adminReports.get(i);
            final int id = J.i(r, "id");
            boolean handled = J.b(r, "handled");
            String target = J.s(r, "target");
            LinearLayout top = Ui.row();
            top.setGravity(Gravity.TOP);
            top.addView(Ui.tv("#" + id + " " + kindLabel(r) + (target.isEmpty() ? "" : " → " + target), 14, Ui.text(), true), w1(0));
            top.addView(Ui.tv(handled ? "已处理" : "待处理", 12, handled ? Ui.muted() : Ui.orange(), true));
            gap(rc, top, i == 0 ? 8 : 14);
            rc.addView(Ui.tv(J.s(r, "reason"), 14, Ui.text2()));
            rc.addView(Ui.small(J.s(r, "reporter") + " · " + reportTime(r)));
            String note = J.s(r, "note");
            if (handled && !note.isEmpty()) rc.addView(Ui.small("处理说明：" + note));
            if (!handled) {
                LinearLayout br = Ui.row();
                Button ok = pbtn("受理", () -> showHandleDialog(a, r, "accept"));
                Button no = dbtn("驳回", () -> showHandleDialog(a, r, "reject"));
                br.addView(ok, w1(0));
                br.addView(no, w1(8));
                gap(rc, br, 8);
            }
            if (i < Store.adminReports.size() - 1) gap(rc, Ui.divider(), 12);
        }
    }

    private static void showHandleDialog(final MainActivity a, JSONObject r, final String op) {
        final int id = J.i(r, "id");
        LinearLayout box = Ui.col();
        box.addView(Ui.tv("#" + id + " " + kindLabel(r), 16, Ui.text(), true));
        String target = J.s(r, "target");
        if (!target.isEmpty()) box.addView(Ui.infoRow("对象", target));
        box.addView(Ui.infoRow("提交者", J.s(r, "reporter")));
        box.addView(Ui.infoRow("时间", reportTime(r)));
        gap(box, Ui.divider(), 6);
        gap(box, Ui.label("内容"), 8);
        gap(box, Ui.tv(J.s(r, "reason"), 14, Ui.text()), 2);
        gap(box, Ui.label("处理说明"), 12);
        final EditText note = Ui.edit("处理说明（可不填）", "");
        gap(box, note, 6);
        final AlertDialog[] holder = new AlertDialog[1];
        Button ok = pbtn("accept".equals(op) ? "受理这条" : "驳回这条", () -> {
            Store.handleReport(op, id, note.getText().toString().trim());
            if (holder[0] != null) holder[0].dismiss();
        });
        gap(box, ok, 12);
        holder[0] = formDialog(a, "处理反馈", box);
    }

    // ================= 假人 =================

    private static LinearLayout switchRow(String title, String sub, boolean checked, boolean enabled, final BoolSink cb) {
        LinearLayout row = Ui.row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
        LinearLayout col = Ui.col();
        col.addView(Ui.tv(title, 15, Ui.text(), true));
        col.addView(Ui.small(sub));
        row.addView(col, w1(0));
        Switch sw = new Switch(Ui.ctx);
        sw.setText("");
        sw.setChecked(checked);
        sw.setEnabled(enabled);
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> { if (isChecked != checked) cb.on(isChecked); });
        row.addView(sw, Ui.margins(Ui.wrap(), 10, 0, 0, 0));
        return row;
    }

    private static String fakeStatus(JSONObject f) {
        if (J.b(f, "enabled") && J.b(f, "running")) return "运行中";
        if (J.b(f, "enabled")) return "已启用，未加载";
        return "已停用";
    }

    private static int fakeStatusColor(JSONObject f) {
        return J.b(f, "enabled") && J.b(f, "running") ? Ui.green() : Ui.muted();
    }

    private static void fakesBody(final MainActivity a, LinearLayout body) {
        if (!Store.fakesAvailable) {
            LinearLayout c = Ui.card(14);
            c.setLayoutParams(Ui.match());
            gap(body, c, 0);
            gap(c, Ui.small("服务器没装假人插件，这一页暂时没用"), 4);
            return;
        }
        LinearLayout cfg = Ui.card(14);
        cfg.setLayoutParams(Ui.match());
        gap(body, cfg, 0);
        cfg.addView(Ui.title("配置", 16));
        String[] gmKeys = {"CREATIVE", "SURVIVAL", "ADVENTURE", "SPECTATOR"};
        String[] gmNames = {"创造", "生存", "冒险", "旁观"};
        int gsel = 0;
        for (int i = 0; i < gmKeys.length; i++) if (gmKeys[i].equalsIgnoreCase(Store.fakeGamemode)) gsel = i;
        gap(cfg, Ui.label("游戏模式"), 10);
        gap(cfg, Ui.seg(gmNames, gsel, i -> Store.setFakeGamemode(gmKeys[i])), 6);
        gap(cfg, switchRow("无敌", "打开后打不掉血（新假人生效，已召唤的自动重生）", Store.fakeInvuln, true, on -> Store.setFakeInvulnerable(on)), 8);
        gap(cfg, Ui.small("改完会自动把已经召唤出来的假人各重生一次，设置马上生效。"), 6);

        LinearLayout lc = Ui.card(14);
        lc.setLayoutParams(Ui.match());
        gap(body, lc, 12);
        lc.addView(Ui.title("假人（" + Store.fakes.size() + "）", 16));
        if (Store.fakes.isEmpty()) gap(lc, Ui.small("还没有假人"), 8);
        for (JSONObject f : Store.fakes) {
            final String fn = J.s(f, "name");
            LinearLayout r = Ui.row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
            r.addView(Ui.tv(fn, 15, Ui.text(), true), w1(0));
            r.addView(Ui.tv(fakeStatus(f), 12, fakeStatusColor(f)));
            r.addView(Ui.tv(" ›", 15, Ui.muted()));
            r.setOnClickListener(v -> { openFake = fn; lastHash = ""; a.rebuild(true); });
            lc.addView(r);
            lc.addView(Ui.divider());
        }
        gap(lc, Ui.small("点一个假人进去看详情：坐标、创建信息、它自己的开关，还有重生 / 移除。"), 8);

        LinearLayout add = Ui.card(14);
        add.setLayoutParams(Ui.match());
        gap(body, add, 12);
        add.addView(Ui.title("加一个假人", 16));
        final EditText name = Ui.edit("假人名字", "");
        gap(add, name, 8);
        Button addBtn = pbtn("添加", () -> {
            String nm = name.getText().toString().trim();
            if (nm.isEmpty()) { Store.toast("先填个名字"); return; }
            Store.fakeOp("add", nm, "", null);
        });
        gap(add, addBtn, 10);
    }

    private static JSONObject findFake(String nm) {
        for (JSONObject f : Store.fakes) if (nm.equalsIgnoreCase(J.s(f, "name"))) return f;
        return null;
    }

    private static String fmtNum(JSONObject o, String key) {
        String v = J.s(o, key);
        if (v.isEmpty()) return "—";
        try {
            double d = Double.parseDouble(v);
            if (d == Math.rint(d) && Math.abs(d) < 1e15) return String.valueOf((long) d);
            return String.valueOf(d);
        } catch (Exception e) { return v; }
    }

    private static View fakeDetail(final MainActivity a) {
        ScrollView sc = new ScrollView(a);
        sc.setFillViewport(true);
        LinearLayout box = Ui.col();
        box.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(24));
        sc.addView(box);
        final String nm = openFake;
        TextView back = Ui.action("‹ 返回假人列表", Ui.accent());
        back.setOnClickListener(v -> { openFake = null; lastHash = ""; a.rebuild(true); });
        box.addView(back, Ui.wrap());
        final JSONObject f = findFake(nm);
        if (f == null) {
            gap(box, Ui.title(nm, 20), 8);
            gap(box, Ui.small("找不到这个假人（可能已被移除），正在刷新列表…"), 10);
            Store.loadFakes();
            return sc;
        }
        LinearLayout head = Ui.card(16);
        head.setLayoutParams(Ui.match());
        gap(box, head, 8);
        LinearLayout hr = Ui.row();
        hr.setGravity(Gravity.CENTER_VERTICAL);
        hr.addView(Ui.avatar(nm));
        LinearLayout hc = Ui.col();
        hc.setPadding(Ui.dp(12), 0, 0, 0);
        hc.addView(Ui.tv(nm, 20, Ui.text(), true));
        hc.addView(Ui.small(fakeStatus(f)));
        hr.addView(hc, w1(0));
        hr.addView(Ui.badge(fakeStatus(f), fakeStatusColor(f)));
        head.addView(hr);

        LinearLayout ctl = Ui.card(14);
        ctl.setLayoutParams(Ui.match());
        gap(box, ctl, 12);
        ctl.addView(Ui.title("这个假人", 16));
        ctl.addView(switchRow("启用", "关掉后它从服务器上撤下来，记录留着", J.b(f, "enabled"), true, on -> Store.fakeOp("toggle", nm, "enabled", on)));
        ctl.addView(switchRow("区块常驻", "让它所在区块一直加载", J.b(f, "loaded"), true, on -> Store.fakeOp("toggle", nm, "load", on)));
        ctl.addView(switchRow("模拟刷怪", "按假人周围刷怪（挂机刷怪塔用）", J.b(f, "mobSpawning"), true, on -> Store.fakeOp("toggle", nm, "spawn", on)));
        ctl.addView(switchRow("只刷黑屋", "只在封闭空间里刷", J.b(f, "requireCovered"), true, on -> Store.fakeOp("toggle", nm, "covered", on)));
        ctl.addView(switchRow("无敌", "全局设置，改了会把这个假人也重生一次，马上生效", Store.fakeInvuln, true, on -> {
            Store.setFakeInvulnerable(on);
            Store.main.postDelayed(() -> Store.fakeOp("respawn", nm, "", null), 600);
        }));
        gap(ctl, Ui.small("「无敌」是全局设置，改了会把这个假人也重生一次，马上生效。"), 6);

        LinearLayout info = Ui.card(14);
        info.setLayoutParams(Ui.match());
        gap(box, info, 12);
        info.addView(Ui.title("信息", 16));
        info.addView(Ui.infoRow("UUID", J.s(f, "uuid", "—")));
        info.addView(Ui.infoRow("世界", J.s(f, "world", "—")));
        boolean hasCoords = f.has("x") && !f.isNull("x");
        info.addView(Ui.infoRow("坐标", hasCoords ? fmtNum(f, "x") + ", " + fmtNum(f, "y") + ", " + fmtNum(f, "z") : "—"));
        info.addView(Ui.infoRow("创建者", J.s(f, "creator", "—")));
        double ct = J.d(f, "createTime");
        String ctText = "—";
        if (ct > 0) {
            long ms = (long) ct;
            // 服务端给的是毫秒时间戳（13 位）；只有 10 位的秒级时间戳才需要乘 1000
            if (ms < 100000000000L) ms *= 1000L;
            ctText = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date(ms));
        }
        info.addView(Ui.infoRow("创建时间", ctText));
        info.addView(Ui.infoRow("运行中", J.b(f, "running") ? "是" : "否"));

        gap(box, pbtn("重生一次（换皮肤 / 应用新设置）", () -> Store.fakeOp("respawn", nm, "", null)), 14);
        gap(box, dbtn("移除这个假人", () -> Dialogs.confirm(a, "移除假人", "移除后这个假人就不在服务器上了，要再回来得重新添加。", () -> {
            openFake = null;
            Store.fakeOp("remove", nm, "", null);
            a.rebuild(true);
        })), 10);
        gap(box, Ui.small("游戏模式、无敌是全局设置，在上一页的「配置」里改，改完对新生效，已有的点一次重生就行。"), 8);
        return sc;
    }

    // ================= 刷怪 =================

    private static void spawnBody(final MainActivity a, LinearLayout body) {
        if (!Store.spawnAvailable) {
            LinearLayout c = Ui.card(14);
            c.setLayoutParams(Ui.match());
            gap(body, c, 0);
            gap(c, Ui.small("服务器没装 LinuxSpawn，或者版本低于 26.11.16（没有联动接口）"), 4);
            return;
        }
        JSONObject info = Store.spawnInfo;
        LinearLayout ov = Ui.card(14);
        ov.setLayoutParams(Ui.match());
        gap(body, ov, 0);
        ov.addView(Ui.title("刷怪接管（LinuxSpawn）", 16));
        ov.addView(Ui.infoRow("接管状态", J.b(info, "enabled") ? "已接管原版刷怪" : "已关闭"));
        ov.addView(Ui.infoRow("服务器 TPS", String.format(Locale.US, "%.1f", J.d(info, "tps"))));
        ov.addView(Ui.infoRow("单 tick 上限", J.i(info, "maxCycles") + " 轮"));
        ov.addView(Ui.infoRow("低 TPS 保护", J.b(info, "safetyEnabled") ? "低于 " + J.d(info, "minTps") + " 自动暂停补刷" : "已关闭"));
        JSONObject cleaner = J.m(info, "cleaner");
        String cleanText = J.b(cleaner, "auto") ? "每 " + J.i(cleaner, "interval") + " 秒，剩 " + Math.max(0, J.i(cleaner, "remaining")) + " 秒" : "已关闭";
        ov.addView(Ui.infoRow("自动清理", cleanText));

        List<JSONObject> worlds = J.a(info, "worlds");
        for (JSONObject w : worlds) {
            final String wname = J.s(w, "name");
            boolean managed = J.b(w, "managed");
            LinearLayout wc = Ui.card(14);
            wc.setLayoutParams(Ui.match());
            gap(body, wc, 12);
            LinearLayout h = Ui.row();
            h.setGravity(Gravity.CENTER_VERTICAL);
            h.addView(Ui.tv(wname, 16, Ui.text(), true), w1(0));
            h.addView(Ui.badge(managed ? "接管中" : "不接管", managed ? Ui.green() : Ui.muted()));
            wc.addView(h);
            gap(wc, Ui.small(J.i(w, "players") + " 人在线"), 2);
            JSONObject stats = J.m(w, "stats");
            JSONObject mst = stats.optJSONObject("monster");
            if (mst != null && mst.length() > 0) {
                String st = String.format(Locale.US, "怪物：每秒 %.2f 轮原版循环，生成 %.2f 只/秒，单轮 %.2f ms",
                        J.d(mst, "cyclesPerSecond"), J.d(mst, "mobsPerSecond"), J.d(mst, "millisPerCycle"));
                gap(wc, Ui.small(st), 4);
            }
            final JSONObject mult = J.m(w, "multipliers");
            for (int i = 0; i < SPAWN_CATS.length; i++) {
                final String cat = SPAWN_CATS[i];
                final String catName = SPAWN_CAT_NAMES[i];
                final double val = J.d(mult, cat, 1.0);
                LinearLayout r = Ui.row();
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setPadding(0, Ui.dp(10), 0, Ui.dp(10));
                r.addView(Ui.tv(catName, 15, Ui.text()), w1(0));
                String vs = val == Math.rint(val) ? String.format(Locale.US, "%.0f ×", val) : String.format(Locale.US, "%.2f ×", val);
                r.addView(Ui.tv(vs, 15, Ui.accent(), true));
                r.addView(Ui.tv("  ›", 15, Ui.muted()));
                r.setOnClickListener(v -> showSpawnEditDialog(a, wname, cat, catName, val));
                wc.addView(r);
                wc.addView(Ui.divider());
            }
            gap(wc, gbtn("清理这个世界的自然怪物", () -> Store.spawnAction(J.obj("action", "clean", "world", wname))), 10);
        }
        LinearLayout actions = Ui.col();
        gap(body, actions, 12);
        gap(actions, gbtn("全部世界各清理一次", () -> {
            for (JSONObject w : J.a(Store.spawnInfo, "worlds")) Store.spawnAction(J.obj("action", "clean", "world", J.s(w, "name")));
        }), 0);
        gap(actions, gbtn("让 LinuxSpawn 重读 config.yml", () -> Store.spawnAction(J.obj("action", "reload"))), 8);
    }

    private static void showSpawnEditDialog(final MainActivity a, final String world, final String cat, String catName, double cur) {
        LinearLayout box = Ui.col();
        box.addView(Ui.tv(world + " 的" + catName + "倍率", 15, Ui.text(), true));
        box.addView(Ui.label("倍率"));
        String init = cur == Math.rint(cur) ? String.valueOf((long) cur) : String.valueOf(cur);
        final EditText ed = Ui.numEdit("比如 1.0", init);
        gap(box, ed, 6);
        gap(box, Ui.small("1.0 = 原版频率，2.0 = 两倍，0.5 = 一半，0 = 该类别完全不刷。改完立即生效，配置会写回 LinuxSpawn 的 config.yml。"), 8);
        final TextView err = Ui.tv("", 13, Ui.red());
        err.setVisibility(View.GONE);
        gap(box, err, 6);
        final AlertDialog[] holder = new AlertDialog[1];
        Button ok = pbtn("保存", () -> {
            double v;
            try { v = Double.parseDouble(ed.getText().toString().trim()); } catch (Exception e) { err(err, "倍率必须是数字"); return; }
            if (Double.isNaN(v) || v < 0) { err(err, "倍率必须是 0 或正数"); return; }
            Store.spawnAction(J.obj("action", "set", "world", world, "category", cat, "value", String.valueOf(v)));
            if (holder[0] != null) holder[0].dismiss();
        });
        gap(box, ok, 12);
        holder[0] = formDialog(a, "修改刷怪倍率", box);
    }

    // ================= 控制台 =================

    private static void consoleBody(final MainActivity a, LinearLayout body) {
        LinearLayout c = Ui.card(14);
        c.setLayoutParams(Ui.match());
        gap(body, c, 0);
        c.addView(Ui.title("服务器控制台（以服务器身份执行，仅服主）", 16));
        final EditText cmd = Ui.edit("比如：say 大家好", consoleCmd);
        watch(cmd, s -> consoleCmd = s);
        gap(c, cmd, 10);
        gap(c, pbtn("执行", () -> Store.runCommand(consoleCmd, true)), 10);

        LinearLayout out = Ui.card(14);
        out.setLayoutParams(Ui.match());
        gap(body, out, 12);
        out.addView(Ui.title("输出", 16));
        TextView tv = Ui.tv(Store.suOutput.isEmpty() ? "（还没有输出）" : Store.suOutput, 12, Store.suOutput.isEmpty() ? Ui.muted() : (Store.suOk ? Ui.text() : Ui.red()), false);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        tv.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(10), Ui.dp(10));
        tv.setBackground(Ui.round(Ui.chip(), 10));
        gap(out, tv, 8);
    }

    // ================= 插件 =================

    private static void linuxBody(final MainActivity a, LinearLayout body) {
        if (!Store.linuxAvailable) {
            LinearLayout c = Ui.card(14);
            c.setLayoutParams(Ui.match());
            gap(body, c, 0);
            c.addView(Ui.title("还没有数据", 16));
            gap(c, Ui.small("读不到插件列表：先点右上角刷新，或者确认服务器装了 Linux 系插件。"), 6);
            return;
        }
        if (Store.linuxPlugins.isEmpty()) {
            LinearLayout c = Ui.card(14);
            c.setLayoutParams(Ui.match());
            gap(body, c, 0);
            c.addView(Ui.title("没有插件", 16));
            gap(c, Ui.small("服上没找到 Linux 开头的插件。"), 6);
            return;
        }
        for (JSONObject p : Store.linuxPlugins) {
            final String nm = J.s(p, "name");
            final boolean loaded = J.b(p, "loaded");
            boolean hasConfig = J.b(p, "hasConfig");
            int size = J.i(p, "configSize");
            LinearLayout c = Ui.card(14);
            c.setLayoutParams(Ui.match());
            LinearLayout top = Ui.row();
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(Ui.tv(nm, 16, Ui.text(), true), w1(0));
            top.addView(Ui.tv(loaded ? "运行中" : "已停用", 12, loaded ? Ui.green() : Ui.muted(), true));
            c.addView(top);
            c.addView(Ui.small("v" + J.s(p, "version") + (hasConfig ? " · config.yml " + size + " 字节" : " · 没有 config.yml")));
            LinearLayout br = Ui.row();
            Button tg = gbtn(loaded ? "停用" : "启用", () -> Store.linuxOp(nm, loaded ? "disable" : "enable"));
            Button rl = gbtn("重载配置", () -> Store.linuxOp(nm, "reload"));
            br.addView(tg, w1(0));
            br.addView(rl, w1(6));
            if (hasConfig) {
                Button ed = pbtn("改配置", () -> openLinuxConfigDialog(a, nm));
                br.addView(ed, w1(6));
            }
            gap(c, br, 10);
            gap(body, c, 12);
        }
    }

    private static void openLinuxConfigDialog(final MainActivity a, final String nm) {
        final LinearLayout content = Ui.col();
        ProgressBar pb = new ProgressBar(a);
        content.addView(pb, new LinearLayout.LayoutParams(Ui.dp(36), Ui.dp(36)));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(8);
        content.addView(Ui.small("正在读取 config.yml…"), plp);
        final AlertDialog[] holder = new AlertDialog[1];
        holder[0] = formDialog(a, nm + " / config.yml", content);
        Store.loadLinuxConfig(nm, (r, e) -> {
            if (holder[0] == null || !holder[0].isShowing()) return;
            content.removeAllViews();
            if (e != null) {
                content.addView(Ui.tv(e, 14, Ui.red()));
                return;
            }
            if (r == null || !r.has("text")) {
                content.addView(Ui.tv(J.s(r, "message", "读不到配置"), 14, Ui.red()));
                return;
            }
            final EditText ed = Ui.editMulti("", J.s(r, "text"));
            ed.setTypeface(Typeface.MONOSPACE);
            ed.setTextSize(12);
            ed.setMinLines(12);
            ed.setGravity(Gravity.TOP | Gravity.START);
            content.addView(ed, Ui.match());
            gap(content, Ui.small("保存前服务端会先做 YAML 语法检查，通过才写盘，并留一份 config.yml.app-bak。"), 8);
            final TextView err = Ui.tv("", 13, Ui.red());
            err.setVisibility(View.GONE);
            gap(content, err, 6);
            LinearLayout br = Ui.row();
            Button cancel = gbtn("取消", () -> { if (holder[0] != null) holder[0].dismiss(); });
            Button save = pbtn("保存", () -> {
                Store.saveLinuxConfig(nm, ed.getText().toString(), (rr, ee) -> {
                    if (ee != null) { err(err, ee); return; }
                    if (rr != null && J.b(rr, "ok")) { if (holder[0] != null) holder[0].dismiss(); }
                    else err(err, J.s(rr, "message", "保存失败"));
                });
            });
            br.addView(cancel, w1(0));
            br.addView(save, w1(10));
            gap(content, br, 12);
        });
    }

    /** 举报/反馈的时间：服务端返回毫秒时间戳时按本地时区显示，已经是可读文本就原样显示。 */
    private static String reportTime(JSONObject r) {
        String t = J.s(r, "time").trim();
        if (t.matches("\\d{10,}")) {
            try {
                long v = Long.parseLong(t);
                if (v < 100000000000L) v *= 1000L;
                return Ui.day(v);
            } catch (Exception ignore) {}
        }
        return t;
    }
}
