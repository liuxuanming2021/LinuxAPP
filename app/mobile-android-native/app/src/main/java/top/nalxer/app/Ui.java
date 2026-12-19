package top.nalxer.app;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 设计令牌与原生控件工厂：全部使用 Android framework 控件，无 WebView。 */
public final class Ui {
    private Ui() {}

    public static Context ctx;
    public static boolean dark = true;
    public static int accentIndex = 0;
    public static final String[] ACCENT_NAMES = {"天蓝", "淡粉", "淡绿", "古董白", "黑", "灰"};
    private static final int[] ACCENT_COLORS = {0xFF2E8BFF, 0xFFE75A8D, 0xFF2FAE74, 0xFFB9A07A, 0xFF22262E, 0xFF8A919E};

    public static int accent() { return ACCENT_COLORS[Math.max(0, Math.min(accentIndex, ACCENT_COLORS.length - 1))]; }
    public static int accentSoft() { return Color.argb(33, Color.red(accent()), Color.green(accent()), Color.blue(accent())); }
    public static int bg() { return dark ? 0xFF0F1216 : 0xFFF3F5F9; }
    public static int card() { return dark ? 0xFF171B21 : 0xFFFFFFFF; }
    public static int cardLine() { return dark ? Color.argb(20, 255, 255, 255) : Color.argb(15, 0, 0, 0); }
    public static int chip() { return dark ? Color.argb(20, 255, 255, 255) : Color.argb(13, 0, 0, 0); }
    public static int text() { return dark ? 0xFFEEF1F6 : 0xFF14161A; }
    public static int text2() { return dark ? 0xFFC3CAD6 : 0xFF4A5060; }
    public static int muted() { return dark ? 0xFF8B93A1 : 0xFF8A919E; }
    public static int green() { return dark ? 0xFF3DD68C : 0xFF2FAE74; }
    public static int red() { return 0xFFE5484D; }
    public static int orange() { return 0xFFF5A524; }
    public static int yellow() { return 0xFFF5C542; }

    /** 把当前明暗主题同步到整个窗口：内容底色、状态栏、导航栏和系统栏图标都要跟着切换。 */
    public static void applyWindow(Activity a) {
        if (a == null) return;
        try {
            Window w = a.getWindow();
            int bg = bg();
            w.setBackgroundDrawable(new ColorDrawable(bg));
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(bg);
            w.setNavigationBarColor(bg);
            View decor = w.getDecorView();
            int flags = decor.getSystemUiVisibility();
            if (Build.VERSION.SDK_INT >= 23) {
                if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
            decor.setBackgroundColor(bg);
            if (a instanceof MainActivity) {
                View content = ((MainActivity) a).findViewById(android.R.id.content);
                if (content != null) content.setBackgroundColor(bg);
            }
        } catch (Throwable ignore) {}
    }

    public static int dp(float v) { return Math.round(v * ctx.getResources().getDisplayMetrics().density); }
    public static float sp(float v) { return v * ctx.getResources().getDisplayMetrics().scaledDensity; }

    public static GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    public static GradientDrawable roundStroke(int fill, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable g = round(fill, radiusDp);
        g.setStroke(Math.max(1, dp(strokeDp)), strokeColor);
        return g;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    public static LinearLayout.LayoutParams lp(int w, int h, float weight) { return new LinearLayout.LayoutParams(w, h, weight); }
    public static LinearLayout.LayoutParams wrap() { return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); }
    public static LinearLayout.LayoutParams match() { return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); }
    public static LinearLayout.LayoutParams matchH(int h) { return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h); }

    public static LinearLayout.LayoutParams margins(LinearLayout.LayoutParams p, float l, float t, float r, float b) {
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    public static LinearLayout col() {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    public static LinearLayout row() {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    public static FrameLayout frame() { return new FrameLayout(ctx); }

    public static TextView tv(String text, float sizeSp, int color, boolean bold) {
        TextView t = new TextView(ctx);
        t.setText(text == null ? "" : text);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(dp(2), 1f);
        return t;
    }
    public static TextView tv(String text, float sizeSp, int color) { return tv(text, sizeSp, color, false); }
    public static TextView tv(String text, float sizeSp, int color, boolean bold, int gravity) {
        TextView t = tv(text, sizeSp, color, bold);
        t.setGravity(gravity);
        return t;
    }
    public static TextView title(String text, float sizeSp) { return tv(text, sizeSp, text(), true); }
    public static TextView small(String text) { return tv(text, 12, muted()); }

    public static Button btn(String text, int bg, int fg) {
        Button b = new Button(ctx);
        b.setText(text == null ? "" : text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(fg);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding(dp(14), dp(9), dp(14), dp(9));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setBackground(round(bg, 12));
        b.setStateListAnimator(null);
        b.setGravity(Gravity.CENTER);
        return b;
    }
    public static Button accentBtn(String text) { return btn(text, accent(), Color.WHITE); }
    public static Button ghostBtn(String text) { return btn(text, chip(), text()); }
    public static TextView action(String text, int color) {
        TextView t = tv(text, 14, color, true);
        t.setPadding(dp(8), dp(8), dp(8), dp(8));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    public static EditText edit(String hint, String value) { return edit(hint, value, false, false); }
    public static EditText editMulti(String hint, String value) { return edit(hint, value, false, true); }
    public static EditText edit(String hint, String value, boolean password, boolean multi) {
        EditText e = new EditText(ctx);
        e.setHint(hint == null ? "" : hint);
        e.setText(value == null ? "" : value);
        e.setTextSize(15);
        e.setTextColor(text());
        e.setHintTextColor(muted());
        e.setBackground(round(dark ? 0x14FFFFFF : 0x0D000000, 12));
        e.setPadding(dp(12), dp(11), dp(12), dp(11));
        e.setSingleLine(!multi);
        if (multi) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            e.setGravity(Gravity.TOP | Gravity.START);
            e.setMinLines(4);
        } else if (password) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            e.setTypeface(Typeface.MONOSPACE);
        } else {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        }
        return e;
    }
    public static EditText numEdit(String hint, String value) {
        EditText e = edit(hint, value);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        return e;
    }

    public static TextView label(String text) { return tv(text, 13, muted()); }

    /** 一张圆角卡片（竖向容器），自带内边距。 */
    public static LinearLayout card(float padDp) {
        LinearLayout l = col();
        l.setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp));
        l.setBackground(roundStroke(card(), 22, cardLine(), 1));
        return l;
    }

    public static void add(LinearLayout parent, View child) {
        if (child == null) return;
        LinearLayout.LayoutParams p = child.getLayoutParams() instanceof LinearLayout.LayoutParams
                ? (LinearLayout.LayoutParams) child.getLayoutParams()
                : (parent.getOrientation() == LinearLayout.HORIZONTAL ? wrap() : match());
        parent.addView(child, p);
    }
    public static void add(LinearLayout parent, View child, LinearLayout.LayoutParams p) { parent.addView(child, p); }
    public static void addSpaced(LinearLayout parent, View child, float topDp) {
        LinearLayout.LayoutParams p = child.getLayoutParams() instanceof LinearLayout.LayoutParams
                ? (LinearLayout.LayoutParams) child.getLayoutParams()
                : (parent.getOrientation() == LinearLayout.HORIZONTAL ? wrap() : match());
        p.topMargin = dp(topDp);
        parent.addView(child, p);
    }
    public static View spacer(int hDp) { View v = new View(ctx); v.setLayoutParams(matchH(dp(hDp))); return v; }
    public static View hSpacer() { View v = new View(ctx); v.setLayoutParams(lp(0, 1, 1)); return v; }
    public static View divider() { View v = new View(ctx); v.setBackgroundColor(cardLine()); v.setLayoutParams(matchH(1)); return v; }

    /**
     * 支持在首次布局时直接恢复到指定位置的 ScrollView。
     * 刷新数据需要重建视图时，新视图在第一次 layout 里就滚到原来的位置，而不是先画一帧顶部再跳回去。
     */
    public static class KeepScrollView extends ScrollView {
        public int pendingY = -1;
        public KeepScrollView(Context c) { super(c); }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (pendingY >= 0) {
                int y = pendingY;
                pendingY = -1;
                int maxY = getChildCount() > 0 ? Math.max(0, getChildAt(0).getHeight() - (getHeight() - getPaddingTop() - getPaddingBottom())) : 0;
                scrollTo(0, Math.min(y, maxY));
            }
        }
    }

    public static ScrollView scroll(View content, float padDp) {
        ScrollView s = new KeepScrollView(ctx);
        s.setFillViewport(true);
        s.setClipToPadding(false);
        s.setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp));
        s.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return s;
    }

    public static LinearLayout infoRow(String label, String value) { return infoRow(label, value, text()); }
    public static LinearLayout infoRow(String label, String value, int valueColor) {
        LinearLayout r = row();
        r.setPadding(0, dp(10), 0, dp(10));
        TextView k = tv(label, 14, text2());
        TextView v = tv(value, 14, valueColor, true);
        v.setGravity(Gravity.RIGHT);
        v.setMaxLines(4);
        LinearLayout.LayoutParams vp = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        vp.leftMargin = dp(12);
        r.addView(k, wrap());
        r.addView(v, vp);
        return r;
    }

    public static TextView badge(String text, int color) {
        TextView t = tv(text, 11, color, true);
        t.setPadding(dp(8), dp(3), dp(8), dp(3));
        t.setBackground(round(Color.argb(30, Color.red(color), Color.green(color), Color.blue(color)), 999));
        return t;
    }

    public static ProgressBar progress(float pct) {
        ProgressBar p = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
        p.setMax(1000);
        p.setProgress(Math.max(0, Math.min(1000, Math.round(pct * 1000))));
        p.setProgressTintList(ColorStateList.valueOf(accent()));
        p.setProgressBackgroundTintList(ColorStateList.valueOf(chip()));
        p.setLayoutParams(matchH(dp(6)));
        return p;
    }

    /** 分段选择控件（纯原生 Button 组合）。 */
    public static class Seg extends LinearLayout {
        private final String[] items;
        private final TextView[] views;
        private int selected;
        public interface OnChange { void run(int index); }
        public Seg(String[] items, int selected, OnChange cb) {
            super(ctx);
            this.items = items;
            this.selected = selected;
            setOrientation(HORIZONTAL);
            setBackground(round(chip(), 10));
            setPadding(dp(3), dp(3), dp(3), dp(3));
            views = new TextView[items.length];
            for (int i = 0; i < items.length; i++) {
                final int idx = i;
                TextView t = tv(items[i], 12.5f, text(), true, Gravity.CENTER);
                t.setPadding(dp(4), dp(7), dp(4), dp(7));
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                t.setOnClickListener(v -> {
                    if (this.selected == idx) return;
                    this.selected = idx;
                    refresh();
                    if (cb != null) cb.run(idx);
                });
                views[i] = t;
                addView(t, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            }
            refresh();
        }
        public int getSelected() { return selected; }
        private void refresh() {
            for (int i = 0; i < views.length; i++) {
                if (i == selected) {
                    views[i].setBackground(round(accent(), 8));
                    views[i].setTextColor(Color.WHITE);
                } else {
                    views[i].setBackgroundColor(Color.TRANSPARENT);
                    views[i].setTextColor(muted());
                }
            }
        }
    }

    public static Seg seg(String[] items, int selected, Seg.OnChange cb) { return new Seg(items, selected, cb); }

    /** 简单圆形头像：按名字取色 + 首字母（原生绘制）。 */
    public static class Avatar extends View {
        private final String name;
        private final float radius;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] palette = {0xFF4C6FFF, 0xFFE75A8D, 0xFF2FAE74, 0xFFB07A3C, 0xFF8A56E8, 0xFF2E9BB5, 0xFFD2552E, 0xFF7A8699};
        public Avatar(String name, float radiusDp) { super(ctx); this.name = name == null ? "" : name; this.radius = dp(radiusDp); }
        @Override protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.makeMeasureSpec(dp(36), MeasureSpec.EXACTLY);
            int h = MeasureSpec.makeMeasureSpec(dp(36), MeasureSpec.EXACTLY);
            super.onMeasure(w, h);
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth(), h = getHeight();
            int color = palette[Math.abs(name.hashCode()) % palette.length];
            paint.setColor(color);
            c.drawRoundRect(new RectF(0, 0, w, h), radius, radius, paint);
            textPaint.setColor(Color.WHITE);
            textPaint.setFakeBoldText(true);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(w * 0.44f);
            String ch = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            c.drawText(ch, w / 2f, h / 2f - (fm.ascent + fm.descent) / 2f, textPaint);
        }
    }
    public static Avatar avatar(String name) { return new Avatar(name, 10); }

    private static final DecimalFormat MONEY = new DecimalFormat("#,##0.##");
    private static final DecimalFormat ONE = new DecimalFormat("0.#");

    public static String shortNum(double value) {
        double v = Math.abs(value);
        if (v >= 1000000000d) return unit(value / 1000000000d) + "B";
        if (v >= 1000000d) return unit(value / 1000000d) + "M";
        if (v >= 1000d) return unit(value / 1000d) + "k";
        if (value == Math.rint(value)) return String.valueOf((long) value);
        return String.format(Locale.US, "%.2f", value);
    }
    private static String unit(double x) {
        double one = Math.round(x * 10d) / 10d;
        if (one == Math.rint(one)) return String.valueOf((long) one);
        return String.format(Locale.US, "%.1f", one);
    }
    public static String money(double value) { return MONEY.format(value); }
    public static String time(long ms) { if (ms <= 0) return ""; return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(ms)); }
    public static String day(long ms) { if (ms <= 0) return ""; return new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(new Date(ms)); }
    public static String round1(double v) {
        double r = Math.round(v * 10d) / 10d;
        if (r <= 0) r = 0.1;
        return String.format(Locale.US, "%.1f", r);
    }
    public static String secText(double sec) {
        if (sec <= 0) return "0.1 天";
        // 服务端 auto_left / double_left 的单位是秒：先按 86400 秒/天换算，再保留一位小数
        double days = Math.round(sec / 8640d) / 10d;
        return ONE.format(Math.max(0.1, days)) + " 天";
    }
    public static String hours(double h) {
        if (h <= 0) return "0 小时";
        if (h < 1) return ((int) (h * 60)) + " 分钟";
        if (h < 24) return String.format(Locale.US, "%.1f 小时", h);
        return String.format(Locale.US, "%.1f 天", h / 24);
    }
    public static String web(String s) { try { return java.net.URLEncoder.encode(s == null ? "" : s, "UTF-8"); } catch (Exception e) { return ""; } }

    public static String roleLabel(String role) {
        if (role == null) return "玩家";
        switch (role.toLowerCase(Locale.ROOT)) {
            case "owner": case "su": return "服主";
            case "coowner": case "co-owner": return "副服主";
            case "mayor": return "市长";
            case "admin": return "管理员";
            case "moderator": return "协管";
            case "player": return "玩家";
            default: return role.isEmpty() ? "玩家" : role;
        }
    }

    public static String penaltyTitle(String t) {
        if (t == null) return "";
        if (t.startsWith("banworld:")) {
            String g = t.substring("banworld:".length());
            String n;
            switch (g) {
                case "survival": n = "粘液世界"; break;
                case "mcworld": n = "纯净世界"; break;
                case "hub": n = "主城（hub）"; break;
                case "lost_xland": n = "LostXland"; break;
                default: n = g;
            }
            return "禁止进入" + n;
        }
        switch (t) {
            case "banmsg": return "禁言";
            case "banmove": return "禁止移动";
            case "banblock": return "禁止交互";
            case "all": return "全部限制";
            case "ban": return "封禁";
            default: return t;
        }
    }
}
