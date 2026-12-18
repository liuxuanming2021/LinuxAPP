package top.nalxer.app;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

/** 股市（原生控件实现，完全对齐 iOS StockView：K 线、账户、行情列表、买卖/杠杆/平仓/追加保证金、风险预警与强平提示）。 */
public final class StockScreen {
    private StockScreen() {}

    private static Activity act;
    private static LinearLayout root, bannerHolder, bodyHolder, tickerHolder;
    private static FrameLayout frame;
    private static View glow;
    private static String builtSig = "";
    private static ObjectAnimator bannerAnim, glowAnim;

    static int shares = 10;
    static boolean busy = false;
    static long lastDanger = 0L;
    static boolean riskDialogShowing = false;
    static boolean inputOpen = false;

    public static void resetOnOpen() {
        shares = 10;
        busy = false;
        lastDanger = 0L;
        riskDialogShowing = false;
        inputOpen = false;
        Store.stockSelected = "";
        cancelAnims();
    }

    private static void cancelAnims() {
        try { if (bannerAnim != null) bannerAnim.cancel(); } catch (Exception ignore) {}
        try { if (glowAnim != null) glowAnim.cancel(); } catch (Exception ignore) {}
        bannerAnim = null; glowAnim = null;
    }

    private static void haptic(boolean ok) {
        try {
            if (act == null) return;
            Vibrator v = (Vibrator) act.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ok ? 25 : 55, ok ? 140 : 255));
            else v.vibrate(ok ? 25 : 55);
        } catch (Exception ignore) {}
    }

    private static int riskColor(int risk) {
        if (risk >= 2) return Ui.red();
        if (risk == 1) return Ui.yellow();
        return Ui.green();
    }

    private static List<JSONObject> stocks() {
        return J.a(Store.stockData, "stocks");
    }

    private static JSONObject currentStock() {
        List<JSONObject> list = stocks();
        if (list.isEmpty()) return new JSONObject();
        for (JSONObject s : list) if (J.s(s, "id").equals(Store.stockSelected)) return s;
        return list.get(0);
    }

    private static AlertDialog.Builder builder() {
        return Dialogs.b(act);
    }

    private static void gap(LinearLayout p, View c, float top) { Ui.addSpaced(p, c, top); }

    // ================= 构建 =================

    public static View build(final Activity a) {
        act = a;
        Ui.accentIndex = Store.accentIndex;
        Ui.dark = Store.dark;
        cancelAnims();
        bannerHolder = null; bodyHolder = null; tickerHolder = null; glow = null; frame = null;

        root = Ui.col();
        root.setBackgroundColor(Ui.bg());
        boolean avail = Store.stockAvailable;
        boolean usable = avail && J.b(Store.stockData, "usable");
        builtSig = avail + ":" + usable;

        if (!avail) {
            root.addView(empty("服务器没装 LinuxShop，股市不可用"), Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            arm(a);
            return root;
        }
        if (!usable) {
            root.addView(empty("金币需 ≥ " + Ui.money(J.d(Store.stockData, "minBalance")) + " 才能使用股市"), Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            arm(a);
            return root;
        }

        bannerHolder = Ui.col();
        root.addView(bannerHolder, Ui.match());

        ScrollView sc = new ScrollView(a);
        sc.setFillViewport(false);
        bodyHolder = Ui.col();
        bodyHolder.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(22));
        sc.addView(bodyHolder, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sc, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        tickerHolder = Ui.col();
        tickerHolder.setBackgroundColor(Ui.card());
        root.addView(tickerHolder, Ui.match());

        frame = new FrameLayout(a);
        frame.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        glow = new GlowView(a);
        glow.setClickable(false);
        glow.setFocusable(false);
        glow.setAlpha(0f);
        glow.setVisibility(View.GONE);
        frame.addView(glow, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        render();
        arm(a);
        return frame;
    }

    private static void arm(final Activity a) {
        if (!(a instanceof MainActivity)) return;
        final MainActivity m = (MainActivity) a;
        m.liveUpdater = () -> {
            if (!m.stockOpen) return;
            boolean avail = Store.stockAvailable;
            boolean usable = avail && J.b(Store.stockData, "usable");
            String now = avail + ":" + usable;
            if (!now.equals(builtSig)) { m.rebuild(true); return; }
            if (bodyHolder != null && root != null && root.getParent() != null) render();
        };
    }

    private static View empty(String text) {
        LinearLayout box = Ui.col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(Ui.dp(30), Ui.dp(60), Ui.dp(30), Ui.dp(30));
        TextView icon = Ui.tv("📉", 42, Ui.muted());
        icon.setGravity(Gravity.CENTER);
        box.addView(icon);
        TextView t = Ui.tv(text, 14, Ui.text2());
        t.setGravity(Gravity.CENTER);
        Ui.addSpaced(box, t, 12);
        return box;
    }

    // ================= 渲染 =================

    private static void render() {
        if (bodyHolder == null) return;
        cancelAnims();

        final JSONObject data = Store.stockData;
        final int risk = J.i(data, "risk");
        final int rc = riskColor(risk);
        final boolean emptyAcc = J.d(data, "value") <= 0.01 || J.d(data, "loan") <= 0.01;
        final String liqDropText = emptyAcc ? "--" : String.format(Locale.US, "%.2f%%", J.d(data, "liqDropPct"));

        // 顶部横幅
        bannerHolder.removeAllViews();
        if (risk >= 1) {
            bannerHolder.setPadding(Ui.dp(14), Ui.dp(10), Ui.dp(14), 0);
            String msg = risk >= 2
                    ? "【极度危险】距离强制平仓仅剩最后 0.1% 的跌幅！系统随时可能自动卖出您的全部持仓，请立即追加保证金！"
                    : "【风险预警】维持担保比例已低于 100.5%，股价稍作下跌即触发强平，请及时追加保证金或减仓。";
            TextView b = Ui.tv("⚠ " + msg, 12, Color.WHITE, true);
            b.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(10), Ui.dp(10));
            b.setBackground(Ui.round(risk >= 2 ? Ui.red() : Ui.orange(), 11));
            bannerHolder.addView(b, Ui.match());
            if (risk >= 2) {
                bannerAnim = ObjectAnimator.ofFloat(b, "alpha", 0.85f, 0.3f);
                bannerAnim.setDuration(700);
                bannerAnim.setRepeatMode(ObjectAnimator.REVERSE);
                bannerAnim.setRepeatCount(ObjectAnimator.INFINITE);
                bannerAnim.start();
            }
        } else {
            bannerHolder.setPadding(0, 0, 0, 0);
        }

        // 屏幕边缘红色警示光晕
        if (glow != null) {
            if (risk >= 2) {
                glow.setVisibility(View.VISIBLE);
                glowAnim = ObjectAnimator.ofFloat(glow, "alpha", 0.35f, 0.9f);
                glowAnim.setDuration(700);
                glowAnim.setRepeatMode(ObjectAnimator.REVERSE);
                glowAnim.setRepeatCount(ObjectAnimator.INFINITE);
                glowAnim.start();
            } else {
                glow.setVisibility(View.GONE);
                glow.setAlpha(0f);
            }
        }

        bodyHolder.removeAllViews();

        List<JSONObject> list = stocks();
        String sel = Store.stockSelected;
        boolean found = false;
        for (JSONObject s : list) if (J.s(s, "id").equals(sel)) { found = true; break; }
        if (!found) {
            sel = list.isEmpty() ? "" : J.s(list.get(0), "id");
            Store.stockSelected = sel;
        }
        JSONObject cur = new JSONObject();
        for (JSONObject s : list) if (J.s(s, "id").equals(sel)) { cur = s; break; }

        // ---------- K 线卡 ----------
        LinearLayout kc = Ui.card(16);
        kc.setLayoutParams(Ui.match());
        double price = J.d(cur, "price");
        double change = J.d(cur, "change");
        LinearLayout kh = Ui.row();
        kh.setGravity(Gravity.CENTER_VERTICAL);
        kh.addView(Ui.tv(J.plain(J.s(cur, "name")), 17, Ui.text(), true), Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        kh.addView(Ui.tv(Ui.money(price), 17, change >= 0 ? Ui.red() : Ui.green(), true));
        kc.addView(kh);
        gap(kc, Ui.small(J.s(cur, "regimeText") + " · 每 " + J.i(data, "tickSeconds") + " 秒报价"), 6);
        JSONArray hist = J.arr(cur, "history");
        double[] vals = new double[hist.length()];
        for (int i = 0; i < hist.length(); i++) vals[i] = hist.optDouble(i, 0);
        KLineView kl = new KLineView(act, vals);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(130));
        klp.topMargin = Ui.dp(8);
        kc.addView(kl, klp);
        bodyHolder.addView(kc);

        // ---------- 我的账户 ----------
        LinearLayout hc = Ui.card(16);
        hc.setLayoutParams(Ui.match());
        if (risk >= 1) hc.setBackground(Ui.roundStroke(Ui.card(), 22, rc, 1.5f));
        gap(bodyHolder, hc, 12);
        LinearLayout hh = Ui.row();
        hh.setGravity(Gravity.CENTER_VERTICAL);
        hh.addView(Ui.tv("我的账户", 15, Ui.text(), true), Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (risk >= 1) {
            TextView rbadge = Ui.tv(risk >= 2 ? "极度危险" : "预警中", 11, Color.WHITE, true);
            rbadge.setPadding(Ui.dp(8), Ui.dp(3), Ui.dp(8), Ui.dp(3));
            rbadge.setBackground(Ui.round(rc, 8));
            hh.addView(rbadge);
        }
        hc.addView(hh);
        gap(hc, Ui.divider(), 8);

        hc.addView(row("余额", Ui.money(J.d(data, "balance")), Ui.text()));
        hc.addView(row("本金", Ui.money(J.d(data, "margin")), Ui.text()));
        hc.addView(row("借款", Ui.money(J.d(data, "loan")), Ui.text()));
        hc.addView(row("总市值", Ui.money(J.d(data, "value")), risk >= 1 ? rc : Ui.text()));
        String ratioText = emptyAcc ? "--" : String.format(Locale.US, "%.2f%%", J.d(data, "ratio"));
        hc.addView(row("维持担保比例", ratioText, emptyAcc ? Ui.text2() : rc));
        String liqValueText = emptyAcc ? "--" : Ui.money(J.d(data, "liqValue"));
        hc.addView(row("爆仓触发市值", liqValueText, risk >= 2 ? Ui.red() : Ui.text()));
        hc.addView(row("距爆仓还需下跌", liqDropText, risk >= 2 ? Ui.red() : Ui.text()));
        double pnl = J.d(data, "pnl");
        hc.addView(row("浮动盈亏", J.s(data, "pnlText"), pnl >= 0 ? Ui.red() : Ui.green()));
        hc.addView(row("杠杆", J.i(data, "leverage") + " 倍", Ui.text()));

        // ---------- 行情列表 ----------
        LinearLayout lc = Ui.card(14);
        lc.setLayoutParams(Ui.match());
        gap(bodyHolder, lc, 12);
        for (int i = 0; i < list.size(); i++) {
            final JSONObject s = list.get(i);
            final String sid = J.s(s, "id");
            boolean isSel = sid.equals(sel);
            double sp = J.d(s, "price");
            double sc = J.d(s, "change");
            int scol = sc >= 0 ? Ui.red() : Ui.green();
            int nsh = J.i(s, "shares");

            LinearLayout r = Ui.row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(Ui.dp(4), Ui.dp(8), Ui.dp(4), Ui.dp(8));
            if (isSel) r.setBackground(Ui.round(Ui.chip(), 10));
            r.addView(Ui.tv(J.plain(J.s(s, "name")), 15, isSel ? Ui.accent() : Ui.text(), isSel), Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout right = Ui.col();
            right.setGravity(Gravity.END);
            LinearLayout line1 = Ui.row();
            line1.setGravity(Gravity.CENTER_VERTICAL);
            line1.addView(Ui.tv(Ui.money(sp), 15, scol, true));
            TextView pct = Ui.tv(String.format(Locale.US, "%+.1f%%", sc * 100), 12, scol);
            pct.setGravity(Gravity.RIGHT);
            pct.setLayoutParams(Ui.lp(Ui.dp(62), ViewGroup.LayoutParams.WRAP_CONTENT));
            line1.addView(pct);
            right.addView(line1, Ui.wrap());
            if (nsh > 0) {
                LinearLayout line2 = Ui.row();
                line2.setGravity(Gravity.END);
                TextView sh = Ui.tv(nsh + " 股", 12, Ui.text2());
                LinearLayout.LayoutParams shlp = Ui.wrap();
                shlp.rightMargin = Ui.dp(8);
                line2.addView(sh, shlp);
                line2.addView(Ui.tv("爆仓 " + Ui.money(J.d(s, "liqPrice")), 11, Ui.red()));
                right.addView(line2, Ui.wrap());
            }
            r.addView(right, Ui.wrap());
            r.setOnClickListener(v -> {
                if (busy) return;
                Store.stockSelected = sid;
                render();
            });
            lc.addView(r);
            if (i < list.size() - 1) lc.addView(Ui.divider());
        }
        if (list.isEmpty()) gap(lc, Ui.small("现在没有可交易的标的"), 6);

        // ---------- 操作 ----------
        final int lev = J.i(data, "leverage");
        final boolean canAddMargin = !emptyAcc;
        LinearLayout ac = Ui.card(16);
        ac.setLayoutParams(Ui.match());
        gap(bodyHolder, ac, 12);

        ac.addView(Ui.seg(new String[]{"1 股", "10 股"}, shares == 1 ? 0 : 1, i -> {
            shares = i == 0 ? 1 : 10;
            render();
        }));

        LinearLayout tr = Ui.row();
        Button buy = Ui.btn("买入", risk >= 1 ? Ui.chip() : Ui.accent(), risk >= 1 ? Ui.muted() : Color.WHITE);
        buy.setEnabled(!(risk >= 1) && !busy);
        buy.setOnClickListener(v -> trade(true));
        Button sell = Ui.btn("卖出", Ui.chip(), Ui.text());
        sell.setEnabled(!busy);
        sell.setOnClickListener(v -> trade(false));
        tr.addView(buy, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams sellLp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sellLp.leftMargin = Ui.dp(10);
        tr.addView(sell, sellLp);
        gap(ac, tr, 10);

        if (risk >= 1) {
            String warn = risk >= 2
                    ? "⚠ 极度危险：买入已锁定，只能卖出或追加保证金，随时可能被强制平仓。"
                    : "⚠ 风险预警：买入已锁定，只能卖出或追加保证金。";
            gap(ac, Ui.tv(warn, 11, rc, true), 8);
        }

        LinearLayout ar1 = Ui.row();
        Button levBtn = Ui.btn("调杠杆 (" + lev + " 倍)", Ui.chip(), busy ? Ui.muted() : Ui.text());
        levBtn.setEnabled(!busy);
        levBtn.setOnClickListener(v -> leverage());
        Button closeBtn = Ui.btn("全部平仓", Ui.chip(), busy ? Ui.muted() : Ui.text());
        closeBtn.setEnabled(!busy);
        closeBtn.setOnClickListener(v -> closeAll());
        ar1.addView(levBtn, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams cblp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cblp.leftMargin = Ui.dp(10);
        ar1.addView(closeBtn, cblp);
        gap(ac, ar1, 10);

        Button marginBtn = Ui.btn("追加保证金 5 万", Ui.chip(), (canAddMargin && !busy) ? Ui.text() : Ui.muted());
        marginBtn.setEnabled(canAddMargin && !busy);
        marginBtn.setOnClickListener(v -> margin());
        gap(ac, marginBtn, 10);

        gap(ac, Ui.tv("买入仅扣「市值÷100」的本金，其余99%为系统借款。100倍杠杆下，标的每跌1%，您的本金将亏损100%。", 11, Ui.text2()), 8);
        gap(ac, Ui.tv("当「总市值 ÷ 借款」低于100.2%时，系统将强制平仓。追加保证金将直接增加您的本金，绝不用作偿还借款，以降低杠杆率。", 11, Ui.text2()), 6);

        // ---------- 底部实时行情条 ----------
        tickerHolder.removeAllViews();
        tickerHolder.addView(Ui.divider());
        HorizontalScrollView hs = new HorizontalScrollView(act);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout tr2 = Ui.row();
        tr2.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
        for (JSONObject s : list) {
            double sp = J.d(s, "price");
            double sc = J.d(s, "change");
            int scol = sc >= 0 ? Ui.red() : Ui.green();
            LinearLayout item = Ui.row();
            item.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams ilp = Ui.wrap();
            ilp.rightMargin = Ui.dp(16);
            item.setLayoutParams(ilp);
            item.addView(Ui.tv(J.plain(J.s(s, "name")), 12, Ui.text2()));
            TextView pv = Ui.tv(Ui.money(sp), 12, scol, true);
            LinearLayout.LayoutParams plp = Ui.wrap();
            plp.leftMargin = Ui.dp(5);
            item.addView(pv, plp);
            TextView cv = Ui.tv(String.format(Locale.US, "%+.1f%%", sc * 100), 11, scol);
            LinearLayout.LayoutParams clp = Ui.wrap();
            clp.leftMargin = Ui.dp(5);
            item.addView(cv, clp);
            tr2.addView(item);
        }
        hs.addView(tr2);
        tickerHolder.addView(hs, Ui.match());

        checkRisk();
    }

    private static LinearLayout row(String label, String value, int valueColor) {
        LinearLayout r = Ui.row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Ui.dp(7), 0, Ui.dp(7));
        r.addView(Ui.tv(label, 13, Ui.text2()), Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(Ui.tv(value == null ? "" : value, 13, valueColor, true));
        return r;
    }

    // ================= 风险提醒 =================

    private static void checkRisk() {
        if (act == null || act.isFinishing()) return;
        int risk = J.i(Store.stockData, "risk");
        if (risk < 2) return;
        if (inputOpen || riskDialogShowing) return;
        long now = System.currentTimeMillis();
        if (lastDanger == 0L) lastDanger = now - 30001L;
        if (now - lastDanger <= 30000L) return;
        lastDanger = now;
        final boolean emptyAcc = J.d(Store.stockData, "value") <= 0.01 || J.d(Store.stockData, "loan") <= 0.01;
        String liqDropText = emptyAcc ? "--" : String.format(Locale.US, "%.2f%%", J.d(Store.stockData, "liqDropPct"));
        String msg = "维持担保比例 " + String.format(Locale.US, "%.2f%%", J.d(Store.stockData, "ratio"))
                + "，距离强制平仓仅剩 " + liqDropText + " 的跌幅！\n\n"
                + "系统随时可能自动卖出您的全部持仓，请立即追加保证金。";
        riskDialogShowing = true;
        AlertDialog d = builder().setTitle("【极度危险】").setMessage(msg)
                .setPositiveButton("我知道了", null).create();
        d.setOnDismissListener(dd -> riskDialogShowing = false);
        d.show();
    }

    // ================= 交易操作 =================

    private static void trade(final boolean buying) {
        if (busy) return;
        List<JSONObject> list = stocks();
        JSONObject cur = currentStock();
        String id = J.s(cur, "id");
        if (list.isEmpty() || id.isEmpty()) return;
        if (buying && J.i(Store.stockData, "risk") >= 1) {
            Store.toast("已进入风险预警区（维持担保比例 ≤ 100.5%），只能卖出或追加保证金");
            return;
        }
        busy = true;
        render();
        Store.stockAction(J.obj("action", buying ? "buy" : "sell", "id", id, "shares", shares), (r, err) -> {
            busy = false;
            haptic(err == null);
            Store.toast(err != null ? err : (buying ? "买入成功" : "卖出成功"));
            render();
        });
    }

    private static void leverage() {
        if (busy) return;
        final EditText ed = Ui.edit("杠杆倍数", String.valueOf(J.i(Store.stockData, "leverage")));
        ed.setInputType(InputType.TYPE_CLASS_NUMBER);
        LinearLayout box = Ui.col();
        box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), Ui.dp(4));
        box.addView(ed, Ui.match());
        inputOpen = true;
        AlertDialog d = builder().setTitle("设置杠杆").setMessage("1 ~ 100 倍").setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", (dd, w) -> {
                    String raw = ed.getText().toString().trim();
                    int v;
                    try { v = Integer.parseInt(raw); } catch (Exception e) { v = 10; }
                    final int lev = Math.max(1, Math.min(100, v));
                    busy = true;
                    render();
                    Store.stockAction(J.obj("action", "leverage", "leverage", lev), (r, err) -> {
                        busy = false;
                        haptic(err == null);
                        Store.toast(err != null ? err : "杠杆已设为 " + lev + " 倍");
                        render();
                    });
                }).create();
        d.setOnDismissListener(dd -> inputOpen = false);
        d.show();
    }

    private static void closeAll() {
        if (busy) return;
        String id = J.s(currentStock(), "id");
        JSONObject body = J.obj("action", "closeall");
        if (!id.isEmpty()) body = J.obj("action", "closeall", "id", id);
        busy = true;
        render();
        Store.stockAction(body, (r, err) -> {
            busy = false;
            haptic(err == null);
            Store.toast(err != null ? err : "已全部平仓");
            render();
        });
    }

    private static void margin() {
        if (busy) return;
        boolean emptyAcc = J.d(Store.stockData, "value") <= 0.01 || J.d(Store.stockData, "loan") <= 0.01;
        if (emptyAcc) { Store.toast("空仓不用追加保证金，直接买入就行"); return; }
        busy = true;
        render();
        Store.stockAction(J.obj("action", "margin", "amount", 50000), (r, err) -> {
            busy = false;
            haptic(err == null);
            Store.toast(err != null ? err : "已追加 5 万：全额进本金、借款不变，杠杆降下来了");
            render();
        });
    }

    // ================= 自绘原生 View =================

    /** 极简 K 线：每根蜡烛 = 一根竖线 + 实体，与 iOS KLine 一致。 */
    static class KLineView extends View {
        private final double[] values;
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pathPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        KLineView(Context c, double[] vals) {
            super(c);
            values = vals == null ? new double[0] : vals;
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(Ui.dp(1));
            linePaint.setColor(Color.argb(64, 128, 128, 128));
            pathPaint.setStyle(Paint.Style.STROKE);
            pathPaint.setStrokeWidth(Ui.dp(1.6f));
            int t = Ui.text();
            pathPaint.setColor(Color.argb(190, Color.red(t), Color.green(t), Color.blue(t)));
            pathPaint.setStrokeJoin(Paint.Join.ROUND);
            pathPaint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (values.length == 0) return;
            float w = getWidth(), h = getHeight();
            double lo = values[0], hi = values[0];
            for (double v : values) { if (v < lo) lo = v; if (v > hi) hi = v; }
            double span = Math.max(hi - lo, 0.01);
            float cw = w / values.length;
            float[] xs = new float[values.length];
            float[] ys = new float[values.length];
            for (int i = 0; i < values.length; i++) {
                xs[i] = cw * (i + 0.5f);
                ys[i] = (float) (h * (1.0 - (values[i] - lo) / span));
                canvas.drawLine(xs[i], ys[i], xs[i], h, linePaint);
            }
            if (values.length > 1) {
                Path p = new Path();
                p.moveTo(xs[0], ys[0]);
                for (int i = 1; i < values.length; i++) p.lineTo(xs[i], ys[i]);
                canvas.drawPath(p, pathPaint);
            } else {
                canvas.drawCircle(xs[0], ys[0], Ui.dp(2), pathPaint);
            }
        }
    }

    /** 红色高危屏幕边缘光晕（随风险闪烁动画呼吸）。 */
    static class GlowView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        GlowView(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float r = Ui.dp(26);
            float inset1 = Ui.dp(3);
            p.setStrokeWidth(Ui.dp(12));
            p.setColor(Color.argb(70, 229, 72, 77));
            canvas.drawRoundRect(inset1, inset1, w - inset1, h - inset1, r, r, p);
            float inset2 = Ui.dp(1.5f);
            p.setStrokeWidth(Ui.dp(3));
            p.setColor(Ui.red());
            canvas.drawRoundRect(inset2, inset2, w - inset2, h - inset2, r, r, p);
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) { return false; }
    }
}
