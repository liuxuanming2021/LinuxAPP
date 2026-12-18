package top.nalxer.app;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

/** 单 Activity 原生界面：登录 / 5 个底部页签 / 管理页 / 股市页。 */
public class MainActivity extends Activity {
    public static final String APP_VERSION = Api.APP_VERSION;
    private static MainActivity inst;
    public static MainActivity get() { return inst; }

    public int tab = 0;
    public boolean adminOpen = false, stockOpen = false;
    public Runnable liveUpdater = null;
    public ScrollView currentScroll = null;
    public boolean dialogOpen = false;

    private FrameLayout root;
    private LinearLayout mainCol, header, contentWrap;
    private LinearLayout bottomBar;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean polling = false;
    private final Runnable pollTask = new Runnable() {
        @Override public void run() {
            Store.tick();
            handler.postDelayed(this, 1500);
        }
    };

    public static final String[] TABS = {"我的", "社交", "商店", "头衔", "更多"};
    public static final String[] TAB_TITLES = {"我的数据", "社交", "线上商店", "头衔", "设置"};

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        inst = this;
        Store.init(this);
        Ui.ctx = this;
        Ui.accentIndex = Store.accentIndex;
        Ui.dark = Store.dark;
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.bg());
        setContentView(root);
        mainCol = Ui.col();
        mainCol.setBackgroundColor(Ui.bg());
        root.addView(mainCol, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Store.onChanged = () -> rebuild(false);
        Store.onSilent = this::onLiveUpdate;
        Store.onAlert = () -> {
            if (!Store.marketAlert.isEmpty()) Dialogs.message(this, "股市提醒", J.plain(Store.marketAlert));
        };
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            try { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7); } catch (Exception ignore) {}
        }
        rebuild(true);
        if (Api.token != null && !Api.token.isEmpty()) Store.restore();
    }

    @Override protected void onResume() {
        super.onResume();
        polling = true;
        handler.removeCallbacks(pollTask);
        handler.postDelayed(pollTask, 1500);
        if (Store.loggedIn) { Store.loadMe(); Store.loadTeam(); Store.loadTitles(); }
    }

    @Override protected void onPause() {
        super.onPause();
        polling = false;
        handler.removeCallbacks(pollTask);
    }

    @Override public void onBackPressed() {
        if (adminOpen) { adminOpen = false; Store.adminLive = false; rebuild(true); return; }
        if (stockOpen) { stockOpen = false; rebuild(true); return; }
        if (tab != 0) { switchTab(0); return; }
        super.onBackPressed();
    }

    public void switchTab(int i) {
        tab = i; adminOpen = false; stockOpen = false; Store.adminLive = false;
        rebuild(true);
        if (i == 0) { Store.loadMe(); Store.loadCheckIn(); Store.loadMyReports(); }
        else if (i == 1) { Store.loadTeam(); Store.loadChat(); }
        else if (i == 2) { Store.loadStock(null); }
        else if (i == 3) { Store.loadTitles(); }
        else if (i == 4) { Store.loadHealth(); Store.loadSpawn(); }
    }

    public void openAdmin() {
        adminOpen = true; stockOpen = false; Store.adminLive = true;
        rebuild(true);
        Store.loadStaff();
    }

    public void openStock() {
        StockScreen.resetOnOpen();
        stockOpen = true; adminOpen = false;
        rebuild(true);
        Store.loadStock(null);
    }

    public void rebuild(boolean resetScroll) {
        if (isFinishing()) return;
        Ui.accentIndex = Store.accentIndex; Ui.dark = Store.dark;
        root.setBackgroundColor(Ui.bg());
        mainCol.removeAllViews();
        liveUpdater = null;
        currentScroll = null;
        if (!Store.loggedIn) {
            View v = Screens.login(this);
            mainCol.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return;
        }
        // 顶栏
        header = Ui.row();
        header.setBackgroundColor(Ui.bg());
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(12), Ui.dp(8));
        if (adminOpen) {
            TextView back = Ui.action("‹ 返回", Ui.accent());
            back.setOnClickListener(v -> { adminOpen = false; Store.adminLive = false; rebuild(true); });
            Ui.add(header, back);
            Ui.add(header, Ui.tv("管理", 20, Ui.text(), true));
        } else if (stockOpen) {
            TextView back = Ui.action("‹ 返回", Ui.accent());
            back.setOnClickListener(v -> { stockOpen = false; rebuild(true); });
            Ui.add(header, back);
            Ui.add(header, Ui.tv("股市", 20, Ui.text(), true));
        } else {
            Ui.add(header, Ui.tv(TAB_TITLES[tab], 22, Ui.text(), true));
        }
        Ui.add(header, Ui.hSpacer());
        TextView refresh = Ui.action("刷新", Ui.accent());
        refresh.setOnClickListener(v -> refreshNow());
        Ui.add(header, refresh);
        mainCol.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        contentWrap = Ui.col();
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        mainCol.addView(contentWrap, cp);

        View screen;
        if (stockOpen) {
            screen = StockScreen.build(this);
        } else if (adminOpen) {
            screen = AdminScreens.build(this);
        } else {
            switch (tab) {
                case 0: screen = Screens.me(this); break;
                case 1: screen = Screens.chat(this); break;
                case 2: screen = Screens.shop(this); break;
                case 3: screen = Screens.titles(this); break;
                default: screen = Screens.more(this); break;
            }
        }
        contentWrap.addView(screen, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (!adminOpen && !stockOpen) {
            bottomBar = Ui.row();
            bottomBar.setBackgroundColor(Ui.card());
            bottomBar.setPadding(0, Ui.dp(4), 0, Ui.dp(6));
            for (int i = 0; i < TABS.length; i++) {
                final int idx = i;
                boolean sel = i == tab;
                LinearLayout cell = Ui.col();
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(0, Ui.dp(7), 0, Ui.dp(5));
                cell.setBackground(Ui.round(sel ? Ui.accentSoft() : 0x00000000, 14));
                TextView t = Ui.tv(TABS[i], 11, sel ? Ui.accent() : Ui.muted(), sel);
                t.setGravity(Gravity.CENTER);
                cell.addView(t);
                cell.setOnClickListener(v -> switchTab(idx));
                bottomBar.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            mainCol.addView(bottomBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    public void refreshNow() {
        if (adminOpen) {
            if ("staff".equals(Store.adminTab)) Store.loadStaff();
            else if ("report".equals(Store.adminTab)) Store.loadAdminReports();
            else if ("penalty".equals(Store.adminTab)) Store.loadPenalties();
            else if ("fake".equals(Store.adminTab)) Store.loadFakes();
            else if ("linux".equals(Store.adminTab)) Store.loadLinux();
            Store.loadSpawn();
            Store.toast("已刷新");
        } else if (stockOpen) {
            Store.loadStock(() -> Store.toast("已刷新"));
        } else {
            switch (tab) {
                case 0: Store.loadMe(); Store.loadCheckIn(); Store.loadMyReports(); Store.toast("已刷新"); break;
                case 1: Store.loadChat(); Store.loadTeam(); Store.loadOnline(); break;
                case 2: Store.loadStock(null); break;
                case 3: Store.loadTitles(); break;
                default: Store.loadHealth(); Store.loadSpawn(); Store.toast("已刷新"); break;
            }
        }
    }

    public void onLiveUpdate() {
        if (isFinishing() || dialogOpen) return;
        if (liveUpdater != null) { liveUpdater.run(); return; }
        if (adminOpen || stockOpen) return;
        View f = getCurrentFocus();
        if (f instanceof EditText) return;
        if (!polling) return;
        // 只做安静重建，不打断输入
        rebuild(false);
    }

    // ---------- 提示 ----------
    public void showToast(String text) {
        if (text == null || text.trim().isEmpty() || isFinishing()) return;
        Toast.makeText(this, text.trim(), Toast.LENGTH_SHORT).show();
    }

    public void askNotifyPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            try { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7); } catch (Exception ignore) {}
        }
    }

    public void onNewChatMessage(JSONObject m) {
        if (isFinishing()) return;
        String ch = J.s(m, "channel", "world");
        boolean isTeamMsg = "team".equals(ch);
        if ("team".equals(Store.channel) != isTeamMsg) return; // 不在当前频道
        boolean inChat = tab == 1 && !adminOpen && !stockOpen && Screens.chatSub < 2;
        if (inChat) return;
        String who = J.s(m, "name"), text = J.s(m, "text");
        if (Store.notifyInApp) showToast(who + "：" + text);
        try {
            if (Store.notifyInApp) {
                Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null && v.hasVibrator()) {
                    if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(90, VibrationEffect.DEFAULT_AMPLITUDE));
                    else v.vibrate(90);
                }
            }
            if (Store.notifyOut) notifyOut(who, text);
        } catch (Exception ignore) {}
    }

    private void notifyOut(String title, String text) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        String chId = "linuxapp_chat";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(chId, "聊天消息", NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(ch);
        }
        Intent it = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, chId) : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle(title).setContentText(text)
                .setAutoCancel(true).setContentIntent(pi);
        nm.notify((int) (System.currentTimeMillis() % 100000), b.build());
    }
}
