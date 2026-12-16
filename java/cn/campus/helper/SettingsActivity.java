package cn.campus.helper;

import android.Manifest;
import android.app.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;

public final class SettingsActivity extends Activity {
    private boolean updatingRecent = false;
    private boolean accountExpanded = false;
    private boolean wifiExpanded = false;
    private LinearLayout accountBody, wifiBody, campusPwdWrap;
    private Button accountToggle, wifiToggle;
    private TextView accountSummary, wifiSummary;
    private EditText user, password, campusSsid, campusWifiPassword, dormSsid, dormPassword;
    private Spinner carrier, dormSecurity;
    private Switch campusSecured;
    private TextView permSummary;
    private Runnable afterWifiPermission;

    private LinearLayout collapsibleHeader(LinearLayout card, String titleText, Button[] outBtn, TextView[] outSummary) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, titleText, 17, Ui.textPrimary(this));
        title.setTypeface(null, Typeface.BOLD);
        left.addView(title);
        TextView summary = Ui.text(this, "", 12, Ui.textMuted(this));
        summary.setPadding(0, Ui.dp(this, 2), 0, 0);
        left.addView(summary);
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

        Button btn = new Button(this);
        btn.setTextSize(13);
        Ui.styleButton(this, btn, Ui.surfaceVariant(this), Ui.textPrimary(this), 8);
        row.addView(btn, new LinearLayout.LayoutParams(-2, Ui.dp(this, 32)));
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));

        outBtn[0] = btn;
        outSummary[0] = summary;
        return row;
    }

    private LinearLayout inputGroup(LinearLayout parent, String label, boolean secret, EditText[] holder) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        holder[0] = Ui.input(this, wrap, label, secret);
        parent.addView(wrap);
        return wrap;
    }

    public void onCreate(Bundle saved) {
        super.onCreate(saved);

        LinearLayout[] holder = new LinearLayout[1];
        ScrollView scroll = Ui.page(this, holder);
        LinearLayout outer = holder[0];
        setContentView(scroll);
        Ui.applyLightSystemBars(this);

        // 顶部返回栏
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button backBtn = new Button(this);
        backBtn.setText("← 返回");
        backBtn.setTextSize(14);
        Ui.styleButton(this, backBtn, Ui.cardBg(this), Ui.textPrimary(this), 10);
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(-2, Ui.dp(this, 36));
        backLp.rightMargin = Ui.dp(this, 10);
        header.addView(backBtn, backLp);
        backBtn.setOnClickListener(v -> finish());

        TextView title = Ui.text(this, "设置", 20, Ui.textPrimary(this));
        title.setTypeface(null, Typeface.BOLD);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView star=Ui.text(this,"☆ 给个 Star",13,Ui.secondaryText(this));
        star.setBackground(Ui.shape(this,Ui.secondaryBg(this),8));
        star.setPadding(Ui.dp(this,10),Ui.dp(this,7),Ui.dp(this,10),Ui.dp(this,7));
        star.setOnClickListener(v->{
            android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("项目地址","https://github.com/shaojiuli/campus-network-helper"));
            Toast.makeText(this,"项目地址已复制到粘贴板",Toast.LENGTH_SHORT).show();
        });
        header.addView(star);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(-1, -2);
        headerLp.bottomMargin = Ui.dp(this, 12);
        outer.addView(header, headerLp);

        // 1. 网络优先级
        LinearLayout priorityCard = Ui.card(this, outer);
        Ui.sectionTitle(this, priorityCard, "网络优先级");
        Spinner prioritySpinner = Ui.spinner(this, priorityCard, "自动连接优先网络", new String[]{"校园 Wi-Fi 优先", "宿舍 Wi-Fi 优先"}, DormWifi.preferDorm(this) ? 1 : 0);
        prioritySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            boolean init = true;
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (init) { init = false; return; }
                Store.prefs(SettingsActivity.this).edit().putString("preferred_network", pos == 1 ? "dorm" : "campus").commit();
                if (DormWifi.permission(SettingsActivity.this)) {
                    Store.report(SettingsActivity.this, DormWifi.register(SettingsActivity.this));
                }
                Toast.makeText(SettingsActivity.this, pos == 1 ? "已设为宿舍 Wi-Fi 优先" : "已设为校园 Wi-Fi 优先", Toast.LENGTH_SHORT).show();
            }
            public void onNothingSelected(AdapterView<?> p) {}
        });
        priorityCard.addView(Ui.text(this, "两个网络都可见时优先连接所选网络；不可见时自动使用另一已配置网络。", 12, Ui.textMuted(this)));

        // 2. 校园网账号（可折叠，右上角收起/展开）
        LinearLayout accountCard = Ui.card(this, outer);
        Button[] acctBtnH = new Button[1];
        TextView[] acctSumH = new TextView[1];
        LinearLayout accountHeader = collapsibleHeader(accountCard, "校园网账号", acctBtnH, acctSumH);
        accountToggle = acctBtnH[0];
        accountSummary = acctSumH[0];
        accountBody = new LinearLayout(this);
        accountBody.setOrientation(LinearLayout.VERTICAL);
        accountBody.setPadding(0, Ui.dp(this, 10), 0, 0);
        accountCard.addView(accountBody);

        user = Ui.input(this, accountBody, "账号", false);
        password = Ui.input(this, accountBody, "密码", true);
        user.setText(Store.prefs(this).getString("user", ""));
        try { password.setText(Store.password(this)); }
        catch (Exception e) { Store.report(this, "请重新输入密码，本机保存的密码暂时无法读取"); }
        carrier = Ui.spinner(this, accountBody, "运营商（与校园网网页一致）", new String[]{"校园网", "中国联通", "中国移动", "中国电信"}, Store.prefs(this).getInt("carrier", 0));
        accountBody.addView(Ui.text(this, "密码使用手机系统密钥加密，仅保存在本机。", 12, Ui.textMuted(this)));
        Ui.button(this, "保存校园网账号", accountBody, true).setOnClickListener(v -> saveAccount());

        boolean hasAccount = !user.getText().toString().trim().isEmpty();
        accountExpanded = saved != null ? saved.getBoolean("account_expanded", !hasAccount) : !hasAccount;
        updateAccountSection();
        View.OnClickListener toggleAccount = v -> {
            accountExpanded = !accountExpanded;
            updateAccountSection();
        };
        accountHeader.setOnClickListener(toggleAccount);
        accountToggle.setOnClickListener(toggleAccount);

        // 3. Wi-Fi 网络配置（可折叠，右上角收起/展开）
        LinearLayout wifiCard = Ui.card(this, outer);
        Button[] wifiBtnH = new Button[1];
        TextView[] wifiSumH = new TextView[1];
        LinearLayout wifiHeader = collapsibleHeader(wifiCard, "Wi-Fi 网络配置", wifiBtnH, wifiSumH);
        wifiToggle = wifiBtnH[0];
        wifiSummary = wifiSumH[0];
        wifiBody = new LinearLayout(this);
        wifiBody.setOrientation(LinearLayout.VERTICAL);
        wifiBody.setPadding(0, Ui.dp(this, 10), 0, 0);
        wifiCard.addView(wifiBody);

        wifiBody.addView(Ui.text(this, "填写校园 Wi-Fi 或宿舍 Wi-Fi 之一即可保存。", 12, Ui.textMuted(this)));
        campusSsid = Ui.input(this, wifiBody, "校园 Wi-Fi 名称（选填，区分大小写）", false);
        campusSsid.setText(DormWifi.campus(this));

        campusSecured = new Switch(this);
        campusSecured.setText("校园 Wi-Fi 需要连接密码");
        campusSecured.setTextSize(14);
        campusSecured.setTextColor(Ui.textPrimary(this));
        campusSecured.setChecked(Store.prefs(this).getBoolean("campus_secured", false));
        wifiBody.addView(campusSecured, new LinearLayout.LayoutParams(-1, Ui.dp(this, 42)));

        EditText[] campusPwdHolder = new EditText[1];
        campusPwdWrap = inputGroup(wifiBody, "校园 Wi-Fi 连接密码", true, campusPwdHolder);
        campusWifiPassword = campusPwdHolder[0];
        try { campusWifiPassword.setText(Store.secret(this, "campus_wifi_secret")); } catch (Exception ignored) {}
        campusPwdWrap.setVisibility(campusSecured.isChecked() ? View.VISIBLE : View.GONE);
        campusSecured.setOnCheckedChangeListener((v, checked) -> campusPwdWrap.setVisibility(checked ? View.VISIBLE : View.GONE));

        dormSsid = Ui.input(this, wifiBody, "宿舍 Wi-Fi 名称（选填）", false);
        dormSsid.setText(Store.prefs(this).getString("dorm_ssid", ""));
        dormPassword = Ui.input(this, wifiBody, "宿舍 Wi-Fi 密码（与校园网密码分开）", true);
        try { dormPassword.setText(Store.secret(this, "dorm_secret")); } catch (Exception ignored) {}
        dormSecurity = Ui.spinner(this, wifiBody, "宿舍 Wi-Fi 加密方式", new String[]{"WPA2 / WPA2-WPA3 混合（常用）", "仅 WPA3"}, Store.prefs(this).getInt("dorm_security", 0) == 1 ? 1 : 0);
        Ui.button(this, "保存 Wi-Fi 配置", wifiBody, true).setOnClickListener(v -> saveWifiSettings());

        boolean hasWifi = !campusSsid.getText().toString().trim().isEmpty() || !dormSsid.getText().toString().trim().isEmpty();
        wifiExpanded = saved != null ? saved.getBoolean("wifi_expanded", !hasWifi) : !hasWifi;
        updateWifiSection();
        View.OnClickListener toggleWifi = v -> {
            wifiExpanded = !wifiExpanded;
            updateWifiSection();
        };
        wifiHeader.setOnClickListener(toggleWifi);
        wifiToggle.setOnClickListener(toggleWifi);

        // 4. 守护与保活
        LinearLayout guardCard = Ui.card(this, outer);
        Ui.sectionTitle(this, guardCard, "守护与保活");

        Switch awakeSwitch = new Switch(this);
        awakeSwitch.setText("息屏防休眠（WakeLock，更耗电）");
        awakeSwitch.setTextSize(15);
        awakeSwitch.setTextColor(Ui.textPrimary(this));
        awakeSwitch.setChecked(Store.prefs(this).getBoolean("awake", true));
        guardCard.addView(awakeSwitch, new LinearLayout.LayoutParams(-1, Ui.dp(this, 44)));
        TextView awakeHelp = Ui.text(this, "锁屏后保持 CPU 唤醒以准时检测断线；关闭则更省电，但息屏后重连可能被系统延迟。", 12, Ui.textMuted(this));
        awakeHelp.setPadding(0, 0, 0, Ui.dp(this, 10));
        guardCard.addView(awakeHelp);
        awakeSwitch.setOnCheckedChangeListener((v, checked) -> Store.prefs(this).edit().putBoolean("awake", checked).apply());

        Switch hideSwitch = new Switch(this);
        hideSwitch.setText("从最近任务列表隐藏");
        hideSwitch.setTextSize(15);
        hideSwitch.setTextColor(Ui.textPrimary(this));
        hideSwitch.setChecked(Store.prefs(this).getBoolean("hide_from_recents", false));
        guardCard.addView(hideSwitch, new LinearLayout.LayoutParams(-1, Ui.dp(this, 44)));
        guardCard.addView(Ui.text(this, "仅隐藏任务卡片，桌面图标和状态栏通知仍保留。", 12, Ui.textMuted(this)));
        hideSwitch.setOnCheckedChangeListener((v, hidden) -> {
            if (updatingRecent) return;
            boolean previous = Store.prefs(this).getBoolean("hide_from_recents", false);
            if (Ui.setRecentTaskHidden(this, hidden) && Store.prefs(this).edit().putBoolean("hide_from_recents", hidden).commit()) {
                Toast.makeText(this, hidden ? "已从最近任务列表隐藏" : "已恢复在最近任务列表显示", Toast.LENGTH_SHORT).show();
            } else {
                Ui.setRecentTaskHidden(this, previous);
                updatingRecent = true;
                hideSwitch.setChecked(previous);
                updatingRecent = false;
                Toast.makeText(this, "系统暂未应用设置，请重新打开应用后再试", Toast.LENGTH_LONG).show();
            }
        });

        // 5. 系统权限与跳转
        LinearLayout sysCard = Ui.card(this, outer);
        Ui.sectionTitle(this, sysCard, "系统权限与后台设置");
        permSummary = Ui.text(this, "", 13, Ui.textMuted(this));
        permSummary.setPadding(0, 0, 0, Ui.dp(this, 4));
        sysCard.addView(permSummary);

        Ui.button(this, "打开系统 Wi-Fi 设置", sysCard, false).setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        Ui.button(this, "将配置的 Wi-Fi 保存到系统", sysCard, false).setOnClickListener(v -> { if (saveDormOnly()) withWifiPermission(this::saveNetworkToSystem); });
        Ui.button(this, "打开手机位置服务开关", sysCard, false).setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
        Ui.button(this, "打开后台电池优化设置", sysCard, false).setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
            catch (Exception e) { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))); }
        });
        Ui.button(this, "查看后台保活建议（iQOO / OriginOS 等）", sysCard, false).setOnClickListener(v ->
            new AlertDialog.Builder(this)
                .setTitle("后台保活建议")
                .setMessage("为避免锁屏后被系统清理或无法读取 Wi-Fi：\n• 权限中允许“精确位置”、“附近设备”和“通知”\n• 保持系统“位置服务”与 Wi-Fi 开启\n• 电池管理设为“不受限制”或允许后台高耗电\n• 允许自启动并在最近任务中锁定本应用\n\n注：普通应用在 Android 14+ 上无法强制切换已连接的 Wi-Fi；本工具也不能解除学校设备数限制。")
                .setPositiveButton("打开应用设置", (d2, w2) -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))))
                .setNegativeButton("知道了", null)
                .show()
        );

        // 6. 数据管理
        LinearLayout devicesCard=Ui.card(this,outer);
        Ui.sectionTitle(this,devicesCard,"在线设备");
        Switch renew=new Switch(this);
        renew.setText("会话失效时自动登录");
        renew.setChecked(Store.prefs(this).getBoolean(DevicePortal.AUTO,true));
        renew.setOnCheckedChangeListener((button,on)->Store.prefs(this).edit().putBoolean(DevicePortal.AUTO,on).apply());
        devicesCard.addView(renew);
        devicesCard.addView(Ui.text(this,"自助站使用 HTTP 明文传输。仅在可信校园或宿舍网络使用。",12,Ui.textMuted(this)));
        Reminders.settings(this,outer);
        LinearLayout dangerCard = Ui.card(this, outer);
        Ui.sectionTitle(this, dangerCard, "数据管理");
        Ui.button(this, "清除所有已保存的账号与密码", dangerCard, Ui.dangerBg(this), Ui.dangerText(this)).setOnClickListener(v ->
            new AlertDialog.Builder(this)
                .setTitle("清除本机设置？")
                .setMessage("将停止守护并清除账号、密码、Wi-Fi 配置和记录。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清除", (d, w) -> {
                    stopService(new Intent(this, GuardService.class));
                    DormWifi.unregister(this);
                    Store.prefs(this).edit().clear().putBoolean(Reminders.key(Reminders.OFF),false).putBoolean(Reminders.key(Reminders.SLOT),false).commit();
                    Reminders.schedule(this);
                    android.webkit.CookieManager.getInstance().removeAllCookies(null);
                    android.webkit.WebStorage.getInstance().deleteAllData();
                    Toast.makeText(this, "已清除本机所有配置", Toast.LENGTH_SHORT).show();
                    finish();
                }).show()
        );
    }

    private void updateAccountSection() {
        accountBody.setVisibility(accountExpanded ? View.VISIBLE : View.GONE);
        String u = user.getText().toString().trim();
        accountSummary.setVisibility(accountExpanded ? View.GONE : View.VISIBLE);
        accountSummary.setText(u.isEmpty() ? "未填写" : "已保存：" + u);
        accountToggle.setText(accountExpanded ? "收起 ▲" : "展开 ▼");
    }

    private void updateWifiSection() {
        wifiBody.setVisibility(wifiExpanded ? View.VISIBLE : View.GONE);
        String c = campusSsid.getText().toString().trim();
        String d = dormSsid.getText().toString().trim();
        wifiSummary.setVisibility(wifiExpanded ? View.GONE : View.VISIBLE);
        wifiSummary.setText((!c.isEmpty() ? c : "未填校园网") + " / " + (!d.isEmpty() ? d : "未填宿舍网"));
        wifiToggle.setText(wifiExpanded ? "收起 ▲" : "展开 ▼");
    }

    private void saveAccount() {
        String u = user.getText().toString().trim();
        String p = password.getText().toString();
        if (u.isEmpty() || p.isEmpty()) {
            Toast.makeText(this, "请完整填写校园网账号和密码", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean awake = Store.prefs(this).getBoolean("awake", true);
        try {
            boolean changed=!u.equals(Store.prefs(this).getString("user",""));
            Store.save(this, u, p, carrier.getSelectedItemPosition(), awake);
            android.content.SharedPreferences.Editor uss=Store.prefs(this).edit().remove(DevicePortal.PAUSED).remove(DevicePortal.LAST);
            if(changed){
                uss.remove("uss_seen").remove("uss_expired");
                android.webkit.CookieManager.getInstance().removeAllCookies(null);
            }
            uss.apply();
            Toast.makeText(this, "校园网账号已保存", Toast.LENGTH_SHORT).show();
            updateAccountSection();
            if (Store.prefs(this).getBoolean("enabled", false)) {
                stopService(new Intent(this, GuardService.class));
                startForegroundService(new Intent(this, GuardService.class));
            }
        } catch (Exception e) {
            new AlertDialog.Builder(this).setMessage("无法加密保存账号设置，请重试或检查手机系统密钥存储。").setPositiveButton("知道了", null).show();
        }
    }

    private boolean saveDormOnly() {
        String campus = campusSsid.getText().toString().trim();
        String dorm = dormSsid.getText().toString().trim();
        String dormKey = dormPassword.getText().toString();
        String validation = SetupValidation.validateAny(campus, campusSecured.isChecked(), campusWifiPassword.getText().toString(), dorm, dormKey);
        if (!validation.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("检查 Wi-Fi 连接设置").setMessage(validation).setPositiveButton("知道了", null).show();
            return false;
        }
        boolean hasDorm = !dorm.isEmpty();
        if (hasDorm && Build.VERSION.SDK_INT < 29 && dormSecurity.getSelectedItemPosition() == 1) {
            Toast.makeText(this, "Android 8/9 不支持此 WPA3 连接方式", Toast.LENGTH_LONG).show();
            return false;
        }
        try {
            Store.saveCampusWifi(this, campus, campusWifiPassword.getText().toString(), campusSecured.isChecked());
            Store.saveDorm(this, dorm, dormKey, dormSecurity.getSelectedItemPosition(), hasDorm);
        } catch (Exception e) {
            Toast.makeText(this, "无法加密保存网络设置", Toast.LENGTH_LONG).show();
            return false;
        }
        return true;
    }

    private void saveWifiSettings() {
        if (!saveDormOnly()) return;
        withWifiPermission(() -> {
            Store.report(this, DormWifi.register(this));
            updateWifiSection();
            Toast.makeText(this, "Wi-Fi 配置已保存", Toast.LENGTH_SHORT).show();
            if (Store.prefs(this).getBoolean("enabled", false)) {
                stopService(new Intent(this, GuardService.class));
                startForegroundService(new Intent(this, GuardService.class));
            }
        });
    }

    private void withWifiPermission(Runnable next) {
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

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == 9 && afterWifiPermission != null) {
            Runnable next = afterWifiPermission;
            afterWifiPermission = null;
            if (DormWifi.permission(this)) next.run();
            else new AlertDialog.Builder(this).setMessage("未授予完整权限，无法识别并连接校园 Wi-Fi。请在应用设置中开启精确位置/附近设备权限。").setPositiveButton("知道了", null).show();
        }
    }

    private void saveNetworkToSystem() {
        if (Build.VERSION.SDK_INT < 30) {
            startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
            return;
        }
        try {
            ArrayList<android.net.wifi.WifiNetworkSuggestion> networks = DormWifi.suggestions(this);
            startActivityForResult(new Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, networks), 11);
        } catch (Exception e) {
            Toast.makeText(this, "请在系统 Wi-Fi 设置中保存并连接网络", Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onSaveInstanceState(Bundle state) {
        state.putBoolean("account_expanded", accountExpanded);
        state.putBoolean("wifi_expanded", wifiExpanded);
        super.onSaveInstanceState(state);
    }

    public void onResume() {
        super.onResume();
        Ui.setRecentTaskHidden(this, Store.prefs(this).getBoolean("hide_from_recents", false));
        boolean permOk = DormWifi.permission(this);
        boolean locOk = DormWifi.locationEnabled(this);
        permSummary.setText("位置权限：" + (permOk ? "已允许" : "未授予") + " · 位置开关：" + (locOk ? "已开启" : "未开启"));
        permSummary.setTextColor(permOk && locOk ? Ui.successText(this) : Ui.warningText(this));
    }
}
