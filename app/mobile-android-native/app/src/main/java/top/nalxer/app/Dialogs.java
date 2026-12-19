package top.nalxer.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** 通用原生弹窗：提示、确认、输入、列表 sheet、排行榜、在线玩家、转账。 */
public final class Dialogs {
    private Dialogs() {}

    public interface OnText { void run(String text); }

    public static AlertDialog.Builder b(Activity a) {
        return new AlertDialog.Builder(a, Ui.dark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
    }

    private static AlertDialog track(AlertDialog d, Activity a) {
        if (a instanceof MainActivity && d != null) {
            MainActivity m = (MainActivity) a;
            m.dialogOpen = true;
            d.setOnDismissListener(x -> m.dialogOpen = false);
        }
        return d;
    }

    public static void message(Activity a, String title, String msg) {
        if (a == null || a.isFinishing()) return;
        AlertDialog d = b(a).setTitle(title).setMessage(msg == null ? "" : msg).setPositiveButton("知道了", null).show();
        track(d, a);
    }

    public static void confirm(Activity a, String title, String msg, Runnable ok) {
        if (a == null || a.isFinishing()) return;
        AlertDialog dlg = b(a).setTitle(title).setMessage(msg).setNegativeButton("取消", null)
                .setPositiveButton("确定", (d, w) -> { if (ok != null) ok.run(); }).show();
        track(dlg, a);
    }

    public static void prompt(Activity a, String title, String hint, String value, boolean numeric, OnText cb) {
        if (a == null || a.isFinishing()) return;
        final EditText e = Ui.edit(hint, value == null ? "" : value);
        if (numeric) e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        LinearLayout box = Ui.col();
        box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), 0);
        Ui.add(box, e);
        AlertDialog dlg = b(a).setTitle(title).setView(box).setNegativeButton("取消", null)
                .setPositiveButton("确定", (d, w) -> { if (cb != null) cb.run(e.getText().toString()); }).show();
        track(dlg, a);
    }

    /** 内容可滚动的原生弹层。 */
    public static AlertDialog sheet(Activity a, String title, View content, String positive, Runnable onPositive) {
        if (a == null || a.isFinishing()) return null;
        ScrollView sc = new ScrollView(a);
        LinearLayout box = Ui.col();
        box.setPadding(Ui.dp(18), Ui.dp(8), Ui.dp(18), Ui.dp(4));
        if (content != null) Ui.add(box, content);
        sc.addView(box);
        AlertDialog.Builder bb = b(a).setTitle(title).setView(sc).setNegativeButton("关闭", null);
        if (positive != null) bb.setPositiveButton(positive, (d, w) -> { if (onPositive != null) onPositive.run(); });
        AlertDialog d = bb.show();
        track(d, a);
        return d;
    }

    // ---------- 排行榜 ----------
    public static void rank(final Activity a) {
        if (a == null || a.isFinishing()) return;
        final String[] types = {"coins", "points", "stock", "level"};
        final String[] names = {"金币", "点券", "股市", "等级"};
        LinearLayout box = Ui.col();
        final LinearLayout listBox = Ui.col();
        int cur = 0;
        for (int i = 0; i < types.length; i++) if (types[i].equals(Store.rankType)) cur = i;
        final int[] sel = {cur};
        final Runnable[] reload = new Runnable[1];
        reload[0] = () -> {
            listBox.removeAllViews();
            Ui.add(listBox, Ui.small("加载中…"));
            Store.loadRank(types[sel[0]], () -> {
                listBox.removeAllViews();
                if (!Store.rankAvailable) { Ui.add(listBox, Ui.small("服务器没装 LinuxShop，这个榜单暂时没有数据。")); return; }
                if (Store.rankList.isEmpty()) { Ui.add(listBox, Ui.small("暂时还没有数据。")); return; }
                int n = 1;
                for (JSONObject o : Store.rankList) {
                    double v = J.d(o, "value");
                    String val;
                    if ("points".equals(types[sel[0]]) || "level".equals(types[sel[0]])) val = String.valueOf((long) v);
                    else val = Ui.money(v);
                    LinearLayout row = Ui.row();
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(0, Ui.dp(7), 0, Ui.dp(7));
                    TextView rk = Ui.tv(n + ". ", 15, n <= 3 ? Ui.accent() : Ui.muted(), true);
                    Ui.add(row, rk);
                    Ui.add(row, Ui.tv(J.s(o, "name"), 15, Ui.text(), true));
                    Ui.add(row, Ui.hSpacer());
                    Ui.add(row, Ui.tv(val, 15, Ui.accent(), true));
                    Ui.add(listBox, row);
                    Ui.add(listBox, Ui.divider());
                    n++;
                }
                if (Store.rankTime > 0) Ui.addSpaced(listBox, Ui.small("统计时间：" + Ui.day((long) Store.rankTime)), 6);
            });
        };
        Ui.Seg seg = Ui.seg(names, sel[0], i -> { sel[0] = i; reload[0].run(); });
        Ui.add(box, seg);
        Ui.addSpaced(box, listBox, 10);
        reload[0].run();
        sheet(a, "排行榜", box, null, null);
    }

    // ---------- 在线玩家 ----------
    public static void online(final Activity a) {
        if (a == null || a.isFinishing()) return;
        final LinearLayout box = Ui.col();
        Store.loadOnline();
        if (Store.online.isEmpty()) Ui.add(box, Ui.small("当前没有在线玩家。"));
        for (JSONObject p : Store.online) {
            LinearLayout row = Ui.row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
            Ui.add(row, Ui.avatar(J.s(p, "name")));
            LinearLayout col = Ui.col();
            col.setPadding(Ui.dp(10), 0, 0, 0);
            Ui.add(col, Ui.tv(J.s(p, "name"), 15, Ui.text(), true));
            Ui.add(col, Ui.small(Ui.roleLabel(J.s(p, "role", "player")) + " · Lv." + J.i(p, "level")));
            Ui.add(row, col);
            Ui.add(row, Ui.hSpacer());
            Ui.add(row, Ui.tv(J.s(p, "world"), 12, Ui.muted()));
            Ui.add(box, row);
            Ui.add(box, Ui.divider());
        }
        sheet(a, "在线玩家（" + Store.online.size() + "）", box, null, null);
    }

    // ---------- 转账 ----------
    public static void transfer(final Activity a, String initType) {
        if (a == null || a.isFinishing()) return;
        LinearLayout box = Ui.col();
        final String[] cur = {"points".equals(initType) ? "points" : "coins"};
        final Runnable[] info = new Runnable[1];
        final TextView bal = Ui.tv("", 14, Ui.text2());
        final EditText target = Ui.edit("对方游戏 ID", "");
        final EditText amount = Ui.numEdit("数量", "");
        info[0] = () -> {
            if ("points".equals(cur[0])) bal.setText("点券余额：" + (Store.hasPoints ? String.valueOf(Store.points) : "—"));
            else bal.setText("金币余额：" + (Store.hasCoins ? Ui.money(Store.coins) : "—"));
        };
        Ui.add(box, Ui.seg(new String[]{"点卷", "金币"}, "points".equals(cur[0]) ? 0 : 1, i -> { cur[0] = i == 0 ? "points" : "coins"; info[0].run(); }));
        Ui.addSpaced(box, bal, 8);
        Ui.addSpaced(box, Ui.label("转给谁"), 8);
        Ui.add(box, target);
        Ui.addSpaced(box, Ui.label("数量"), 8);
        Ui.add(box, amount);
        info[0].run();
        Store.loadTransfer();
        final AlertDialog[] holder = new AlertDialog[1];
        LinearLayout buttons = Ui.row();
        TextView cancel = Ui.ghostBtn("取消");
        TextView ok = Ui.accentBtn("确认转账");
        buttons.addView(cancel, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        buttons.addView(ok, Ui.lp(Ui.dp(10), ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Ui.addSpaced(box, buttons, 14);
        holder[0] = sheet(a, "转账", box, null, null);
        cancel.setOnClickListener(v -> { if (holder[0] != null) holder[0].dismiss(); });
        ok.setOnClickListener(v -> {
            double amt;
            try { amt = Double.parseDouble(amount.getText().toString().trim()); } catch (Exception e) { Store.toast("金额要大于 0"); return; }
            Store.transfer(cur[0], target.getText().toString(), amt, (r, msg) -> {
                if (r != null && J.b(r, "ok") && holder[0] != null) holder[0].dismiss();
            });
        });
    }

    // ---------- 在线奖励 / 签到 ----------
    public static void checkIn(final Activity a) {
        if (a == null || a.isFinishing()) return;
        Store.loadCheckIn();
        LinearLayout box = Ui.col();
        Ui.add(box, Ui.title("每日签到", 18));
        Ui.addSpaced(box, Ui.tv(Store.signedToday ? "今天已经签到" : "今天还没有签到", 15, Store.signedToday ? Ui.green() : Ui.orange(), true), 6);
        Ui.addSpaced(box, Ui.infoRow("已连续签到", Store.signStreak + " 天"), 4);
        Ui.addSpaced(box, Ui.infoRow("自动签到卡", Store.buffAuto ? (Store.buffAutoLeft.isEmpty() ? "生效中" : "生效中 · 剩余 " + Store.buffAutoLeft) : "未生效"), 4);
        Ui.addSpaced(box, Ui.infoRow("双倍签到卡", Store.buffDouble ? (Store.buffDoubleLeft.isEmpty() ? "生效中" : "生效中 · 剩余 " + Store.buffDoubleLeft) : "未生效"), 4);
        Ui.addSpaced(box, Ui.small("签到卡可以在商店购买。连续签到天数越多，奖励越丰厚。"), 8);
        if (!Store.signedToday) {
            TextView sign = Ui.accentBtn("立即签到");
            sign.setOnClickListener(v -> Store.signIn());
            LinearLayout.LayoutParams lp = Ui.match(); lp.topMargin = Ui.dp(12);
            box.addView(sign, lp);
        }
        sheet(a, "签到", box, null, null);
    }

    // ---------- 通用小表单：单输入 ----------
    public static void ask(final Activity a, String title, String hint, boolean numeric, final OnText cb) {
        prompt(a, title, hint, "", numeric, cb);
    }

    // ---------- 补签日历 ----------
    public static void makeup(final Activity a) {
        if (a == null || a.isFinishing()) return;
        final Calendar now = Calendar.getInstance();
        final int[] ym = {now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1};
        final List<JSONObject> days = new ArrayList<>();
        final int[] meta = {0, 0, 1, 0}; // firstWeekday, cards, cost, maxDays
        final String[] selected = {""};
        final String[] msg = {""};
        final boolean[] busy = {false};
        final String[] week = {"一", "二", "三", "四", "五", "六", "日"};

        final LinearLayout box = Ui.col();
        box.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(16), Ui.dp(4));
        ScrollView sc = new ScrollView(a);
        sc.addView(box);

        final AlertDialog[] holder = new AlertDialog[1];
        final Runnable[] render = new Runnable[1];
        final Runnable[] load = new Runnable[1];

        render[0] = () -> {
            box.removeAllViews();
            LinearLayout nav = Ui.row();
            nav.setGravity(Gravity.CENTER_VERTICAL);
            Button prev = Ui.ghostBtn("‹ 上个月");
            Button next = Ui.ghostBtn("下个月 ›");
            TextView title = Ui.tv(ym[0] + " 年 " + ym[1] + " 月", 15, Ui.text(), true);
            title.setGravity(Gravity.CENTER);
            nav.addView(prev);
            nav.addView(title, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            nav.addView(next);
            Ui.addSpaced(box, nav, 0);
            prev.setOnClickListener(v -> {
                int m = ym[1] - 1; int y = ym[0];
                if (m < 1) { m = 12; y -= 1; }
                ym[0] = y; ym[1] = m; selected[0] = ""; msg[0] = "";
                render[0].run(); load[0].run();
            });
            next.setOnClickListener(v -> {
                int m = ym[1] + 1; int y = ym[0];
                if (m > 12) { m = 1; y += 1; }
                ym[0] = y; ym[1] = m; selected[0] = ""; msg[0] = "";
                render[0].run(); load[0].run();
            });

            LinearLayout weekRow = Ui.row();
            for (String w : week) {
                TextView t = Ui.tv(w, 11, Ui.muted());
                t.setGravity(Gravity.CENTER);
                weekRow.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            Ui.addSpaced(box, weekRow, 8);

            List<JSONObject> cells = new ArrayList<>();
            for (int i = 0; i < meta[0]; i++) cells.add(null);
            cells.addAll(days);
            while (cells.size() % 7 != 0) cells.add(null);
            for (int i = 0; i < cells.size(); i += 7) {
                LinearLayout row = Ui.row();
                for (int c = 0; c < 7; c++) {
                    JSONObject d = cells.get(i + c);
                    if (d == null) {
                        View blank = new View(a);
                        row.addView(blank, new LinearLayout.LayoutParams(0, Ui.dp(38), 1f));
                        continue;
                    }
                    final String state = J.s(d, "state"), date = J.s(d, "date");
                    final boolean canPick = "missed".equals(state) && J.b(d, "makeup_enabled");
                    final boolean sel = !date.isEmpty() && date.equals(selected[0]);
                    int bg = sel ? Ui.accent() : Ui.card();
                    int border;
                    if (sel) border = Ui.accent();
                    else if ("signed".equals(state)) border = Color.argb(153, Color.red(Ui.green()), Color.green(Ui.green()), Color.blue(Ui.green()));
                    else if ("today".equals(state)) border = Ui.accent();
                    else border = Ui.cardLine();
                    int fg;
                    if (sel) fg = Color.WHITE;
                    else if ("signed".equals(state)) fg = Ui.green();
                    else if ("today".equals(state)) fg = Ui.accent();
                    else if (canPick) fg = Ui.text();
                    else fg = Ui.muted();
                    TextView cell = Ui.tv(String.valueOf(J.i(d, "day")), 13, fg, true);
                    cell.setGravity(Gravity.CENTER);
                    cell.setBackground(Ui.roundStroke(bg, 10, border, 1));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(38), 1f);
                    lp.setMargins(Ui.dp(3), Ui.dp(3), Ui.dp(3), Ui.dp(3));
                    cell.setLayoutParams(lp);
                    if ("future".equals(state) || "too-old".equals(state)) cell.setAlpha(0.35f);
                    cell.setOnClickListener(v -> {
                        if (!canPick) return;
                        selected[0] = date; msg[0] = "";
                        render[0].run();
                    });
                    row.addView(cell);
                }
                Ui.addSpaced(box, row, 4);
            }

            Ui.addSpaced(box, Ui.small("每次扣 " + meta[2] + " 张补签卡（现有 " + meta[1] + " 张，最多补 " + meta[3] + " 天内的）"), 8);
            if (!msg[0].isEmpty()) Ui.addSpaced(box, Ui.tv(msg[0], 13, Ui.red()), 6);
            boolean empty = selected[0].isEmpty();
            Button go = Ui.btn(busy[0] ? "补签中…" : (empty ? "选中日期后补签" : "补签 " + selected[0]),
                    empty ? Ui.chip() : Ui.accent(), empty ? Ui.muted() : Color.WHITE);
            go.setEnabled(!empty && !busy[0]);
            go.setOnClickListener(v -> {
                if (selected[0].isEmpty() || busy[0]) return;
                busy[0] = true; msg[0] = "";
                final String date = selected[0];
                render[0].run();
                Store.post("/api/signin/makeup", J.obj("date", date), (r, err) -> {
                    busy[0] = false;
                    if (err != null) { msg[0] = err; render[0].run(); return; }
                    boolean ok = J.b(r, "ok");
                    String text = J.s(r, "message", ok ? "补签成功" : "补签失败");
                    Store.toast(text);
                    if (ok) {
                        selected[0] = "";
                        Store.loadCheckIn(); Store.loadMe();
                        render[0].run();
                        load[0].run();
                    } else {
                        msg[0] = text;
                        render[0].run();
                    }
                });
            });
            Ui.addSpaced(box, go, 12);
        };

        load[0] = () -> {
            if (holder[0] == null || !holder[0].isShowing()) return;
            Store.get("/api/signin/calendar?year=" + ym[0] + "&month=" + ym[1], (r, err) -> {
                if (holder[0] == null || !holder[0].isShowing()) return;
                if (err != null) { msg[0] = err; render[0].run(); return; }
                if (!J.b(r, "ok")) { msg[0] = J.s(r, "message", "服务器没接上签到插件"); render[0].run(); return; }
                JSONObject data = J.m(r, "data");
                days.clear();
                JSONArray arr = J.arr(data, "days");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) days.add(o);
                }
                meta[0] = J.i(data, "first_weekday");
                meta[1] = J.i(data, "cards");
                meta[2] = J.i(data, "makeup_cost", 1);
                if (meta[2] <= 0) meta[2] = 1;
                meta[3] = J.i(data, "makeup_max_days");
                msg[0] = "";
                render[0].run();
            });
        };

        holder[0] = b(a).setTitle("补签日历").setView(sc).setNegativeButton("关闭", null).create();
        holder[0].show();
        track(holder[0], a);
        load[0].run();
    }
}
