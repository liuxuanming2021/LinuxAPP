package top.nalxer.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** 原生界面：登录、我的、社交（公屏/私聊/队伍聊天/队伍）、商店、头衔、更多。 */
public final class Screens {
    private Screens() {}
    public static int chatSub = 0;     // 0 公屏 1 私聊 2 队伍频道 3 队伍
    public static int reportKind = 0;  // 0 bug 1 feedback 2 report
    // 聊天页的视图引用：轮询只做原地局部刷新，绝不整页重建（否则会丢焦点、收键盘、跳回顶部）
    private static LinearLayout chatMsgs, chatChips;
    private static ScrollView chatMsgScroll;
    private static TextView chatOnlineCount;
    private static EditText chatInput;
    private static boolean chatStickBottom = true, chatTouching = false;
    private static String chatLastShown = "", chatLastSig = "", chatOnlineSig = "";
    // 私聊页自己的视图引用：好友条、气泡、输入条都原地刷新，不随轮询重建
    private static LinearLayout privateChatMsgs, privateChatChips;
    private static ScrollView privateMsgScroll;
    private static EditText privateInput;
    private static Button privateSend;
    private static TextView privateNotice, privateCounter, privatePeerName, privatePeerState, privateFriendSummary;
    private static boolean privateStickBottom = true, privateTouching = false;
    private static String privateFriendsSig = "", privateThreadSig = "", privateInputFriend = "", privateLastShown = "", privateShownFriend = "";

    public static boolean isChatFeed() { return chatSub == 0 || chatSub == 2; }
    public static boolean isLiveChat() { return chatSub >= 0 && chatSub <= 2; }

    private static LinearLayout page() {
        LinearLayout l = Ui.col();
        l.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(32));
        return l;
    }
    private static View scroll(LinearLayout content) {
        ScrollView s = Ui.scroll(content, 0);
        s.setClipToPadding(false);
        return s;
    }
    private static void gap(LinearLayout parent, View child, float top) {
        Ui.addSpaced(parent, child, top);
    }
    private static String plain(String s) { return J.plain(s == null ? "" : s); }

    private static View tag(String text, int color) { return Ui.badge(text, color); }

    // 服务端提交记录使用 handled(boolean) + result(accepted/rejected)，没有 status 字段。
    private static boolean reportHandled(JSONObject r) {
        if (r == null) return false;
        String st = J.s(r, "status").trim().toLowerCase(Locale.ROOT);
        if (st.equals("handled") || st.equals("resolved") || st.equals("accepted") || st.equals("rejected")) return true;
        if (st.equals("pending") || st.equals("open") || st.equals("unhandled")) return false;
        return J.b(r, "handled");
    }

    private static boolean reportRejected(JSONObject r) {
        if (!reportHandled(r)) return false;
        String res = J.s(r, "result").trim().toLowerCase(Locale.ROOT);
        if (res.equals("rejected") || res.equals("reject") || res.equals("denied") || res.equals("refused") || res.equals("declined")) return true;
        String st = J.s(r, "status").trim().toLowerCase(Locale.ROOT);
        return st.equals("rejected") || st.equals("reject");
    }

    // =====================================================================
    // 登录
    // =====================================================================
    public static View login(Activity a) {
        LinearLayout root = Ui.col();
        root.setPadding(Ui.dp(20), Ui.dp(20), Ui.dp(20), Ui.dp(20));

        // 顶部留白 40dp（对齐 iOS LoginView 的 Spacer）
        root.addView(Ui.spacer(40));

        // 84x84 白色圆角标志容器 + 66x66 AppMark（与 iOS 原生版同一套资源）
        FrameLayout logoBox = new FrameLayout(a);
        logoBox.setBackground(Ui.round(Color.WHITE, 20));
        logoBox.setElevation(Ui.dp(8));
        ImageView mark = new ImageView(a);
        mark.setImageResource(R.drawable.app_mark);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logoBox.addView(mark, new FrameLayout.LayoutParams(Ui.dp(66), Ui.dp(66), Gravity.CENTER));
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(Ui.dp(84), Ui.dp(84));
        boxLp.gravity = Gravity.CENTER_HORIZONTAL;
        logoBox.setLayoutParams(boxLp);
        gap(root, logoBox, 18);

        // LinuxAPP + 副标题（居中）
        LinearLayout brand = Ui.col();
        brand.setGravity(Gravity.CENTER_HORIZONTAL);
        brand.setLayoutParams(Ui.match());
        TextView title = Ui.tv("LinuxAPP", 26, Ui.text(), true, Gravity.CENTER);
        LinearLayout.LayoutParams tlp = Ui.wrap();
        tlp.gravity = Gravity.CENTER_HORIZONTAL;
        brand.addView(title, tlp);
        TextView sub = Ui.tv("服务器数据 · 手机版", 13, Ui.muted(), false, Gravity.CENTER);
        LinearLayout.LayoutParams slp = Ui.wrap();
        slp.gravity = Gravity.CENTER_HORIZONTAL;
        slp.topMargin = Ui.dp(4);
        brand.addView(sub, slp);
        gap(root, brand, 18);

        // 三个 LabeledField：服务器接口 / 游戏 ID / 密码
        LinearLayout fields = Ui.col();
        fields.setLayoutParams(Ui.match());
        final EditText server = loginField(fields, "服务器接口", "https://服务器IP:49283", Store.serverText, false, true, true);
        final EditText nm = loginField(fields, "游戏 ID", "你在服务器里的名字", Store.loginName, false, false, false);
        final EditText pw = loginField(fields, "密码", "进游戏用的那个密码", Store.loginPass, true, false, false);
        gap(root, fields, 18);

        server.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a0, int b0, int c0) {}
            public void onTextChanged(CharSequence s, int a0, int b0, int c0) {}
            public void afterTextChanged(Editable e) { Store.serverText = e.toString(); }
        });
        nm.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a0, int b0, int c0) {}
            public void onTextChanged(CharSequence s, int a0, int b0, int c0) {}
            public void afterTextChanged(Editable e) { Store.loginName = e.toString(); }
        });
        pw.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a0, int b0, int c0) {}
            public void onTextChanged(CharSequence s, int a0, int b0, int c0) {}
            public void afterTextChanged(Editable e) { Store.loginPass = e.toString(); }
        });

        // 用户协议：必须勾选；点击《用户协议》用系统浏览器打开官网协议页
        LinearLayout agreeRow = Ui.row();
        agreeRow.setGravity(Gravity.TOP);
        agreeRow.setPadding(Ui.dp(2), 0, Ui.dp(2), 0);
        final CheckBox cb = new CheckBox(a);
        cb.setText("");
        cb.setChecked(Store.loginAgreed);
        cb.setPadding(0, 0, 0, 0);
        cb.setMinWidth(0); cb.setMinimumWidth(0);
        cb.setMinHeight(0); cb.setMinimumHeight(0);
        int[][] tintStates = new int[][]{ new int[]{ android.R.attr.state_checked }, new int[]{} };
        cb.setButtonTintList(new ColorStateList(tintStates, new int[]{ Ui.accent(), Ui.muted() }));
        agreeRow.addView(cb, Ui.wrap());
        LinearLayout agreeText = Ui.row();
        agreeText.setGravity(Gravity.CENTER_VERTICAL);
        agreeText.addView(Ui.tv("我已阅读并同意", 13, Ui.text2()));
        TextView terms = Ui.tv("《用户协议》", 13, Ui.accent(), true);
        terms.setPadding(Ui.dp(1), 0, 0, 0);
        terms.setClickable(true);
        terms.setOnClickListener(v -> openUrl(a, "https://nalxer.top/terms.html"));
        agreeText.addView(terms);
        LinearLayout.LayoutParams atLp = Ui.wrap();
        atLp.leftMargin = Ui.dp(4);
        atLp.topMargin = Ui.dp(5);
        agreeRow.addView(agreeText, atLp);
        agreeRow.setLayoutParams(Ui.match());
        gap(root, agreeRow, 18);

        // 登录主按钮
        final Button loginBtn = Ui.btn(Store.busy ? "登录中…" : "登录", Ui.accent(), Color.WHITE);
        loginBtn.setTextSize(16);
        loginBtn.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
        loginBtn.setBackground(Ui.round(Ui.accent(), 14));
        loginBtn.setLayoutParams(Ui.match());
        loginBtn.setEnabled(Store.loginAgreed && !Store.busy);
        loginBtn.setAlpha(Store.loginAgreed ? 1f : 0.55f);
        gap(root, loginBtn, 18);

        cb.setOnCheckedChangeListener((v, checked) -> {
            Store.loginAgreed = checked;
            loginBtn.setEnabled(checked && !Store.busy);
            loginBtn.setAlpha(checked ? 1f : 0.55f);
        });

        // 测试连接（整宽卡片色按钮）
        Button testBtn = Ui.btn("测试连接", Ui.card(), Ui.text());
        testBtn.setTextSize(16);
        testBtn.setTypeface(Typeface.DEFAULT);
        testBtn.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        testBtn.setBackground(Ui.round(Ui.card(), 14));
        testBtn.setLayoutParams(Ui.match());
        gap(root, testBtn, 18);

        // 错误信息（左对齐红字）
        final TextView err = Ui.tv(Store.errorText, 13, Ui.red());
        err.setLayoutParams(Ui.match());
        err.setVisibility(Store.errorText.isEmpty() ? View.GONE : View.VISIBLE);
        gap(root, err, 18);

        // 需要升级提示
        if (!Store.upgradeNotice.isEmpty()) {
            LinearLayout up = Ui.col();
            up.setLayoutParams(Ui.match());
            up.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(12), Ui.dp(12));
            up.setBackground(Ui.round(Color.argb(20, 245, 165, 36), 12));
            up.addView(Ui.tv("需要升级 App", 14, Ui.orange(), true));
            TextView umsg = Ui.tv(Store.upgradeNotice, 12, Ui.text2());
            gap(up, umsg, 8);
            Button dl = Ui.btn("去官网下载最新版", Color.argb(41, 245, 165, 36), Ui.orange());
            dl.setTextSize(16);
            dl.setTypeface(Typeface.DEFAULT);
            dl.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
            dl.setBackground(Ui.round(Color.argb(41, 245, 165, 36), 12));
            dl.setLayoutParams(Ui.match());
            dl.setOnClickListener(v -> openUrl(a, "https://nalxer.top/download.html"));
            gap(up, dl, 8);
            gap(root, up, 18);
        }

        // 连接测试结果
        final TextView diag = Ui.tv(Store.loginDiag, 12, Ui.text2());
        diag.setLayoutParams(Ui.match());
        diag.setVisibility(Store.loginDiag.isEmpty() ? View.GONE : View.VISIBLE);
        gap(root, diag, 18);

        // 底部说明
        TextView tip = Ui.tv("用游戏里的 ID 和密码登录，和进服时是同一个密码。", 12, Ui.muted());
        tip.setLayoutParams(Ui.match());
        gap(root, tip, 18);

        testBtn.setOnClickListener(v -> {
            Store.applyServer(Store.serverText);
            Store.loginDiag = "";
            diag.setText("");
            diag.setVisibility(View.GONE);
            Store.testServer(Store.serverText, msg -> {
                Store.loginDiag = msg == null ? "连不上服务器" : msg;
                Store.changed();
            });
        });

        loginBtn.setOnClickListener(v -> {
            if (!Store.loginAgreed || Store.busy) return;
            String n = nm.getText().toString().trim();
            String p = pw.getText().toString();
            if (n.isEmpty() || p.isEmpty()) {
                Store.errorText = "请填写游戏 ID 和密码";
                err.setText(Store.errorText);
                err.setVisibility(View.VISIBLE);
                return;
            }
            Store.errorText = "";
            Store.busy = true;
            loginBtn.setText("登录中…");
            loginBtn.setEnabled(false);
            Store.login(n, p, () -> { Store.busy = false; Store.changed(); });
        });

        return scroll(root);
    }

    /** 登录页 LabeledField：上方 13sp 灰色小标签 + 下方 DS.card 底色圆角输入框（对齐 iOS）。 */
    private static EditText loginField(LinearLayout parent, String title, String hint, String value, boolean secure, boolean uri, boolean first) {
        TextView label = Ui.tv(title, 13, Ui.muted());
        LinearLayout.LayoutParams lp = Ui.match();
        lp.topMargin = Ui.dp(first ? 0 : 10);
        parent.addView(label, lp);
        EditText e = Ui.edit(hint, value, secure, false);
        e.setBackground(Ui.round(Ui.card(), 12));
        e.setPadding(Ui.dp(14), Ui.dp(13), Ui.dp(14), Ui.dp(13));
        if (secure) e.setTypeface(Typeface.DEFAULT);
        if (uri) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        LinearLayout.LayoutParams elp = Ui.match();
        elp.topMargin = Ui.dp(6);
        parent.addView(e, elp);
        return e;
    }

    private static void openUrl(Activity a, String url) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Store.toast("打不开链接：" + url);
        }
    }

    // =====================================================================
    // 我的
    // =====================================================================
    public static View me(Activity a) {
        LinearLayout root = page();
        if (!Store.servers.isEmpty() && Store.servers.size() > 1) gap(root, serverBar(a), 8);

        // 资料卡
        LinearLayout prof = Ui.card(16);
        gap(root, prof, 12);
        prof.setLayoutParams(Ui.match());
        LinearLayout top = Ui.row();
        prof.addView(top);
        TextView av = Ui.tv(Store.name.isEmpty() ? "?" : Store.name.substring(0, 1).toUpperCase(Locale.ROOT), 22, Color.WHITE, true, Gravity.CENTER);
        av.setBackground(Ui.round(Ui.accent(), 14));
        top.addView(av, new LinearLayout.LayoutParams(Ui.dp(58), Ui.dp(58)));
        LinearLayout nameBox = Ui.col();
        top.addView(nameBox, Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 12, 0, 0, 0));
        nameBox.addView(Ui.title(Store.name, 21));
        LinearLayout chips = Ui.row();
        gap(nameBox, chips, 5);
        View dot = new View(Ui.ctx);
        dot.setBackground(Ui.round(Ui.green(), 99));
        chips.addView(dot, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(8), Ui.dp(8)), 0, 0, 5, 0));
        chips.addView(Ui.small("在线"));
        String ident = Store.identityLabel.isEmpty() ? Store.role : Store.identityLabel;
        chips.addView(tag(Ui.roleLabel(Store.role), Ui.accent()), Ui.margins(Ui.wrap(), 8, 0, 0, 0));
        if (!Store.teamName.isEmpty()) chips.addView(tag(plain(Store.teamName), Ui.green()), Ui.margins(Ui.wrap(), 6, 0, 0, 0));
        if (!Store.titleName.isEmpty()) chips.addView(tag(plain(Store.titleName), Ui.orange()), Ui.margins(Ui.wrap(), 6, 0, 0, 0));

        // 三个统计
        LinearLayout stats = Ui.row();
        gap(root, stats, 12);
        stats.setLayoutParams(Ui.match());
        stats.addView(stat("金币", Store.hasCoins ? Ui.shortNum(Store.coins) : "—", Store.hasCoins ? R.drawable.ic_coin : 0), Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 0, 0, 6, 0));
        stats.addView(stat("点券", Store.hasPoints ? "💎 " + Ui.shortNum(Store.points) : "—"), Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 6, 0, 6, 0));
        stats.addView(stat("等级", String.valueOf(Store.level)), Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 6, 0, 0, 0));

        // 经验
        LinearLayout exp = Ui.card(16);
        gap(root, exp, 14);
        exp.setLayoutParams(Ui.match());
        LinearLayout er = Ui.row();
        exp.addView(er);
        er.addView(Ui.tv("经验进度", 15, Ui.text(), true), Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        double pct;
        String label;
        if (Store.expNext <= 0) {
            label = Store.level <= 0 ? "还没有经验数据" : "已满级";
            pct = Store.expPct > 0 ? Math.min(1, Store.expPct) : 0;
        } else {
            pct = Math.min(1, Store.expInto / (double) Store.expNext);
            label = Store.expInto + " / " + Store.expNext + " 经验（" + Math.round(pct * 100) + "%）";
        }
        er.addView(Ui.small(label));
        gap(exp, Ui.progress((float) pct), 8);
        gap(exp, Ui.small("总经验 " + Ui.shortNum(Store.expTotal)), 6);

        // 签到
        LinearLayout ci = Ui.card(16);
        gap(root, ci, 14);
        ci.setLayoutParams(Ui.match());
        LinearLayout cr = Ui.row();
        ci.addView(cr);
        TextView cal = Ui.tv("📅", 25, Ui.text(), false, Gravity.CENTER);
        cal.setBackground(Ui.round(Ui.accentSoft(), 12));
        cr.addView(cal, new LinearLayout.LayoutParams(Ui.dp(46), Ui.dp(46)));
        LinearLayout cb = Ui.col();
        cr.addView(cb, Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 12, 0, 0, 0));
        cb.addView(Ui.tv("连续 " + Math.max(Store.signStreak, Store.checkInDays) + " 天", 16, Ui.text(), true));
        cb.addView(Ui.small("每天 0 点重置，随机发金币或点券"));
        LinearLayout cbr = Ui.row();
        gap(ci, cbr, 12);
        Button makeup = Ui.ghostBtn("补签");
        cbr.addView(makeup, Ui.margins(Ui.wrap(), 0, 0, 8, 0));
        Button sign = Ui.accentBtn(Store.signedToday ? "已签到" : "签到");
        if (Store.signedToday) { sign.setBackground(Ui.round(Ui.chip(), 12)); sign.setTextColor(Ui.muted()); sign.setEnabled(false); }
        cbr.addView(sign);
        sign.setOnClickListener(v -> Store.signIn());
        makeup.setOnClickListener(v -> Dialogs.makeup(a));
        gap(ci, Ui.divider(), 12);
        ci.addView(buffRow("自动签到", Store.buffAuto, Store.buffAutoLeft));
        ci.addView(buffRow("双倍奖励", Store.buffDouble, Store.buffDoubleLeft));
        gap(ci, Ui.small("补签卡和权益卡可以在 App 的线上商店买，抽奖也有机会抽到。"), 8);

        // 反馈
        LinearLayout fb = Ui.card(16);
        gap(root, fb, 14);
        fb.setLayoutParams(Ui.match());
        fb.addView(Ui.tv("反馈", 16, Ui.text(), true));
        gap(fb, Ui.small("提交后管理员会在服务器里看到"), 2);
        final String[] kinds = {"Bug 反馈", "建议", "举报玩家"};
        gap(fb, Ui.seg(kinds, reportKind, i -> { reportKind = i; Store.changed(); }), 10);
        final EditText target = Ui.edit("要举报谁（玩家名）", "");
        if (reportKind == 2) gap(fb, target, 8);
        final EditText reason = Ui.editMulti("请详细描述", "");
        gap(fb, reason, 8);
        final String[] btnTitle = {"提交问题反馈", "提交建议", "举报玩家"};
        Button submit = Ui.accentBtn(btnTitle[Math.min(reportKind, 2)]);
        gap(fb, submit, 10);
        submit.setOnClickListener(v -> {
            String r = reason.getText().toString().trim();
            String kind = reportKind == 0 ? "bug" : reportKind == 1 ? "feedback" : "report";
            if (kind.equals("report") && target.getText().toString().trim().isEmpty()) { Store.toast("要举报谁？"); return; }
            if (r.isEmpty()) { Store.toast("请填写内容"); return; }
            Store.submitReport(kind, kind.equals("report") ? target.getText().toString().trim() : "", r);
            reason.setText("");
        });
        if (!Store.myReports.isEmpty()) {
            gap(fb, Ui.tv("我提交的记录", 13, Ui.text2(), true), 12);
            int cnt = Math.min(6, Store.myReports.size());
            for (int i = 0; i < cnt; i++) {
                JSONObject rp = Store.myReports.get(i);
                String k = J.s(rp, "kind");
                String kt = k.equals("bug") ? "问题反馈" : k.equals("feedback") ? "建议" : k.equals("report") ? "举报" : k;
                String tgt = J.s(rp, "target");
                LinearLayout row = Ui.row();
                gap(fb, row, 8);
                LinearLayout txt = Ui.col();
                row.addView(txt, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                txt.addView(Ui.tv("#" + J.i(rp, "id") + " " + kt + (tgt.isEmpty() ? "" : " · " + tgt), 13, Ui.text(), true));
                txt.addView(Ui.small(J.s(rp, "reason")));
                boolean handled = reportHandled(rp);
                boolean rejected = reportRejected(rp);
                String stl = !handled ? "待处理" : rejected ? "不处理" : "已处理";
                row.addView(tag(stl, !handled ? Ui.orange() : rejected ? Ui.muted() : Ui.green()));
                if (handled) {
                    String who = J.s(rp, "handler").trim();
                    String note = J.s(rp, "note").trim();
                    String footer = (who.isEmpty() ? "" : "处理人 " + who) + (!who.isEmpty() && !note.isEmpty() ? " · " : "") + note;
                    if (!footer.isEmpty()) txt.addView(Ui.small(footer));
                }
            }
        }
        return scroll(root);
    }

    private static View serverBar(Activity a) {
        LinearLayout bar = Ui.row();
        bar.setPadding(Ui.dp(14), Ui.dp(10), Ui.dp(14), Ui.dp(10));
        bar.setBackground(Ui.roundStroke(Ui.card(), 16, Ui.cardLine(), 1));
        bar.addView(Ui.tv("🌐", 14, Ui.text()));
        LinearLayout box = Ui.col();
        bar.addView(box, Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 8, 0, 0, 0));
        String cur = Store.serverText.replaceFirst("^https?://", "");
        box.addView(Ui.tv(cur, 13, Ui.text(), true));
        box.addView(Ui.small("当前服务器 · 点击切换"));
        bar.setOnClickListener(v -> serversDialog(a));
        return bar;
    }

    public static void serversDialog(Activity a) {
        LinearLayout l = Ui.col();
        for (int i = 0; i < Store.servers.size(); i++) {
            final int idx = i;
            JSONObject s = Store.servers.get(i);
            LinearLayout row = Ui.row();
            row.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
            row.setBackground(Ui.round(Ui.chip(), 12));
            boolean cur = Store.serverText.equals(J.s(s, "url"));
            row.addView(Ui.tv(J.s(s, "name", "服务器 " + (i + 1)) + (cur ? "（当前）" : ""), 14, Ui.text(), cur), Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            row.addView(Ui.small(J.s(s, "url").replaceFirst("^https?://", "")));
            row.setOnClickListener(v -> { Store.setServer(idx); Store.changed(); });
            Ui.addSpaced(l, row, 6);
        }
        AlertDialog d = Dialogs.sheet(a, "选择服务器", l, "关闭", null);
        d.show();
    }

    private static LinearLayout stat(String label, String value) { return stat(label, value, 0); }

    private static LinearLayout stat(String label, String value, int iconRes) {
        LinearLayout c = Ui.card(12);
        c.addView(Ui.small(label));
        LinearLayout vr = Ui.row();
        vr.setGravity(Gravity.CENTER_VERTICAL);
        if (iconRes != 0) {
            ImageView iv = new ImageView(Ui.ctx);
            iv.setImageResource(iconRes);
            iv.setContentDescription("金币");
            vr.addView(iv, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(18), Ui.dp(18)), 0, 0, 4, 0));
        }
        vr.addView(Ui.tv(value, 18, Ui.text(), true));
        c.addView(vr, Ui.margins(Ui.wrap(), 0, 4, 0, 0));
        return c;
    }

    private static LinearLayout buffRow(String title, boolean on, String left) {
        LinearLayout r = Ui.row();
        r.setPadding(0, Ui.dp(6), 0, Ui.dp(6));
        r.addView(Ui.tv(on ? "✅" : "⚪", 14, on ? Ui.green() : Ui.muted()));
        r.addView(Ui.tv(title, 14, Ui.text()), Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 8, 0, 0, 0));
        r.addView(Ui.tv(on ? (left.isEmpty() ? "生效中" : "剩 " + left) : "未开通", 12, on ? Ui.green() : Ui.muted()));
        return r;
    }

    // =====================================================================
    // 社交：公屏 / 私聊 / 队伍频道 / 队伍
    // =====================================================================
    public static View chat(Activity a) {
        chatMsgs = null; chatChips = null; chatMsgScroll = null; chatOnlineCount = null; chatInput = null;
        chatStickBottom = true; chatTouching = false; chatLastShown = ""; chatLastSig = ""; chatOnlineSig = "";
        privateChatMsgs = null; privateChatChips = null; privateMsgScroll = null; privateInput = null; privateSend = null;
        privateNotice = null; privateCounter = null; privatePeerName = null; privatePeerState = null; privateFriendSummary = null;
        privateStickBottom = true; privateTouching = false; privateFriendsSig = ""; privateThreadSig = ""; privateInputFriend = ""; privateLastShown = ""; privateShownFriend = "";
        LinearLayout root = Ui.col();
        root.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setPadding(Ui.dp(12), Ui.dp(4), Ui.dp(12), Ui.dp(6));
        String[] tabs = {"公屏", "私聊", "队伍频道", "队伍"};
        gap(root, Ui.seg(tabs, chatSub, i -> {
            chatSub = i;
            if (i == 0 || i == 2) {
                // setChannel 已经清空旧频道消息并触发重建；紧接着只为新频道发起请求
                Store.setChannel(i == 0 ? "world" : "team");
                Store.loadChat();
            } else if (i == 1) {
                Store.setChannel("private");
                Store.loadChat();
            } else {
                Store.loadTeam();
                Store.changed();
            }
        }), 4);
        if (chatSub == 1) {
            return privateChatBody(a, root);
        }
        if (chatSub == 3) {
            // 队伍面板在下方直接渲染（构建界面时绝不能调用 Store.changed()，否则会无限重建）
            gap(root, teamBody(a), 10);
            return scroll(root);
        }
        // 在线玩家条
        LinearLayout onlineCard = Ui.card(12);
        gap(root, onlineCard, 10);
        onlineCard.setLayoutParams(Ui.match());
        LinearLayout orow = Ui.row();
        onlineCard.addView(orow);
        orow.addView(Ui.tv("在线玩家", 13, Ui.text2(), true), Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView more = Ui.action("全部 " + Store.online.size() + " 人 ›", Ui.accent());
        chatOnlineCount = more;
        orow.addView(more);
        more.setOnClickListener(v -> Dialogs.online(a));
        HorizontalScrollView hs = new HorizontalScrollView(Ui.ctx);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = Ui.row();
        hs.addView(chips);
        chatChips = chips;
        populateChatChips();
        gap(onlineCard, hs, 4);

        // 消息：独立滚动区域，占满剩余高度；输入框固定在底部（键盘弹出也不被顶出屏幕）
        ScrollView msgScroll = new ScrollView(Ui.ctx);
        msgScroll.setFillViewport(false);
        msgScroll.setClipToPadding(false);
        msgScroll.setVerticalScrollBarEnabled(false);
        LinearLayout msgs = Ui.col();
        msgs.setPadding(0, Ui.dp(2), 0, Ui.dp(6));
        chatMsgs = msgs;
        populateChatMessages(msgs);
        chatLastShown = lastMessageKey();
        chatLastSig = messagesSignature();
        chatOnlineSig = onlineSignature();
        msgScroll.addView(msgs, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        chatMsgScroll = msgScroll;
        // 贴底意图：用户停在底部时，新消息和键盘弹出都会继续贴底；上翻看历史时不打扰
        msgScroll.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            View child = ((ViewGroup) v).getChildAt(0);
            if (child == null) return;
            int max = Math.max(0, child.getHeight() - v.getHeight());
            if (max <= 0 || sy >= max - Ui.dp(24)) chatStickBottom = true;
            else if (chatTouching && sy < max - Ui.dp(48)) chatStickBottom = false;
        });
        msgScroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            // 软键盘弹出/收起改变消息区高度：原本在底部就重新贴底
            if ((b - t) != (ob - ot) && chatStickBottom) scrollChatToBottom();
        });
        msgScroll.setOnTouchListener((v, e) -> {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                chatTouching = true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                chatTouching = false;
                View child = ((ViewGroup) v).getChildAt(0);
                if (child != null) {
                    int max = Math.max(0, child.getHeight() - v.getHeight());
                    chatStickBottom = max <= 0 || v.getScrollY() >= max - Ui.dp(36);
                }
            }
            return false;
        });
        LinearLayout.LayoutParams msp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        msp.topMargin = Ui.dp(6);
        root.addView(msgScroll, msp);

        // 输入条
        if (Store.muted) {
            String muteText = Store.muteLeftSec > 0 ? "你已被禁言，剩余 " + Ui.hours(Store.muteLeftSec / 3600d) : "你已被禁言，暂时不能发言";
            TextView mute = Ui.tv("🔇 " + muteText, 13, Ui.muted(), false, Gravity.CENTER);
            mute.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
            mute.setBackground(Ui.round(Ui.card(), 14));
            root.addView(mute, Ui.margins(Ui.match(), 0, 6, 0, 0));
            return root;
        }
        LinearLayout inputBar = Ui.row();
        inputBar.setGravity(Gravity.CENTER_VERTICAL);
        final EditText input = Ui.edit("说点什么…", Store.chatDraft);
        chatInput = input;
        input.setSingleLine(true);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable s) { Store.chatDraft = s.toString(); }
        });
        inputBar.addView(input, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button send = Ui.accentBtn("发送");
        inputBar.addView(send, Ui.margins(Ui.wrap(), 6, 0, 6, 0));
        Button transfer = Ui.ghostBtn("转账");
        inputBar.addView(transfer);
        Runnable doSend = () -> {
            String t = input.getText().toString().trim();
            if (t.isEmpty()) return;
            Store.chatDraft = "";
            input.setText("");
            Store.sendChat(t);
        };
        send.setOnClickListener(v -> doSend.run());
        input.setOnEditorActionListener((v, actionId, ev) -> { if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) { doSend.run(); return true; } return false; });
        transfer.setOnClickListener(v -> Dialogs.transfer(a, "points"));
        root.addView(inputBar, Ui.margins(Ui.match(), 0, 6, 0, 0));
        root.post(() -> { if (chatMsgScroll == msgScroll && chatStickBottom) scrollChatToBottom(); });
        return root;
    }

    private static String lastMessageKey() {
        if (Store.messages.isEmpty()) return "empty";
        JSONObject m = Store.messages.get(Store.messages.size() - 1);
        return J.i(m, "id") + "|" + J.s(m, "name") + "|" + J.s(m, "text") + "|" + (long) J.d(m, "time");
    }

    private static String messagesSignature() {
        StringBuilder b = new StringBuilder();
        for (JSONObject m : Store.messages) {
            b.append(J.i(m, "id")).append('\u0001').append(J.s(m, "name")).append('\u0001')
             .append(J.s(m, "text")).append('\u0001').append(J.s(m, "source")).append('\u0001')
             .append(J.s(m, "channel")).append('\u0001').append((long) J.d(m, "time")).append('\u0002');
        }
        return b.toString();
    }

    private static String onlineSignature() {
        StringBuilder b = new StringBuilder();
        for (JSONObject p : Store.online) {
            b.append(J.s(p, "name", J.s(p, "id"))).append('\u0001').append(J.s(p, "role")).append('\u0001')
             .append(J.i(p, "level")).append('\u0001').append(J.s(p, "world")).append('\u0002');
        }
        return b.toString();
    }

    private static void scrollChatToBottom() {
        final ScrollView sc = chatMsgScroll;
        if (sc == null) return;
        chatStickBottom = true;
        sc.post(() -> {
            if (sc != chatMsgScroll) return;
            View child = sc.getChildAt(0);
            if (child != null) sc.scrollTo(0, Math.max(0, child.getHeight() - sc.getHeight()));
        });
    }

    private static void populateChatChips() {
        if (chatChips == null) return;
        chatChips.removeAllViews();
        if (chatOnlineCount != null) chatOnlineCount.setText("全部 " + Store.online.size() + " 人 ›");
        if (Store.online.isEmpty()) {
            chatChips.addView(Ui.small("现在没有玩家在线"), Ui.margins(Ui.wrap(), 0, 6, 0, 0));
            return;
        }
        for (JSONObject p : Store.online) {
            String pn = J.s(p, "name", J.s(p, "id"));
            TextView t = Ui.tv(pn, 12, Ui.text(), true);
            t.setPadding(Ui.dp(10), Ui.dp(5), Ui.dp(10), Ui.dp(5));
            t.setBackground(Ui.round(Ui.chip(), 99));
            t.setOnClickListener(v -> {
                String mention = "@" + pn + " ";
                if (chatInput != null) {
                    // 直接写入当前输入框并保持焦点：不再触发整页重建
                    String cur = chatInput.getText().toString();
                    String next = cur.isEmpty() ? mention : cur + (cur.endsWith(" ") ? "" : " ") + mention;
                    chatInput.setText(next);
                    chatInput.setSelection(next.length());
                    chatInput.requestFocus();
                    InputMethodManager imm = (InputMethodManager) chatInput.getContext().getSystemService(Activity.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(chatInput, InputMethodManager.SHOW_IMPLICIT);
                } else {
                    Store.chatDraft = mention;
                    Store.changed();
                }
            });
            chatChips.addView(t, Ui.margins(Ui.wrap(), 0, 6, 6, 0));
        }
    }

    private static void populateChatMessages(LinearLayout msgs) {
        msgs.removeAllViews();
        String self = Store.name;
        for (JSONObject m : Store.messages) {
            String nm = J.s(m, "name");
            String txt = J.s(m, "text");
            String src = J.s(m, "source");
            double tm = J.d(m, "time");
            String time = tm > 0 ? new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new java.util.Date((long) tm)) : "";
            String tag = src.equals("app") ? " · App" : src.equals("link") ? " · FS1安卓端" : src.equals("SizhiAI") ? " · SizhiAI" : src.equals("console") ? " · 控制台" : src.equals("game") ? " · 游戏" : "";
            if (nm.isEmpty()) {
                LinearLayout wrap = Ui.row();
                wrap.setGravity(Gravity.CENTER_HORIZONTAL);
                TextView pill = Ui.tv(txt + (time.isEmpty() ? "" : "  " + time), 12, Ui.muted());
                pill.setPadding(Ui.dp(10), Ui.dp(5), Ui.dp(10), Ui.dp(5));
                pill.setBackground(Ui.round(Ui.chip(), 99));
                wrap.addView(pill);
                gap(msgs, wrap, 2);
                continue;
            }
            boolean mine = nm.equalsIgnoreCase(self);
            LinearLayout outer = Ui.col();
            // 明确用 LEFT/RIGHT，保证自己消息上方的小字元信息也贴右，和气泡对齐
            outer.setGravity(mine ? Gravity.RIGHT : Gravity.LEFT);
            TextView meta = Ui.small((mine ? "我" : nm) + (time.isEmpty() ? "" : " · " + time) + tag);
            // 元信息文字本身也要贴右：父布局的 gravity 不会改变占满一行的 TextView 的文字对齐。
            meta.setGravity(mine ? Gravity.RIGHT : Gravity.LEFT);
            meta.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            outer.addView(meta);
            TextView bubble = Ui.tv(txt, 14, mine ? Color.WHITE : Ui.text());
            bubble.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
            bubble.setBackground(Ui.round(mine ? Ui.accent() : Ui.card(), 16));
            bubble.setTextIsSelectable(true);
            outer.addView(bubble, Ui.margins(Ui.wrap(), 0, 3, 0, 0));
            gap(msgs, outer, 6);
        }
        if (Store.messages.isEmpty()) {
            TextView tip = Ui.small(Store.channel.equals("team") ? "队伍频道还没有消息，说句话吧" : "还没有人说话，来抢个沙发");
            tip.setGravity(Gravity.CENTER);
            tip.setPadding(0, Ui.dp(24), 0, Ui.dp(24));
            gap(msgs, tip, 8);
        }
    }

    /** 轮询/发消息后由 MainActivity 调用：只替换消息气泡和在线玩家 chips，输入框原封不动。 */
    public static void refreshChatLive() {
        if (chatMsgs == null || chatMsgScroll == null) return;
        boolean wasSticky = chatStickBottom;
        String before = chatLastShown;
        JSONObject last = Store.messages.isEmpty() ? null : Store.messages.get(Store.messages.size() - 1);
        boolean lastOwn = last != null && J.s(last, "name").equalsIgnoreCase(Store.name);
        boolean stick = wasSticky;
        String msig = messagesSignature();
        if (!msig.equals(chatLastSig)) {
            // 只有消息真的变化时才重绘气泡；在线人数波动不碰消息区
            populateChatMessages(chatMsgs);
            chatLastSig = msig;
            chatLastShown = lastMessageKey();
            boolean newLast = !before.equals(chatLastShown);
            stick = wasSticky || (newLast && lastOwn);
        }
        String osig = onlineSignature();
        if (!osig.equals(chatOnlineSig)) {
            populateChatChips();
            chatOnlineSig = osig;
        }
        chatStickBottom = stick;
        if (stick) scrollChatToBottom();
    }

    // =====================================================================
    // 私聊：顶部好友选择 + 独立可滚动历史 + 底部固定输入条
    // =====================================================================
    private static View privateChatBody(Activity a, LinearLayout root) {
        LinearLayout friendCard = Ui.card(10);
        friendCard.setLayoutParams(Ui.match());
        LinearLayout head = Ui.row();
        head.addView(Ui.tv("好友私聊", 13, Ui.text2(), true), Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        privateFriendSummary = Ui.small("");
        head.addView(privateFriendSummary, Ui.wrap());
        friendCard.addView(head, Ui.match());
        HorizontalScrollView hs = new HorizontalScrollView(Ui.ctx);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = Ui.row();
        privateChatChips = chips;
        populatePrivateChatChips();
        hs.addView(chips, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        gap(friendCard, hs, 6);
        gap(root, friendCard, 6);

        LinearLayout peerRow = Ui.row();
        privatePeerName = Ui.tv("私聊", 15, Ui.text(), true);
        privatePeerName.setSingleLine(true);
        privatePeerName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        peerRow.addView(privatePeerName, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        privatePeerState = Ui.small("");
        peerRow.addView(privatePeerState, Ui.margins(Ui.wrap(), 8, 0, 0, 0));
        gap(root, peerRow, 8);

        ScrollView msgScroll = new ScrollView(Ui.ctx);
        msgScroll.setFillViewport(false);
        msgScroll.setClipToPadding(false);
        msgScroll.setVerticalScrollBarEnabled(false);
        LinearLayout msgs = Ui.col();
        msgs.setPadding(0, Ui.dp(2), 0, Ui.dp(6));
        privateChatMsgs = msgs;
        populatePrivateChatMessages();
        msgScroll.addView(msgs, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        privateMsgScroll = msgScroll;
        msgScroll.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            View child = ((ViewGroup) v).getChildAt(0);
            if (child == null) return;
            int max = Math.max(0, child.getHeight() - v.getHeight());
            if (max <= 0 || sy >= max - Ui.dp(24)) privateStickBottom = true;
            else if (privateTouching && sy < max - Ui.dp(48)) privateStickBottom = false;
        });
        msgScroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if ((b - t) != (ob - ot) && privateStickBottom) scrollPrivateToBottom();
        });
        msgScroll.setOnTouchListener((v, e) -> {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                privateTouching = true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                privateTouching = false;
                View child = ((ViewGroup) v).getChildAt(0);
                if (child != null) {
                    int max = Math.max(0, child.getHeight() - v.getHeight());
                    privateStickBottom = max <= 0 || v.getScrollY() >= max - Ui.dp(36);
                }
            }
            return false;
        });
        LinearLayout.LayoutParams msp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        msp.topMargin = Ui.dp(4);
        root.addView(msgScroll, msp);

        LinearLayout noticeRow = Ui.row();
        privateNotice = Ui.small("");
        privateNotice.setMaxLines(2);
        noticeRow.addView(privateNotice, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        privateCounter = Ui.small("0/300");
        noticeRow.addView(privateCounter, Ui.margins(Ui.wrap(), 8, 0, 0, 0));
        gap(root, noticeRow, 4);

        LinearLayout inputBar = Ui.row();
        inputBar.setGravity(Gravity.CENTER_VERTICAL);
        final EditText input = Ui.edit("说点什么…", Store.privateDraft);
        privateInput = input;
        privateInputFriend = Store.privateFriend;
        input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(300)});
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable s) {
                Store.privateDraft = s.toString();
                updatePrivateCounter(s.length());
            }
        });
        inputBar.addView(input, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button send = Ui.accentBtn("发送");
        privateSend = send;
        inputBar.addView(send, Ui.margins(Ui.wrap(), 6, 0, 0, 0));
        Runnable doSend = () -> {
            if (!Store.canSendPrivate()) return;
            String t = input.getText().toString().trim();
            if (t.isEmpty()) return;
            Store.privateDraft = "";
            input.setText("");
            updatePrivateCounter(0);
            Store.sendPrivate(t);
        };
        send.setOnClickListener(v -> doSend.run());
        input.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) { doSend.run(); return true; }
            return false;
        });
        gap(root, inputBar, 2);

        privateFriendsSig = privateFriendsSignature();
        privateThreadSig = privateThreadSignature();
        privateLastShown = privateLastMessageKey();
        privateShownFriend = Store.privateFriend == null ? "" : Store.privateFriend;
        syncPrivateControls();
        updatePrivateCounter(input.length());
        root.post(() -> { if (privateMsgScroll == msgScroll && privateStickBottom) scrollPrivateToBottom(); });
        return root;
    }

    private static void updatePrivateCounter(int len) {
        if (privateCounter != null) privateCounter.setText(len + "/300");
    }

    private static String privateFriendsSignature() {
        StringBuilder b = new StringBuilder(256);
        b.append(Store.privateLoaded).append('\u0001').append(Store.privateAvailable).append('\u0001').append(Store.privateFriendsError).append('\u0001')
         .append(Store.privateFriend).append('\u0001');
        for (JSONObject f : Store.privateFriends) {
            b.append(J.s(f, "name")).append('\u0002').append(J.b(f, "online")).append('\u0002')
             .append(J.s(f, "lastText")).append('\u0002').append(J.s(f, "lastTime")).append('\u0002').append(J.s(f, "lastFrom")).append('\u0003');
        }
        return b.toString();
    }

    private static String privateThreadSignature() {
        StringBuilder b = new StringBuilder(256);
        b.append(Store.privateFriend).append('\u0001').append(Store.privateThreadLoaded).append('\u0001').append(Store.privateError).append('\u0001')
         .append(Store.privateLoaded).append('\u0001').append(Store.privateAvailable).append('\u0001').append(Store.privateFriendsError).append('\u0001')
         .append(Store.muted).append('\u0001');
        for (JSONObject m : Store.privateMessages) {
            b.append(J.i(m, "id")).append('\u0002').append(J.s(m, "name")).append('\u0002').append(J.s(m, "to")).append('\u0002')
             .append(J.s(m, "text")).append('\u0002').append(J.s(m, "source")).append('\u0002').append(J.s(m, "channel")).append('\u0002')
             .append((long) J.d(m, "time")).append('\u0003');
        }
        return b.toString();
    }

    private static String privateLastMessageKey() {
        if (Store.privateMessages.isEmpty()) return "empty";
        JSONObject m = Store.privateMessages.get(Store.privateMessages.size() - 1);
        return J.i(m, "id") + "|" + J.s(m, "name") + "|" + J.s(m, "text") + "|" + (long) J.d(m, "time");
    }

    private static void populatePrivateChatChips() {
        if (privateChatChips == null) return;
        privateChatChips.removeAllViews();
        int online = 0;
        for (JSONObject f : Store.privateFriends) if (J.b(f, "online")) online++;
        if (privateFriendSummary != null) {
            if (!Store.privateLoaded) privateFriendSummary.setText("读取中…");
            else if (!Store.privateAvailable) privateFriendSummary.setText("不可用");
            else privateFriendSummary.setText(online + " 在线 / " + Store.privateFriends.size() + " 位");
        }
        if (!Store.privateLoaded) {
            privateChatChips.addView(Ui.small("正在读取好友…"), Ui.margins(Ui.wrap(), 0, 2, 0, 0));
            return;
        }
        if (!Store.privateAvailable) {
            privateChatChips.addView(Ui.small("服务器暂未启用好友功能"), Ui.margins(Ui.wrap(), 0, 2, 0, 0));
            return;
        }
        if (!Store.privateFriendsError.isEmpty() && Store.privateFriends.isEmpty()) {
            TextView err = Ui.small("好友加载失败：" + Store.privateFriendsError);
            err.setTextColor(Ui.red());
            privateChatChips.addView(err, Ui.margins(Ui.wrap(), 0, 2, 0, 0));
            TextView retry = Ui.action("重试", Ui.accent());
            retry.setOnClickListener(v -> Store.loadPrivateFriends());
            privateChatChips.addView(retry, Ui.margins(Ui.wrap(), 4, 0, 0, 0));
            return;
        }
        if (Store.privateFriends.isEmpty()) {
            privateChatChips.addView(Ui.small("还没有好友，在游戏里添加好友后会显示在这里"), Ui.margins(Ui.wrap(), 0, 2, 0, 0));
        } else {
            for (JSONObject f : Store.privateFriends) {
                final String fn = J.s(f, "name");
                if (fn.isEmpty()) continue;
                boolean isOnline = J.b(f, "online");
                boolean selected = fn.equals(Store.privateFriend);
                LinearLayout chip = Ui.row();
                chip.setGravity(Gravity.CENTER_VERTICAL);
                chip.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), Ui.dp(6));
                chip.setBackground(selected ? Ui.roundStroke(Ui.accentSoft(), 99, Ui.accent(), 1) : Ui.round(Ui.chip(), 99));
                View dot = new View(Ui.ctx);
                dot.setBackground(Ui.round(isOnline ? Ui.green() : Ui.muted(), 99));
                chip.addView(dot, new LinearLayout.LayoutParams(Ui.dp(8), Ui.dp(8)));
                chip.addView(Ui.tv(fn, 13, selected ? Ui.accent() : Ui.text(), true), Ui.margins(Ui.wrap(), 6, 0, 0, 0));
                chip.setOnClickListener(v -> Store.selectPrivateFriend(fn));
                privateChatChips.addView(chip, Ui.margins(Ui.wrap(), 0, 0, 6, 0));
            }
        }
        if (!Store.privateFriendsError.isEmpty() && !Store.privateFriends.isEmpty()) {
            TextView retry = Ui.action("刷新失败，重试", Ui.red());
            retry.setOnClickListener(v -> Store.loadPrivateFriends());
            privateChatChips.addView(retry, Ui.wrap());
        }
    }

    private static void addPrivateEmptyTip(LinearLayout msgs, String text, int color) {
        TextView tip = Ui.tv(text, 12.5f, color, false, Gravity.CENTER);
        tip.setPadding(Ui.dp(12), Ui.dp(28), Ui.dp(12), Ui.dp(28));
        msgs.addView(tip, Ui.match());
    }

    private static void populatePrivateChatMessages() {
        if (privateChatMsgs == null) return;
        LinearLayout msgs = privateChatMsgs;
        msgs.removeAllViews();
        if (Store.privateFriend == null || Store.privateFriend.isEmpty()) {
            String tip = !Store.privateLoaded ? "正在读取好友…"
                    : !Store.privateAvailable ? "服务器暂未启用好友功能"
                    : (!Store.privateFriendsError.isEmpty() && Store.privateFriends.isEmpty()) ? "好友列表读取失败，请点击上方重试"
                    : Store.privateFriends.isEmpty() ? "还没有好友，可在游戏内添加好友后再来私聊"
                    : "选择上方好友，查看历史消息或开始私聊";
            addPrivateEmptyTip(msgs, tip, Ui.muted());
            return;
        }
        if (Store.privateMessages.isEmpty()) {
            if (!Store.privateThreadLoaded) addPrivateEmptyTip(msgs, "正在读取聊天记录…", Ui.muted());
            else if (!Store.privateError.isEmpty()) addPrivateEmptyTip(msgs, "读取失败：" + Store.privateError, Ui.red());
            else addPrivateEmptyTip(msgs, "还没有聊天记录，发条消息打个招呼吧", Ui.muted());
            return;
        }
        String self = Store.name;
        for (JSONObject m : Store.privateMessages) {
            String nm = J.s(m, "name");
            String txt = J.s(m, "text");
            String src = J.s(m, "source");
            double tm = J.d(m, "time");
            String time = tm > 0 ? new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new java.util.Date((long) tm)) : "";
            String tag = src.equals("app") ? " · App" : src.equals("game") ? " · 游戏" : src.equals("link") ? " · FS1安卓端" : src.equals("console") ? " · 控制台" : src.isEmpty() ? "" : " · " + src;
            boolean mine = nm.equalsIgnoreCase(self);
            LinearLayout outer = Ui.col();
            outer.setGravity(mine ? Gravity.RIGHT : Gravity.LEFT);
            TextView meta = Ui.small((mine ? "我" : nm) + (time.isEmpty() ? "" : " · " + time) + tag);
            meta.setGravity(mine ? Gravity.RIGHT : Gravity.LEFT);
            meta.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            outer.addView(meta);
            TextView bubble = Ui.tv(txt, 14, mine ? Color.WHITE : Ui.text());
            bubble.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
            bubble.setBackground(Ui.round(mine ? Ui.accent() : Ui.card(), 16));
            bubble.setTextIsSelectable(true);
            outer.addView(bubble, Ui.margins(Ui.wrap(), 0, 3, 0, 0));
            gap(msgs, outer, 6);
        }
    }

    private static void syncPrivateControls() {
        if (privateInput == null || privateSend == null) return;
        String who = Store.privateFriend == null ? "" : Store.privateFriend;
        boolean has = !who.isEmpty();
        boolean canType = has && Store.privateAvailable && Store.privateFriendOnline && !Store.muted;
        boolean canSend = canType && !Store.privateSending;
        if (privateInput.isEnabled() != canType) privateInput.setEnabled(canType);
        privateInput.setAlpha(canType ? 1f : 0.58f);
        privateInput.setHint(canType ? "说点什么…"
                : !has ? "请先选择好友"
                : !Store.privateAvailable ? "好友功能暂不可用"
                : Store.muted ? "你已被禁言"
                : "对方已离线，仅可查看历史消息");
        if (privateSend.isEnabled() != canSend) privateSend.setEnabled(canSend);
        privateSend.setAlpha(canSend ? 1f : 0.45f);

        if (privatePeerName != null) privatePeerName.setText(has ? who : "私聊");
        if (privatePeerState != null) {
            if (!has) {
                privatePeerState.setText("");
            } else if (!Store.privateThreadLoaded) {
                privatePeerState.setText(Store.privateFriendOnline ? "● 在线" : "读取中…");
                privatePeerState.setTextColor(Store.privateFriendOnline ? Ui.green() : Ui.muted());
            } else if (Store.privateFriendOnline) {
                privatePeerState.setText("● 在线");
                privatePeerState.setTextColor(Ui.green());
            } else {
                privatePeerState.setText("离线");
                privatePeerState.setTextColor(Ui.muted());
            }
        }
        if (privateNotice != null) {
            String notice;
            int color = Ui.muted();
            if (!has) {
                notice = Store.privateAvailable ? "选择好友后即可查看历史记录并发送私聊" : "服务器暂未启用好友功能";
            } else if (!Store.privateError.isEmpty()) {
                notice = "读取失败：" + Store.privateError;
                color = Ui.red();
            } else if (!Store.privateAvailable) {
                notice = "服务器暂未启用好友功能";
            } else if (Store.muted) {
                notice = "你已被禁言，暂时不能发送私聊消息";
                color = Ui.orange();
            } else if (!Store.privateFriendOnline) {
                notice = Store.privateThreadLoaded ? "对方已离线，仅可查看历史消息" : "正在确认好友在线状态…";
                if (Store.privateThreadLoaded) color = Ui.orange();
            } else {
                notice = "仅对方可见 · 最多 300 字";
            }
            privateNotice.setText(notice);
            privateNotice.setTextColor(color);
        }
    }

    private static void scrollPrivateToBottom() {
        final ScrollView sc = privateMsgScroll;
        if (sc == null) return;
        privateStickBottom = true;
        sc.post(() -> {
            if (sc != privateMsgScroll) return;
            View child = sc.getChildAt(0);
            if (child != null) sc.scrollTo(0, Math.max(0, child.getHeight() - sc.getHeight()));
        });
    }

    /** 私聊页轮询原地刷新：好友条、气泡、在线状态和输入可用性分别更新，输入框与键盘始终保留。 */
    public static void refreshPrivateLive() {
        if (privateChatMsgs == null || privateMsgScroll == null || !"private".equals(Store.channel)) return;
        boolean wasSticky = privateStickBottom;
        String before = privateLastShown;
        String selected = Store.privateFriend == null ? "" : Store.privateFriend;
        boolean selChanged = !selected.equals(privateShownFriend);

        String fsig = privateFriendsSignature();
        if (!fsig.equals(privateFriendsSig)) {
            populatePrivateChatChips();
            privateFriendsSig = fsig;
        }
        if (privateInput != null) {
            privateInputFriend = selected;
            String draft = Store.privateDraft == null ? "" : Store.privateDraft;
            // 正常输入时后两处同步更新、内容相同不会打断输入法；只有切换好友或发送失败恢复草稿才会回写。
            if (!draft.equals(privateInput.getText().toString())) {
                privateInput.setText(draft);
                privateInput.setSelection(draft.length());
            }
            updatePrivateCounter(privateInput.length());
        }
        String tsig = privateThreadSignature();
        if (!tsig.equals(privateThreadSig)) {
            boolean stick = wasSticky || selChanged;
            String after = privateLastMessageKey();
            if (!selChanged && !before.equals(after) && !Store.privateMessages.isEmpty()) {
                JSONObject last = Store.privateMessages.get(Store.privateMessages.size() - 1);
                if (J.s(last, "name").equalsIgnoreCase(Store.name)) stick = true;
            }
            populatePrivateChatMessages();
            privateThreadSig = tsig;
            privateLastShown = after;
            privateStickBottom = stick;
        }
        privateShownFriend = selected;
        syncPrivateControls();
        if (privateStickBottom) scrollPrivateToBottom();
    }

    // =====================================================================
    // 队伍
    // =====================================================================
    public static View team(Activity a) {
        LinearLayout root = page();
        root.addView(teamBody(a));
        return scroll(root);
    }

    private static View teamBody(Activity a) {
        LinearLayout body = Ui.col();
        if (!Store.teamAvailable) {
            LinearLayout c = Ui.card(16);
            c.setLayoutParams(Ui.match());
            c.addView(Ui.tv("队伍", 16, Ui.text(), true));
            gap(c, Ui.small("服务器没装 LinuxTeam，队伍功能用不了"), 6);
            body.addView(c);
            return body;
        }
        if (Store.myTeams.isEmpty()) {
            LinearLayout c = Ui.card(16);
            c.setLayoutParams(Ui.match());
            body.addView(c);
            c.addView(Ui.tv("还没有队伍", 17, Ui.text(), true));
            gap(c, Ui.small("建队后你就是队长，可以邀请、踢人、转让、解散。"), 4);
            final EditText nm = Ui.edit("新队伍名字（最多 12 字）", "");
            gap(c, nm, 10);
            Button create = Ui.accentBtn("建队");
            gap(c, create, 8);
            create.setOnClickListener(v -> {
                String s = nm.getText().toString().trim();
                if (s.isEmpty()) { Store.toast("请输入队伍名字"); return; }
                Store.teamAct("create", s, "", false, null);
            });
        }
        for (JSONObject t : Store.myTeams) {
            String tid = J.s(t, "id");
            String leader = J.s(t, "leaderName");
            boolean isLeader = leader.equalsIgnoreCase(Store.name);
            LinearLayout c = Ui.card(16);
            c.setLayoutParams(Ui.match());
            gap(body, c, 12);
            LinearLayout hr = Ui.row();
            c.addView(hr);
            String cn = J.s(t, "coloredName", J.s(t, "name"));
            String ct = J.s(t, "coloredTag", J.s(t, "tag"));
            TextView nameT = Ui.tv(plain(cn) + (ct.isEmpty() ? "" : "（" + plain(ct) + "）"), 17, Ui.text(), true);
            hr.addView(nameT, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            hr.addView(Ui.small(J.i(t, "size") + " / " + J.i(t, "maxSize", 10) + " 人"));
            c.addView(Ui.small("队长 " + (leader.isEmpty() ? "—" : leader)), Ui.margins(Ui.wrap(), 0, 2, 0, 0));
            gap(c, Ui.divider(), 10);
            for (JSONObject m : J.a(t, "members")) {
                String mn = J.s(m, "name");
                LinearLayout mr = Ui.row();
                mr.setPadding(0, Ui.dp(6), 0, Ui.dp(6));
                View dot = new View(Ui.ctx);
                dot.setBackground(Ui.round(J.b(m, "online") ? Ui.green() : Ui.muted(), 99));
                mr.addView(dot, new LinearLayout.LayoutParams(Ui.dp(8), Ui.dp(8)));
                LinearLayout mm = Ui.col();
                mr.addView(mm, Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 8, 0, 0, 0));
                mm.addView(Ui.tv(mn + (mn.equalsIgnoreCase(Store.name) ? "（我）" : ""), 14, Ui.text(), true));
                mm.addView(Ui.small("贡献 " + J.d(m, "contribution") + " · 在队 " + J.i(m, "days") + " 天"));
                if (isLeader && !mn.equalsIgnoreCase(Store.name)) {
                    TextView kick = Ui.action("踢出", Ui.red());
                    kick.setOnClickListener(v -> Dialogs.confirm(a, "踢出队员", "确定把 " + mn + " 踢出队伍？", () -> Store.teamAct("kick", mn, tid, false, null)));
                    mr.addView(kick);
                }
                c.addView(mr);
            }
            gap(c, Ui.divider(), 8);
            c.addView(switchRow("队伍聊天", "队员之间收发队伍消息", J.b(t, "chatOn", true), isLeader, on -> Store.teamAct("setting", on ? "chat:on" : "chat:off", tid, false, null)));
            c.addView(switchRow("加入需要申请", "开启后别人要申请，由队长同意", J.b(t, "applyNeeded", false), isLeader, on -> Store.teamAct("setting", on ? "apply:on" : "apply:off", tid, false, null)));
            c.addView(switchRow("队伍伤害", "允许队员之间互相伤害", J.b(t, "friendlyFire", false), isLeader, on -> Store.teamAct("setting", on ? "friendly-fire:on" : "friendly-fire:off", tid, false, null)));
            c.addView(switchRow("共享领地", "队内领地开放给所有队员", J.b(t, "landShare", false), isLeader, on -> Store.teamAct("land", "", tid, false, on)));
            List<JSONObject> apps = J.a(t, "applications");
            if (isLeader && !apps.isEmpty()) {
                gap(c, Ui.tv("加入申请 · " + apps.size() + " 条", 13, Ui.text2(), true), 6);
                for (JSONObject ap : apps) {
                    String pn = J.s(ap, "player", J.s(ap, "name"));
                    LinearLayout ar = Ui.row();
                    ar.setPadding(0, Ui.dp(4), 0, Ui.dp(4));
                    ar.addView(Ui.tv(pn, 14, Ui.text(), true), Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                    TextView okB = Ui.action("同意", Ui.green());
                    TextView noB = Ui.action("拒绝", Ui.red());
                    okB.setOnClickListener(v -> Store.teamAct("decide", pn, tid, true, null));
                    noB.setOnClickListener(v -> Store.teamAct("decide", pn, tid, false, null));
                    ar.addView(okB); ar.addView(noB);
                    c.addView(ar);
                }
            }
            gap(c, Ui.divider(), 8);
            LinearLayout grid = Ui.row();
            gap(c, grid, 6);
            LinearLayout grid2 = Ui.row();
            gap(c, grid2, 6);
            if (isLeader) {
                grid.addView(teamBtn("邀请", Ui.accent(), Color.WHITE, () -> Dialogs.prompt(a, "邀请谁", "填玩家名字", "", false, val -> { if (!val.trim().isEmpty()) Store.teamAct("invite", val.trim(), tid, false, null); })), Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 0, 0, 4, 0));
                grid.addView(teamBtn("改队标", Ui.chip(), Ui.text(), () -> Dialogs.prompt(a, "新队标", "最多 6 个字", "", false, val -> { if (!val.trim().isEmpty()) Store.teamAct("tag", val.trim(), tid, false, null); })), Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 4, 0, 4, 0));
                grid2.addView(teamBtn("转让队长", Ui.chip(), Ui.text(), () -> Dialogs.prompt(a, "转让给谁", "填队员名字", "", false, val -> { if (!val.trim().isEmpty()) Store.teamAct("transfer", val.trim(), tid, false, null); })), Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 0, 0, 4, 0));
                grid2.addView(teamBtn("解散", Ui.chip(), Ui.red(), () -> Dialogs.confirm(a, "解散队伍", "解散后队伍和成员关系都会被清除，确定吗？", () -> Store.teamAct("disband", "", tid, false, null))), Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 4, 0, 0, 0));
            }
            LinearLayout leaveRow = Ui.row();
            gap(c, leaveRow, 6);
            leaveRow.addView(teamBtn("退出队伍", Ui.chip(), Ui.red(), () -> Dialogs.confirm(a, "退出队伍", "确定退出这个队伍？", () -> Store.teamAct("leave", "", tid, false, null))), Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 0, 0, 0, 0));
        }
        // 服务器上的队伍
        LinearLayout sc = Ui.card(16);
        sc.setLayoutParams(Ui.match());
        gap(body, sc, 12);
        LinearLayout shr = Ui.row();
        sc.addView(shr);
        shr.addView(Ui.tv("服务器上的队伍", 16, Ui.text(), true), Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        shr.addView(Ui.small(J.i(Store.teamId.isEmpty() ? null : null, "x") + "").getText().toString().equals("") ? Ui.small(Store.serverTeams.size() + " 个") : Ui.small(Store.serverTeams.size() + " 个"));
        if (Store.serverTeams.isEmpty()) {
            gap(sc, Ui.small("服务器上还没有队伍"), 8);
        }
        for (JSONObject t : Store.serverTeams) {
            String tid = J.s(t, "id");
            boolean inTeam = false;
            for (JSONObject mt : Store.myTeams) if (J.s(mt, "id").equals(tid)) inTeam = true;
            LinearLayout row = Ui.row();
            row.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
            LinearLayout box = Ui.col();
            row.addView(box, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            box.addView(Ui.tv(plain(J.s(t, "coloredName", J.s(t, "name"))), 14, Ui.text(), true));
            box.addView(Ui.small("队长 " + J.s(t, "leaderName", "—") + " · " + J.i(t, "size") + "/" + J.i(t, "maxSize", 10) + " 人"));
            if (inTeam) {
                row.addView(tag("已在队伍", Ui.muted()));
            } else {
                boolean applyNeeded = J.b(t, "applyNeeded", false);
                Button b = Ui.accentBtn(applyNeeded ? "申请加入" : "加入");
                b.setOnClickListener(v -> Store.teamAct(applyNeeded ? "apply" : "join", tid, "", false, null));
                row.addView(b);
            }
            sc.addView(row);
        }
        return body;
    }

    private interface BoolCb { void run(boolean on); }
    private static Button teamBtn(String text, int bg, int fg, Runnable r) {
        Button b = Ui.btn(text, bg, fg);
        b.setOnClickListener(v -> r.run());
        return b;
    }
    private static View switchRow(String title, String sub, boolean checked, boolean editable, BoolCb cb) {
        LinearLayout r = Ui.row();
        r.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
        LinearLayout box = Ui.col();
        r.addView(box, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        box.addView(Ui.tv(title, 14, Ui.text()));
        box.addView(Ui.small(sub));
        Switch sw = new Switch(Ui.ctx);
        sw.setChecked(checked);
        sw.setEnabled(editable);
        sw.setAlpha(editable ? 1f : 0.4f);
        sw.setOnCheckedChangeListener((b, on) -> { if (editable && on != checked) cb.run(on); });
        r.addView(sw);
        return r;
    }

    // =====================================================================
    // 商店
    // =====================================================================
    public static View shop(Activity a) {
        LinearLayout root = page();
        LinearLayout head = Ui.card(16);
        head.setLayoutParams(Ui.match());
        root.addView(head);
        LinearLayout hr = Ui.row();
        head.addView(hr);
        double coins = Store.shopBalance.has("coins") ? J.d(Store.shopBalance, "coins") : Store.coins;
        int points = Store.shopBalance.has("points") ? J.i(Store.shopBalance, "points") : Store.points;
        LinearLayout c1 = Ui.col();
        c1.addView(Ui.small("金币"));
        c1.addView(moneyLine(Ui.shortNum(coins), 19));
        hr.addView(c1, Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 0, 0, 0, 0));
        LinearLayout c2 = Ui.col();
        c2.addView(Ui.small("点券"));
        c2.addView(Ui.tv("💎 " + Ui.shortNum(points), 19, Ui.text(), true));
        hr.addView(c2, Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 0, 0, 0, 0));
        TextView trophy = Ui.tv("🏆", 17, Ui.accent(), false, Gravity.CENTER);
        trophy.setBackground(Ui.round(Ui.accentSoft(), 99));
        hr.addView(trophy, new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40)));
        trophy.setOnClickListener(v -> Dialogs.rank(a));

        // 分类
        HorizontalScrollView hs = new HorizontalScrollView(Ui.ctx);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout chips = Ui.row();
        hs.addView(chips);
        final LinearLayout body = Ui.col();
        body.setLayoutParams(Ui.match());
        buildShopChips(chips, body, a);
        gap(root, hs, 14);
        root.addView(body, Ui.match());
        fillShopBody(body, a);
        return scroll(root);
    }

    /** 只需重画分类条和下方商品区，不销毁整页；点分类不会闪一下或跳回顶部。 */
    private static void buildShopChips(final LinearLayout chips, final LinearLayout body, final Activity a) {
        chips.removeAllViews();
        chips.addView(catChip("", "全部", Store.shopCat.isEmpty(), () -> { Store.shopCat = ""; buildShopChips(chips, body, a); fillShopBody(body, a); }));
        for (JSONObject c : Store.shopCats) {
            String id = J.s(c, "id");
            String icon = J.s(c, "icon");
            String nm = J.s(c, "name");
            // 顶部已经有本地的「全部」，服务端若也返回 all/全部 分类就不再重复显示
            if (id.isEmpty() || id.equals("all") || nm.equals("全部")) continue;
            final String cid = id;
            chips.addView(catChip(cid, (icon + " " + nm).trim(), Store.shopCat.equals(cid), () -> {
                Store.shopCat = cid; buildShopChips(chips, body, a); fillShopBody(body, a);
            }));
        }
    }

    private static void fillShopBody(LinearLayout body, Activity a) {
        body.removeAllViews();
        List<JSONObject> shown = new ArrayList<>();
        for (JSONObject it : Store.shopItems) {
            if (Store.shopCat.isEmpty() || Store.shopCat.equals(J.s(it, "category"))) shown.add(it);
        }
        if (!Store.shopLoaded) {
            LinearLayout loading = Ui.card(16);
            loading.setLayoutParams(Ui.match());
            gap(body, loading, 4);
            loading.addView(Ui.tv("正在读取商品…", 14, Ui.text2(), true));
            gap(loading, Ui.small("马上就好，正在从服务器获取线上商店"), 4);
            gap(body, progressLine(), 8);
        } else if (!Store.shopError.isEmpty()) {
            LinearLayout errCard = Ui.card(16);
            errCard.setLayoutParams(Ui.match());
            gap(body, errCard, 4);
            errCard.addView(Ui.tv("获取不到商品", 15, Ui.red(), true));
            gap(errCard, Ui.tv(Store.shopError, 13, Ui.text2()), 5);
            gap(errCard, Ui.small("请检查网络或服务器状态，点下面按钮重新获取。"), 4);
            Button retry = Ui.btn("重新获取商品", Ui.accent(), Color.WHITE);
            retry.setOnClickListener(v -> { Store.shopLoaded = false; Store.shopError = ""; Store.loadShop(); Store.changed(); });
            gap(errCard, retry, 10);
        } else if (shown.isEmpty()) {
            TextView tip = Ui.small("这个分类还没有商品");
            tip.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
            gap(body, tip, 4);
        }
        for (JSONObject it : shown) {
            boolean locked = J.b(it, "locked");
            boolean maxed = J.b(it, "maxed");
            boolean canBuy = J.b(it, "canBuy", true) && !locked;
            LinearLayout card = Ui.card(16);
            card.setLayoutParams(Ui.match());
            gap(body, card, 14);
            LinearLayout r = Ui.row();
            card.addView(r);
            r.setAlpha(canBuy || locked ? 1f : 0.65f);
            TextView ic = Ui.tv(J.s(it, "icon", "📦"), 24, Ui.text(), false, Gravity.CENTER);
            ic.setBackground(Ui.round(Ui.chip(), 12));
            r.addView(ic, new LinearLayout.LayoutParams(Ui.dp(46), Ui.dp(46)));
            LinearLayout box = Ui.col();
            r.addView(box, Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 14, 0, 8, 0));
            box.addView(Ui.tv(J.s(it, "name"), 16, Ui.text(), true));
            String desc = J.s(it, "desc"); if (!desc.isEmpty()) gap(box, Ui.tv(desc, 12, Ui.muted()), 5);
            String note = J.s(it, "note"); if (!note.isEmpty()) gap(box, Ui.tv(note, 11, Ui.muted()), 2);
            if (J.i(it, "limit") > 0) gap(box, Ui.tv("已买 " + J.i(it, "bought") + " / " + J.i(it, "limit"), 11, Ui.muted()), 2);
            String lr = J.s(it, "lockedReason"); if (!lr.isEmpty()) gap(box, Ui.tv(lr, 11, Ui.orange()), 2);
            if (locked) {
                r.addView(tag("不可购买", Ui.muted()));
            } else if (maxed) {
                r.addView(tag("已买满", Ui.muted()));
            } else {
                boolean coinPrice = J.s(it, "currency", "points").equals("coins");
                Button buy = Ui.btn((coinPrice ? "" : "💎 ") + Ui.shortNum(J.i(it, "price")), canBuy ? Ui.accent() : Ui.chip(), canBuy ? Color.WHITE : Ui.muted());
                if (coinPrice) {
                    buy.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_coin, 0, 0, 0);
                    buy.setCompoundDrawablePadding(Ui.dp(4));
                }
                buy.setEnabled(canBuy);
                buy.setOnClickListener(v -> { Store.buyShop(it, null); });
                r.addView(buy);
            }
        }
        // 股市入口
        LinearLayout stock = Ui.card(16);
        stock.setLayoutParams(Ui.match());
        gap(body, stock, 16);
        LinearLayout sr = Ui.row();
        stock.addView(sr);
        TextView sicon = Ui.tv("📈", 22, Ui.text(), false, Gravity.CENTER);
        sicon.setBackground(Ui.round(Ui.chip(), 12));
        sr.addView(sicon, new LinearLayout.LayoutParams(Ui.dp(46), Ui.dp(46)));
        LinearLayout sbox = Ui.col();
        sr.addView(sbox, Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 12, 0, 0, 0));
        sbox.addView(Ui.tv("交易所 · 股市", 15, Ui.text(), true));
        sbox.addView(Ui.small("看行情、买卖份额，盈亏自负"));
        sr.addView(Ui.tv("›", 20, Ui.muted()));
        stock.setOnClickListener(v -> { MainActivity act = MainActivity.get(); if (act != null) act.openStock(); });
        TextView tip = Ui.tv("买东西直接从点券 / 金币里扣，失败会自动退回。买完立刻生效，不用重启服务器。", 12, Ui.muted());
        gap(body, tip, 14);
    }

    /** 金币数值 + 原生矢量金币图标（老系统没有金币 emoji 字形，不会显示成方块）。 */
    private static LinearLayout moneyLine(String value, int sp) {
        LinearLayout r = Ui.row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(Ui.ctx);
        iv.setImageResource(R.drawable.ic_coin);
        iv.setContentDescription("金币");
        int px = Ui.dp(sp + 1);
        r.addView(iv, Ui.margins(new LinearLayout.LayoutParams(px, px), 0, 0, Ui.dp(4), 0));
        r.addView(Ui.tv(value, sp, Ui.text(), true));
        return r;
    }

    private static ProgressBar progressLine() {
        ProgressBar p = new ProgressBar(Ui.ctx, null, android.R.attr.progressBarStyleHorizontal);
        p.setIndeterminate(true);
        p.getIndeterminateDrawable().setColorFilter(Ui.accent(), android.graphics.PorterDuff.Mode.SRC_IN);
        p.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(3)));
        return p;
    }

    private static TextView catChip(String id, String text, boolean active, Runnable onClick) {
        TextView t = Ui.tv(text, 13, active ? Color.WHITE : Ui.text(), true);
        t.setPadding(Ui.dp(16), Ui.dp(9), Ui.dp(16), Ui.dp(9));
        t.setBackground(Ui.round(active ? Ui.accent() : Ui.card(), 99));
        t.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams p = Ui.wrap(); p.setMargins(0, 0, Ui.dp(8), 0);
        t.setLayoutParams(p);
        return t;
    }

    // =====================================================================
    // 头衔
    // =====================================================================
    private static String leftText(JSONObject t) {
        double until = J.d(t, "until");
        if (until > 0) {
            double left = until - System.currentTimeMillis();
            if (left <= 0) return "";
            double days = left / 86400000d;
            if (days < 1) return Math.max(1, Math.round(left / 3600000d)) + " 小时";
            return Ui.round1(days) + " 天";
        }
        return "";
    }
    private static String condText(JSONObject t) {
        String perm = J.s(t, "permission");
        if (!perm.isEmpty()) return "需要权限 " + perm;
        double v = J.d(t, "conditionValue");
        switch (J.s(t, "conditionType")) {
            case "playtime": return "累计在线 " + ((long) (v / 3600000)) + " 小时";
            case "daily_playtime": return "今日在线 " + Ui.round1(v / 3600000) + " 小时";
            case "statistic": {
                String st = J.s(t, "statName", J.s(t, "statistic"));
                String nm = st.equals("mining") ? "挖矿" : st.equals("farming") ? "收获" : st.equals("deaths") ? "死亡" : st.equals("fishing") ? "钓鱼" : st.equals("kills") ? "击杀" : st.equals("mobkills") ? "杀怪" : st;
                return nm + " " + ((long) v) + " 次";
            }
            case "festival": return "节日活动";
            case "manual": return "管理员发放";
            default: return "—";
        }
    }
    public static View titles(Activity a) {
        LinearLayout root = page();
        JSONObject activeT = null;
        for (JSONObject t : Store.titles) if (J.b(t, "active")) { activeT = t; break; }
        String activeName;
        if (activeT != null) activeName = plain(J.s(activeT, "display", J.s(activeT, "id")));
        else activeName = Store.activeTitle.isEmpty() ? "还没戴头衔" : plain(Store.activeTitle);
        String base = Store.activeTitle.isEmpty() && activeT == null ? "在下面挑一个戴上" : "当前佩戴中";
        if (activeT != null) { String lf = leftText(activeT); if (!lf.isEmpty()) base += " · 剩 " + lf; }
        LinearLayout ac = Ui.card(16);
        ac.setLayoutParams(Ui.match());
        root.addView(ac);
        LinearLayout ar = Ui.row();
        ac.addView(ar);
        LinearLayout ab = Ui.col();
        ar.addView(ab, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ab.addView(Ui.tv(activeName, 18, Ui.text(), true));
        ab.addView(Ui.small(base));
        if (!Store.activeTitle.isEmpty() || activeT != null) {
            Button off = Ui.btn("取下", Ui.accentSoft(), Ui.accent());
            off.setOnClickListener(v -> Store.equipTitle(""));
            ar.addView(off);
        }
        LinearLayout list = Ui.card(16);
        list.setLayoutParams(Ui.match());
        gap(root, list, 14);
        if (Store.titleTotal > 0) list.addView(Ui.small("已解锁 " + Store.titleUnlocked + " / " + Store.titleTotal), Ui.margins(Ui.wrap(), 0, 0, 0, 6));
        if (Store.titles.isEmpty()) {
            TextView tip = Ui.small("服务器上没有配头衔，或者没装 LinuxTitle");
            tip.setGravity(Gravity.CENTER);
            tip.setPadding(0, Ui.dp(18), 0, Ui.dp(18));
            list.addView(tip, Ui.match());
        }
        for (int i = 0; i < Store.titles.size(); i++) {
            JSONObject t = Store.titles.get(i);
            boolean unlocked = J.b(t, "unlocked"), active = J.b(t, "active");
            LinearLayout row = Ui.row();
            row.setGravity(Gravity.TOP);
            row.setPadding(0, Ui.dp(11), 0, Ui.dp(11));
            LinearLayout box = Ui.col();
            row.addView(box, Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 0, 0, 8, 0));
            box.addView(Ui.tv(plain(J.s(t, "display", J.s(t, "id"))), 15, unlocked || active ? Ui.text() : Ui.text2(), active));
            box.addView(Ui.tv(condText(t), 12, Ui.muted()));
            String lf = leftText(t);
            if (unlocked && !lf.isEmpty()) gap(box, Ui.tv("⏳ 剩 " + lf, 11.5f, Ui.orange(), true), 2);
            if (!unlocked && J.d(t, "progress") > 0 && J.d(t, "conditionValue") > 0) {
                double pct = Math.min(1, J.d(t, "progress") / Math.max(1, J.d(t, "conditionValue")));
                gap(box, Ui.progress((float) pct), 4);
                gap(box, Ui.small("进度 " + Math.round(pct * 100) + "%"), 2);
            }
            if (active) row.addView(tag("佩戴中", Ui.accent()));
            else if (unlocked) {
                Button wear = Ui.btn("戴上", Ui.accentSoft(), Ui.accent());
                wear.setOnClickListener(v -> Store.equipTitle(J.s(t, "id")));
                row.addView(wear);
            } else row.addView(tag("未解锁", Ui.muted()));
            list.addView(row);
            if (i < Store.titles.size() - 1) list.addView(Ui.divider());
        }
        return scroll(root);
    }

    // =====================================================================
    // 更多 / 设置
    // =====================================================================
    public static View more(Activity a) {
        LinearLayout root = page();
        if (Store.canManage) {
            LinearLayout c = Ui.card(16);
            c.setLayoutParams(Ui.match());
            root.addView(c);
            LinearLayout r = Ui.row();
            c.addView(r);
            TextView ic = Ui.tv("🛠", 17, Ui.accent(), true, Gravity.CENTER);
            ic.setBackground(Ui.round(Ui.accentSoft(), 12));
            r.addView(ic, new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40)));
            LinearLayout box = Ui.col();
            r.addView(box, Ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 12, 0, 0, 0));
            box.addView(Ui.tv("服务器管理", 15, Ui.text(), true));
            box.addView(Ui.small("在线玩家、反馈、惩罚、假人、命令"));
            r.addView(Ui.tv("›", 20, Ui.muted()));
            c.setOnClickListener(v -> { MainActivity act = MainActivity.get(); if (act != null) act.openAdmin(); });
        }
        // 账号卡
        LinearLayout acc = Ui.card(16);
        acc.setLayoutParams(Ui.match());
        gap(root, acc, 14);
        acc.addView(Ui.infoRow("登录账号", Store.name));
        acc.addView(Ui.infoRow("服务器", Store.serverText.replaceFirst("^https?://", "")));
        acc.addView(Ui.infoRow("玩家身份", Ui.roleLabel(Store.role)));
        acc.addView(Ui.infoRow("头衔", Store.titleName.isEmpty() ? "无" : plain(Store.titleName)));
        acc.addView(Ui.infoRow("队伍", Store.teamName.isEmpty() ? "无" : plain(Store.teamName)));
        acc.addView(Ui.infoRow("连接加密", Store.secure ? "已加密（AES-256-GCM）" : "明文（服务器未强制加密）", Store.secure ? Ui.green() : Ui.text()));

        // 显示与提醒
        LinearLayout disp = Ui.card(16);
        disp.setLayoutParams(Ui.match());
        gap(root, disp, 14);
        final boolean[] darkMode = {Store.dark};
        disp.addView(switchRow("深色模式", "默认深色，可切换浅色", darkMode[0], true, on -> {
            Store.dark = on; Ui.dark = on; Store.savePrefs(); Store.changed();
        }));
        disp.addView(Ui.divider());
        disp.addView(switchRow("软件内提醒", "在软件里收到新消息：顶部弹一条 + 系统提示音 + 振动", Store.notifyInApp, true, on -> {
            Store.notifyInApp = on; Store.savePrefs();
            if (on) Store.toast("已开启软件内提醒");
        }));
        disp.addView(Ui.divider());
        disp.addView(switchRow("软件外提醒", "退到后台也推一条系统通知（要通知权限）", Store.notifyOut, true, on -> {
            Store.notifyOut = on; Store.savePrefs();
            if (on && MainActivity.get() != null) MainActivity.get().askNotifyPermission();
        }));

        // 强调色
        LinearLayout th = Ui.card(16);
        th.setLayoutParams(Ui.match());
        gap(root, th, 14);
        th.addView(Ui.tv("强调色", 15, Ui.text(), true));
        LinearLayout sw = Ui.row();
        gap(th, sw, 10);
        final int[] colors = {0xFF2E8BFF, 0xFFE75A8D, 0xFF2FAE74, 0xFFB9A07A, 0xFF22262E, 0xFF8A919E};
        for (int i = 0; i < Ui.ACCENT_NAMES.length; i++) {
            final int idx = i;
            TextView dot = Ui.tv(Store.accentIndex == i ? "✓" : "", 14, Color.WHITE, true, Gravity.CENTER);
            dot.setBackground(Ui.round(colors[i], 99));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(36), Ui.dp(36));
            lp.rightMargin = Ui.dp(10);
            sw.addView(dot, lp);
            dot.setOnClickListener(v -> { Store.accentIndex = idx; Ui.accentIndex = idx; Store.savePrefs(); Store.changed(); });
        }
        gap(th, Ui.small("现在是「" + Ui.ACCENT_NAMES[Math.max(0, Math.min(Store.accentIndex, 5))] + "」，主按钮和选中态都会跟着变"), 8);

        // 接口地址
        LinearLayout srv = Ui.card(16);
        srv.setLayoutParams(Ui.match());
        gap(root, srv, 14);
        srv.addView(Ui.tv("接口地址", 15, Ui.text(), true));
        final EditText url = Ui.edit("https://服务器IP:49283", Store.serverText);
        url.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        gap(srv, url, 8);
        LinearLayout br = Ui.row();
        gap(srv, br, 8);
        Button save = Ui.accentBtn("保存地址");
        Button test = Ui.ghostBtn("测试连接");
        br.addView(save, Ui.margins(Ui.wrap(), 0, 0, 8, 0));
        br.addView(test);
        final TextView result = Ui.tv("", 12, Ui.muted());
        save.setOnClickListener(v -> {
            String s = url.getText().toString().trim();
            if (s.isEmpty()) { Store.toast("地址不能为空"); return; }
            Store.applyServer(s);
            Store.serverText = s;
            Store.savePrefs();
            Store.changed();
        });
        test.setOnClickListener(v -> {
            result.setText("正在连…"); result.setTextColor(Ui.muted());
            Store.testServer(url.getText().toString().trim(), msg -> {
                String m = msg == null ? "连不上服务器" : msg;
                boolean okk = m.startsWith("连接成功");
                result.setText(m);
                result.setTextColor(okk ? Ui.green() : Ui.red());
            });
        });
        gap(srv, result, 4);

        // 多服务器
        LinearLayout multi = Ui.card(16);
        multi.setLayoutParams(Ui.match());
        gap(root, multi, 14);
        multi.addView(Ui.tv("服务器列表", 15, Ui.text(), true));
        multi.addView(Ui.small("最多保存 5 台服务器，点击即可切换"), Ui.margins(Ui.wrap(), 0, 2, 0, 6));
        for (int i = 0; i < Store.servers.size(); i++) {
            final int idx = i;
            JSONObject sv = Store.servers.get(i);
            LinearLayout row = Ui.row();
            row.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
            row.setBackground(Ui.round(Ui.chip(), 12));
            boolean cur = Store.serverText.equals(J.s(sv, "url"));
            LinearLayout box = Ui.col();
            row.addView(box, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            box.addView(Ui.tv(J.s(sv, "name", "服务器 " + (i + 1)), 14, Ui.text(), true));
            box.addView(Ui.small(J.s(sv, "url").replaceFirst("^https?://", "")));
            if (cur) row.addView(tag("当前", Ui.green()));
            else {
                TextView use = Ui.action("使用", Ui.accent());
                use.setOnClickListener(v -> { Store.setServer(idx); Store.changed(); });
                row.addView(use);
            }
            gap(multi, row, 6);
        }
        Button add = Ui.ghostBtn("＋ 添加服务器");
        gap(multi, add, 8);
        add.setOnClickListener(v -> addServerDialog(a));

        // 关于
        LinearLayout about = Ui.card(16);
        about.setLayoutParams(Ui.match());
        gap(root, about, 14);
        about.addView(Ui.infoRow("服务器插件", Store.serverVersion.isEmpty() ? "读取中…" : Store.serverName + " " + Store.serverVersion));
        about.addView(Ui.infoRow("App 版本", MainActivity.APP_VERSION + " · 原生安卓版"));
        about.addView(Ui.infoRow("当前服务器", Store.serverText.replaceFirst("^https?://", "")));

        Button logout = Ui.btn("退出登录", Ui.chip(), Ui.red());
        gap(root, logout, 14);
        logout.setLayoutParams(Ui.matchH(Ui.dp(46)));
        logout.setOnClickListener(v -> Dialogs.confirm(a, "退出登录", "确定退出当前账号？", () -> Store.logout()));
        return scroll(root);
    }

    private static void addServerDialog(Activity a) {
        if (Store.servers.size() >= 5) { Store.toast("最多保存 5 台服务器"); return; }
        LinearLayout l = Ui.col();
        final EditText nm = Ui.edit("名称（如 主服）", "");
        final EditText url = Ui.edit("https://服务器IP:端口", "");
        l.addView(nm); Ui.addSpaced(l, url, 8);
        AlertDialog d = Dialogs.sheet(a, "添加服务器", l, "保存", () -> {
            String n = nm.getText().toString().trim();
            String u = url.getText().toString().trim();
            if (u.isEmpty()) { Store.toast("地址不能为空"); return; }
            if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u;
            if (n.isEmpty()) n = "服务器 " + (Store.servers.size() + 1);
            try {
                JSONObject o = new JSONObject();
                o.put("name", n); o.put("url", u);
                Store.servers.add(o);
                Store.saveServers();
                Store.toast("已添加");
                Store.changed();
            } catch (Exception e) { Store.toast("保存失败"); }
        });
        d.show();
    }
}
