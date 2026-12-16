package cn.campus.helper;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.net.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.*;
import java.util.concurrent.*;

public final class GuardService extends Service {
    private ScheduledExecutorService worker;
    private PowerManager.WakeLock wake;
    private volatile boolean ending=false;
    private DormWifi dorm;
    private final AuthFlow flow=new AuthFlow(()->Thread.sleep(2500),()->ending||!Store.prefs(this).getBoolean("enabled",false)||Thread.currentThread().isInterrupted(),this::report);
    private ConnectivityManager connectivity;
    private ConnectivityManager.NetworkCallback networkCallback;
    private final AtomicBoolean eventQueued=new AtomicBoolean();
    private final AtomicBoolean associationQueued=new AtomicBoolean();
    private BroadcastReceiver wifiEvents;
    private long lastAuthentication=-60000;
    private String lastAuthNetwork="";
    static final String[] SUFFIX={"","@unicom","@cmcc","@telecom"};
    public IBinder onBind(Intent intent) { return null; }
    public void onCreate() {
        super.onCreate();
        dorm=new DormWifi(this);
        NotificationManager manager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel channel=new NotificationChannel("guard","校园网自动守护",NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("显示后台检测状态，可随时停止"); manager.createNotificationChannel(channel);
        PowerManager power=(PowerManager)getSystemService(POWER_SERVICE);
        wake=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"CampusHelper:Guard"); wake.setReferenceCounted(false);
    }
    private Notification notification(String message) {
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,GuardService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,"guard").setSmallIcon(getApplicationInfo().icon).setContentTitle("校园网守护已开启").setContentText(message).setStyle(new Notification.BigTextStyle().bigText(message)).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).addAction(new Notification.Action.Builder(null,"停止守护",stop).build()).build();
    }
    private void report(String message) {
        if(ending) return;
        Store.report(this,message);
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(7,notification(message));
    }
    public int onStartCommand(Intent intent,int flags,int startId) {
        if((intent!=null&&"STOP".equals(intent.getAction()))||!Store.prefs(this).getBoolean("enabled",false)) {
            Store.prefs(this).edit().putBoolean("enabled",false).apply();
            Store.report(this,"守护已停止"); stopSelf(); return START_NOT_STICKY;
        }
        int type=Build.VERSION.SDK_INT>=34?ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE:0;
        if(Build.VERSION.SDK_INT>=29&&DormWifi.permission(this)) type|=ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
        if(Build.VERSION.SDK_INT>=29) startForeground(7,notification("每 60 秒检查一次"),type);
        else startForeground(7,notification("每 60 秒检查一次"));
        if(worker==null) {
            worker=Executors.newSingleThreadScheduledExecutor();
            Store.report(this,"守护已启动，正在检测网络");
            worker.scheduleWithFixedDelay(this::check,0,5,TimeUnit.SECONDS);
            wifiEvents=new BroadcastReceiver(){public void onReceive(Context c,Intent intent){soon();}};
            IntentFilter filter=new IntentFilter();filter.addAction(android.net.wifi.WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);filter.addAction(android.net.wifi.WifiManager.NETWORK_STATE_CHANGED_ACTION);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(wifiEvents,filter,Context.RECEIVER_EXPORTED);else registerReceiver(wifiEvents,filter);
            connectivity=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
            if(Build.VERSION.SDK_INT>=31)networkCallback=new ConnectivityManager.NetworkCallback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO){
                public void onAvailable(Network n){soon();}
                public void onLost(Network n){WifiIdentity.lost(n);soon();}
                public void onLinkPropertiesChanged(Network n,LinkProperties p){soon();}
                public void onCapabilitiesChanged(Network n,NetworkCapabilities caps){WifiIdentity.capture(n,caps);soon();}
            };
            else networkCallback=new ConnectivityManager.NetworkCallback(){
                public void onAvailable(Network n){soon();}
                public void onLost(Network n){WifiIdentity.lost(n);soon();}
                public void onLinkPropertiesChanged(Network n,LinkProperties p){soon();}
                public void onCapabilitiesChanged(Network n,NetworkCapabilities caps){WifiIdentity.capture(n,caps);soon();}
            };
            connectivity.registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(),networkCallback);
        }
        return START_STICKY;
    }
    private void soon(){
        if(ending||worker==null||!eventQueued.compareAndSet(false,true))return;
        try{worker.schedule(()->{eventQueued.set(false);check(true);},TimingPolicy.EVENT_DEBOUNCE,TimeUnit.MILLISECONDS);}catch(RejectedExecutionException e){eventQueued.set(false);}
    }
    private void check() {
        check(false);
    }
    private void check(boolean networkChanged) {
        if(ending) return;
        boolean awake=Store.prefs(this).getBoolean("awake",true);
        // Renew a bounded lock; stopping or process death releases it.
        if(awake) wake.acquire(10*60*1000L); else wake.acquire(90000L);
        try {
            String dormStatus=dorm.beforeCampus();
            if(dorm.connecting()&&associationQueued.compareAndSet(false,true)){
                try{worker.schedule(()->{associationQueued.set(false);check(true);},TimingPolicy.ASSOCIATION_POLL,TimeUnit.MILLISECONDS);}catch(RejectedExecutionException e){associationQueued.set(false);}
            }
            if(dormStatus!=null) { report(dormStatus);return; }
            String ssid=dorm.current();
            android.net.wifi.WifiInfo info=WifiIdentity.info(this);
            String identity=ssid+"/"+(info==null?0:info.getIpAddress());
            if(!TimingPolicy.authenticationDue(identity,lastAuthNetwork,SystemClock.elapsedRealtime(),lastAuthentication))return;
            lastAuthentication=SystemClock.elapsedRealtime();
            lastAuthNetwork=identity;
            Portal portal=new Portal(new WifiTransport(this,ssid));
            String user=Store.prefs(this).getString("user",""); String password;
            try { password=Store.password(this); } catch(Exception e) { report("无法解密密码，请打开应用重新保存账号密码"); return; }
            if(user.isEmpty()||password.isEmpty()) { report("请先打开应用填写账号和密码"); return; }
            int carrier=Store.prefs(this).getInt("carrier",0);
            report(flow.check(ssid,DormWifi.campus(this),DormWifi.dorm(this),portal,user,password,SUFFIX[Math.max(0,Math.min(3,carrier))],SystemClock.elapsedRealtime()));
        } catch(InterruptedException e) { Thread.currentThread().interrupt(); }
        catch(java.io.IOException e) { report("认证服务器暂时不可达，请检查校园 Wi-Fi；稍后自动重试"); }
        catch(Exception e) {
            // Protocol errors are deliberately sanitized by Portal; transport URLs are never logged.
            String message=e.getMessage();
            if(e instanceof java.security.GeneralSecurityException) message="本地密码保护异常，请重新保存密码";
            if(message==null||!(message.startsWith("登录失败：")||message.startsWith("学校")||message.startsWith("请连接校园 Wi-Fi")||message.startsWith("当前 Wi-Fi")||message.startsWith("未取得有效")||message.startsWith("校园网 IP")||message.startsWith("无法确认在线状态")||message.equals("认证接口返回格式已变化"))) message="检测未完成，稍后自动重试";
            report(message);
        } finally { if(!awake&&wake.isHeld()) wake.release(); }
    }
    public void onDestroy() {
        ending=true;
        if(wifiEvents!=null)try{unregisterReceiver(wifiEvents);}catch(Exception ignored){}
        if(connectivity!=null&&networkCallback!=null)try{connectivity.unregisterNetworkCallback(networkCallback);}catch(Exception ignored){}
        WifiIdentity.clear();
        if(worker!=null) worker.shutdownNow();
        if(wake!=null&&wake.isHeld()) wake.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
