package cn.campus.helper;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private Devices devices;
    private volatile boolean cancelJoin;
    void stopForDevice(){
        cancelJoin=true;pendingStart=false;afterWifiPermission=null;
        Store.prefs(this).edit().putBoolean("enabled",false).commit();
        stopService(new Intent(this,GuardService.class));
        Store.report(this,"准备下线本机，自动守护已停止");
        refresh();
    }
    private ScrollView historyViewport;
    private Button historyToggle;
    private boolean historyExpanded = false;
    private Runnable afterWifiPermission;
    private TextView status, history, updated;
    private Button toggleGuard, check, connectCampusBtn, connectDormBtn;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private boolean pendingStart = false;

    public void onCreate(Bundle saved) {
        super.onCreate(saved);

        LinearLayout[] holder = new LinearLayout[1];
        ScrollView scroll = Ui.page(this, holder);
        LinearLayout outer = holder[0];
        setContentView(scroll);
        Ui.applyLightSystemBars(this);

        // 顶部紧凑栏：标题 + 设置页面入口
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleWrap = new LinearLayout(this);
        titleWrap.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, "校园网助手", 22, Ui.textPrimary(this));
        title.setTypeface(null, Typeface.BOLD);
        titleWrap.addView(title);
        
        header.addView(titleWrap, new LinearLayout.LayoutParams(0, -2, 1f));

        Button settingsBtn = new Button(this);
        settingsBtn.setText("设置");
        settingsBtn.setTextSize(14);
        Ui.styleButton(this, settingsBtn, Ui.cardBg(this), Ui.textPrimary(this), 10);
        header.addView(settingsBtn, new LinearLayout.LayoutParams(-2, Ui.dp(this, 36)));
        settingsBtn.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(-1, -2);
        headerLp.bottomMargin = Ui.dp(this, 10);
        outer.addView(header, headerLp);

        // 1. 当前状态与控制（含直连选网）
        LinearLayout stateCard = Ui.card(this, outer);
        status = Ui.text(this, "尚未检测", 17, Ui.primary(this));
        status.setTypeface(null, Typeface.BOLD);
        status.setPadding(0, 0, 0, Ui.dp(this, 4));
        stateCard.addView(status);
        updated = Ui.text(this, "守护已停止", 12, Ui.textMuted(this));
        stateCard.addView(updated);
        status.setMaxLines(2);status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        status.setTextSize(15);

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionRowLp = new LinearLayout.LayoutParams(-1, -2);
        actionRowLp.topMargin = Ui.dp(this, 10);
        stateCard.addView(actionRow, actionRowLp);

        toggleGuard = new Button(this);
        toggleGuard.setTextSize(15);
        LinearLayout.LayoutParams toggleLp = new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1.4f);
        toggleLp.rightMargin = Ui.dp(this, 8);
        actionRow.addView(toggleGuard, toggleLp);
        toggleGuard.setOnClickListener(v -> {
            if (Store.prefs(this).getBoolean("enabled", false)) {
                Store.prefs(this).edit().putBoolean("enabled", false).apply();
                stopService(new Intent(this, GuardService.class));
                Store.report(this, "守护已停止");
                refresh();
            } else {
                start();
            }
        });

        check = new Button(this);
        check.setText("立即检测");
        check.setTextSize(15);
        Ui.styleButton(this, check, Ui.secondaryBg(this), Ui.secondaryText(this), 12);
        actionRow.addView(check, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1f));
        check.setOnClickListener(v -> checkOnly());

        

        LinearLayout switchRow = new LinearLayout(this);
        switchRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams switchLp=new LinearLayout.LayoutParams(-1,-2);
        switchLp.topMargin=Ui.dp(this,6);stateCard.addView(switchRow,switchLp);

        connectCampusBtn = new Button(this);
        connectCampusBtn.setTextSize(13);
        Ui.styleButton(this, connectCampusBtn, Ui.surfaceVariant(this), Ui.textPrimary(this), 10);
        LinearLayout.LayoutParams ccLp = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1f);
        ccLp.rightMargin = Ui.dp(this, 8);
        switchRow.addView(connectCampusBtn, ccLp);
        connectCampusBtn.setOnClickListener(v -> connectTargetNetwork(false));

        connectDormBtn = new Button(this);
        connectDormBtn.setTextSize(13);
        Ui.styleButton(this, connectDormBtn, Ui.surfaceVariant(this), Ui.textPrimary(this), 10);
        switchRow.addView(connectDormBtn, new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1f));
        connectDormBtn.setOnClickListener(v -> connectTargetNetwork(true));

        devices=new Devices(this,outer);
        Reminders.init(this);
        // 2. 最近记录
        LinearLayout logs = Ui.card(this, outer);
        Ui.sectionTitle(this, logs, "最近记录");
        historyToggle = Ui.button(this, "展开最近记录", logs, false);
        historyViewport = new ScrollView(this);
        historyViewport.setFillViewport(true);
        historyViewport.setNestedScrollingEnabled(true);
        historyViewport.setBackground(Ui.shape(this, Ui.surfaceVariant(this), 10));
        LinearLayout.LayoutParams historyLayout = new LinearLayout.LayoutParams(-1, Ui.dp(this, 220));
        historyLayout.topMargin = Ui.dp(this, 10);
        logs.addView(historyViewport, historyLayout);
        history = Ui.text(this, "检测记录会显示在这里", 12, Ui.textMuted(this));
        history.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        history.setTextIsSelectable(true);
        historyViewport.addView(history, new ScrollView.LayoutParams(-1, -2));
        historyViewport.setOnTouchListener((view, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) view.getParent().requestDisallowInterceptTouchEvent(true);
            else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) view.getParent().requestDisallowInterceptTouchEvent(false);
            return false;
        });
        historyToggle.setOnClickListener(v -> setHistoryExpanded(!historyExpanded));
        setHistoryExpanded(saved != null && saved.getBoolean("history_expanded", false));

        LinearLayout logActions = new LinearLayout(this);
        logActions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams logActionsLp = new LinearLayout.LayoutParams(-1, -2);
        logActionsLp.topMargin = Ui.dp(this, 10);
        logs.addView(logActions, logActionsLp);

        Button copyLogs = new Button(this);
        copyLogs.setText("复制诊断记录");
        copyLogs.setTextSize(14);
        Ui.styleButton(this, copyLogs, Ui.secondaryBg(this), Ui.secondaryText(this), 10);
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1f);
        copyLp.rightMargin = Ui.dp(this, 8);
        logActions.addView(copyLogs, copyLp);
        copyLogs.setOnClickListener(v -> {
            String diagnostic = "校园网助手1.15 / Android " + Build.VERSION.RELEASE + " / " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + Store.prefs(this).getString("wifi_status", "") + "\n"
                + Store.prefs(this).getString("wifi_suggestions", "") + "\n"
                + Store.prefs(this).getString("history", "");
            ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("校园网连接诊断", diagnostic));
            Toast.makeText(this, "已复制连接记录，不包含保存的账号密码", Toast.LENGTH_LONG).show();
        });

        Button clearLogs = new Button(this);
        clearLogs.setText("清空记录");
        clearLogs.setTextSize(14);
        Ui.styleButton(this, clearLogs, Ui.surfaceVariant(this), Ui.textMuted(this), 10);
        logActions.addView(clearLogs, new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1f));
        clearLogs.setOnClickListener(v -> { Store.prefs(this).edit().putString("history", "").apply(); refresh(); });

        TextView foot = Ui.text(this, "校园网助手 v1.15 · 适配 10.10.102.50 校园网", 12, Ui.textMuted(this));
        foot.setGravity(Gravity.CENTER);
        outer.addView(foot);

        if ("DORM_CONNECT".equals(getIntent().getAction())) {
            handler.post(() -> new AlertDialog.Builder(this)
                .setTitle("连接宿舍网络")
                .setMessage("请选择 " + Store.prefs(this).getString("dorm_ssid", "") + "，并开启自动连接。")
                .setPositiveButton("打开 Wi-Fi 设置", (d, w) -> startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)))
                .setNegativeButton("取消", null).show());
        }
    }

    private void promptGoSettings(String message) {
        new AlertDialog.Builder(this)
            .setMessage(message)
            .setPositiveButton("去设置", (d, w) -> startActivity(new Intent(this, SettingsActivity.class)))
            .setNegativeButton("取消", null)
            .show();
    }

    private void connectTargetNetwork(boolean dorm) {
        String target = dorm ? Store.prefs(this).getString("dorm_ssid", "").trim() : DormWifi.campus(this).trim();
        if (target.isEmpty()) {
            promptGoSettings(dorm ? "尚未配置宿舍 Wi-Fi，请先在“设置”中填写宿舍 Wi-Fi 名称和密码。" : "尚未配置校园 Wi-Fi，请先在“设置”中填写校园 Wi-Fi 名称。");
            return;
        }
        withWifiPermission(() -> {
            cancelJoin=false;connectCampusBtn.setEnabled(false);
            connectDormBtn.setEnabled(false);
            (dorm ? connectDormBtn : connectCampusBtn).setText("连接验证中…");
            Toast.makeText(this, "正在连接 " + target + " 并进行校园网验证…", Toast.LENGTH_SHORT).show();
            reader.execute(() -> {
                String result;
                try {
                    DormWifi dw = new DormWifi(this);
                    if (!dw.isConnectedWithIp(target)) {
                        String req = dw.connectNow(target);
                        Store.report(this, req);
                        if (!req.startsWith("已请求连接")) {
                            result = req;
                            finishConnect(result);
                            return;
                        }
                        for (int i = 0; i < 15 && !isDestroyed(); i++) {
                            Thread.sleep(1500);
                            if (dw.isConnectedWithIp(target)) break;
                        }
                        if (!dw.isConnectedWithIp(target)) {
                            result = "等待连接 " + target + " 获取 IP 超时，请检查 Wi-Fi 密码或在系统设置中确认连接";
                            finishConnect(result);
                            return;
                        }
                    }
                    Store.report(this, "已连接 " + target + "，正在进行校园网登录验证…");
                    result = authenticateConnectedNetwork(target);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    result = "连接已取消";
                }
                finishConnect(result);
            });
        });
    }

    private String authenticateConnectedNetwork(String ssid) {
        String u = Store.prefs(this).getString("user", "").trim();
        String pass;
        try { pass = Store.password(this); }
        catch (Exception e) { return "已连接 " + ssid + "，但无法解密校园网密码，请在设置中重新保存"; }
        if (u.isEmpty() || pass.isEmpty()) {
            return "已连接 " + ssid + "，但尚未填写校园网账号和密码，请前往“设置”填写";
        }
        int c = Store.prefs(this).getInt("carrier", 0);
        String suffix = GuardService.SUFFIX[Math.max(0, Math.min(3, c))];
        AuthFlow flow = new AuthFlow(
            () -> Thread.sleep(2500),
            () -> cancelJoin || isDestroyed() || Thread.currentThread().isInterrupted(),
            msg -> Store.report(this, msg)
        );
        try {
            Portal portal = new Portal(new WifiTransport(this, ssid));
            return flow.check(ssid, DormWifi.campus(this), DormWifi.dorm(this), portal, u, pass, suffix, SystemClock.elapsedRealtime());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "认证已取消";
        } catch (java.io.IOException e) {
            return "已连接 " + ssid + "，但认证服务器暂时不可达，请稍后重试";
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg != null && (msg.startsWith("登录失败：") || msg.startsWith("学校") || msg.startsWith("请连接校园 Wi-Fi") || msg.startsWith("当前 Wi-Fi") || msg.startsWith("未取得有效") || msg.startsWith("校园网 IP") || msg.startsWith("无法确认在线状态") || msg.equals("认证接口返回格式已变化"))) {
                return msg;
            }
            return "已连接 " + ssid + "，但校园网验证未完成，请稍后重试";
        }
    }

    private void finishConnect(String result) {
        Store.report(this, result);
        handler.post(() -> {
            if (!isDestroyed()) {
                connectCampusBtn.setEnabled(true);
                connectDormBtn.setEnabled(true);
                Toast.makeText(this, result, Toast.LENGTH_LONG).show();
                refresh();
            }
        });
    }

    private void setHistoryExpanded(boolean expanded) {
        historyExpanded = expanded;
        historyViewport.setVisibility(expanded ? View.VISIBLE : View.GONE);
        historyToggle.setText(expanded ? "收起最近记录 ▲" : "展开最近记录 ▼");
        historyToggle.setContentDescription(expanded ? "收起最近记录" : "展开最近记录，在固定区域内滚动查看");
    }

    @Override public void onSaveInstanceState(Bundle state) {
        state.putBoolean("history_expanded", historyExpanded);
        super.onSaveInstanceState(state);
    }

    void withWifiPermission(Runnable next) {
        ArrayList<String> missing = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33 && getApplicationInfo().targetSdkVersion >= 33 && checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        }
        if (!missing.isEmpty()) {
            afterWifiPermission = next;
            requestPermissions(missing.toArray(new String[0]), 9);
            return;
        }
        next.run();
        if (!DormWifi.locationEnabled(this)) Toast.makeText(this, "还需打开手机位置开关，才能识别 Wi-Fi", Toast.LENGTH_LONG).show();
    }

    private void afterSaved() {
        withWifiPermission(() -> {
            Store.report(this, DormWifi.register(this));
            launchGuard();
        });
    }

    private void start() {
        String u = Store.prefs(this).getString("user", "").trim();
        String p = "";
        try { p = Store.password(this); } catch (Exception ignored) {}
        if (u.isEmpty() || p.isEmpty()) {
            promptGoSettings("尚未填写校园网账号和密码，请先前往“设置”完成配置。");
            return;
        }
        String campus = DormWifi.campus(this).trim();
        String dorm = Store.prefs(this).getString("dorm_ssid", "").trim();
        if (campus.isEmpty() && dorm.isEmpty()) {
            promptGoSettings("尚未配置校园 Wi-Fi 或宿舍 Wi-Fi，请先在“设置”中至少填写一个。");
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && getApplicationInfo().targetSdkVersion >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pendingStart = true;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
        } else afterSaved();
    }

    private void launchGuard() {
        stopService(new Intent(this, GuardService.class));
        Store.prefs(this).edit().putBoolean("enabled", true).apply();
        try {
            startForegroundService(new Intent(this, GuardService.class));
            Store.report(this, "守护已开启，正在检查校园网…");
        } catch (Exception e) {
            Store.prefs(this).edit().putBoolean("enabled", false).apply();
            Store.report(this, "系统未允许启动后台守护，请重新打开应用后再试");
        }
        refresh();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == 7 && pendingStart) {
            pendingStart = false;
            if (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED) Toast.makeText(this, "建议允许通知，方便查看状态和停止守护", Toast.LENGTH_LONG).show();
            afterSaved();
        }
        if (code == 9 && afterWifiPermission != null) {
            Runnable next = afterWifiPermission;
            afterWifiPermission = null;
            if (DormWifi.permission(this)) next.run();
            else new AlertDialog.Builder(this).setMessage("未授予完整权限，无法识别并连接校园 Wi-Fi。请在应用设置中开启精确位置/附近设备权限。").setPositiveButton("知道了", null).show();
        }
    }

    private void checkOnly() {
        check.setEnabled(false);
        check.setText("检测中…");
        reader.execute(() -> {
            String message;
            try {
                String current = new DormWifi(this).current();
                if (!NetworkPolicy.authenticate(current, DormWifi.campus(this), DormWifi.dorm(this))) message = "当前 Wi-Fi 未连接或不在配置的校园网络中";
                else {
                    Portal portal = new Portal(new WifiTransport(this, current));
                    Map<String, String> ctx = portal.context();
                    message = current + (portal.online(ctx) ? " · 校园网身份已认证 · " : " · 校园网尚未认证 · ") + ctx.get("ip");
                }
            } catch (Exception e) {
                message = "无法确认校园网状态，请检查校园 Wi-Fi 连接";
            }
            Store.report(this, message);
            handler.post(() -> {
                if (!isDestroyed()) {
                    check.setEnabled(true);
                    check.setText("立即检测");
                    refresh();
                }
            });
        });
    }

    private void refresh() {
        if (status == null) return;
        String state=Store.prefs(this).getString("status","尚未检测");
        status.setText(state.replace("校园网身份已认证","已认证").replace("校园网尚未认证","未认证"));
        history.setText(Store.prefs(this).getString("history", "检测记录会显示在这里"));
        
        long stamp = Store.prefs(this).getLong("updated", 0);
        boolean enabled = Store.prefs(this).getBoolean("enabled", false);
        boolean permOk=DormWifi.permission(this)&&DormWifi.locationEnabled(this);
        String warning=Store.prefs(this).getString("user","").trim().isEmpty()?" · 未填账号":permOk?"":" · 检查定位";
        updated.setText((enabled?"守护中":"守护已停")+(stamp>0?" · "+new SimpleDateFormat("HH:mm:ss",Locale.CHINA).format(new Date(stamp)):"")+warning);
        if (enabled) {
            toggleGuard.setText("停止守护");
            Ui.styleButton(this, toggleGuard, Ui.dangerBg(this), Ui.dangerText(this), 12);
        } else {
            toggleGuard.setText("开启自动守护");
            Ui.styleButton(this, toggleGuard, Ui.primary(this), Color.WHITE, 12);
        }
        if (connectCampusBtn.isEnabled()) {
            String campusName = DormWifi.campus(this).trim();
            String dormName = Store.prefs(this).getString("dorm_ssid", "").trim();
            connectCampusBtn.setText(campusName.isEmpty() ? "连接校园网" : "连接 " + campusName);
            connectDormBtn.setText(dormName.isEmpty() ? "连接宿舍网" : "连接 " + dormName);
        }

        
    }

    private final Runnable tick = new Runnable() { public void run() { refresh(); handler.postDelayed(this, 1000); } };
    public void onResume() {
        super.onResume();
        Ui.setRecentTaskHidden(this, Store.prefs(this).getBoolean("hide_from_recents", false));
        handler.post(tick);devices.resume();
    }
    public void onPause() { devices.pause();handler.removeCallbacks(tick); super.onPause(); }
    public void onDestroy() { devices.destroy();handler.removeCallbacksAndMessages(null); reader.shutdownNow(); super.onDestroy(); }
}
