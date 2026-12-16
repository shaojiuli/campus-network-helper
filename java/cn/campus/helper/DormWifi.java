package cn.campus.helper;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.wifi.*;
import android.os.*;
import java.util.*;

final class DormWifi {
    private final Context context;private final WifiManager wifi;
    private long lastScan=-120000,lastNotice=-600000;
    private final Map<String,Long> firstSeen=new HashMap<>();
    private final JoinAttempt attempt=new JoinAttempt();
    private final Map<String,String> observed=new HashMap<>();
    private final Map<String,Integer> ownedNetworks=new HashMap<>();
    private boolean direct(){return context.getApplicationInfo().targetSdkVersion<=28;}
    DormWifi(Context c){context=c;wifi=(WifiManager)c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);}
    static boolean permission(Context c){return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED&&(Build.VERSION.SDK_INT<33||c.getApplicationInfo().targetSdkVersion<33||c.checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES)==PackageManager.PERMISSION_GRANTED);}
    static boolean locationEnabled(Context c){LocationManager m=(LocationManager)c.getSystemService(Context.LOCATION_SERVICE);return Build.VERSION.SDK_INT>=28?m.isLocationEnabled():m.isProviderEnabled(LocationManager.GPS_PROVIDER)||m.isProviderEnabled(LocationManager.NETWORK_PROVIDER);}
    static String campus(Context c){return Store.prefs(c).getString("campus_ssid","TUST");}
    static String dorm(Context c){return Store.prefs(c).getString("dorm_ssid",NetworkPolicy.DEFAULT_DORM);}
    static boolean preferDorm(Context c){return Store.prefs(c).getString("preferred_network",Store.prefs(c).getBoolean("dorm_enabled",false)?"dorm":"campus").equals("dorm");}
    String current(){if(!permission(context)||!locationEnabled(context)||wifi==null)return "";try{return WifiIdentity.ssid(context,WifiIdentity.info(context));}catch(SecurityException e){return "";}}
    String snapshot(){
        WifiInfo i=WifiIdentity.info(context);
        return "当前="+(current().isEmpty()?"未识别":current())+"，连接阶段="+(i==null?"无":i.getSupplicantState())+"，已取得IP="+(i!=null&&i.getIpAddress()!=0);
    }
    boolean connecting(){return !attempt.target.isEmpty();}
    static WifiNetworkSuggestion suggestion(Context c)throws Exception{return suggestion(c,true);}
    static WifiNetworkSuggestion suggestion(Context c,boolean dorm)throws Exception{
        WifiNetworkSuggestion.Builder b=new WifiNetworkSuggestion.Builder().setSsid(dorm?dorm(c):campus(c)).setPriority(dorm==preferDorm(c)?100:10).setIsAppInteractionRequired(true);
        if(dorm){String pass=Store.secret(c,"dorm_secret");if(!NetworkPolicy.validPassword(pass))throw new Exception("请填写宿舍 Wi-Fi 连接密码");if(Store.prefs(c).getInt("dorm_security",0)==1)b.setWpa3Passphrase(pass);else b.setWpa2Passphrase(pass);}
        else if(Store.prefs(c).getBoolean("campus_secured",false))b.setWpa2Passphrase(Store.secret(c,"campus_wifi_secret"));
        if(Build.VERSION.SDK_INT>=30)b.setIsInitialAutojoinEnabled(true);return b.build();
    }
    static ArrayList<WifiNetworkSuggestion> suggestions(Context c)throws Exception{
        ArrayList<WifiNetworkSuggestion> list=new ArrayList<>();list.add(suggestion(c,false));if(Store.prefs(c).getBoolean("dorm_enabled",false))list.add(suggestion(c,true));return list;
    }
    static String register(Context c){
        String message;
        if(c.getApplicationInfo().targetSdkVersion<=28)message="自动连接已启用；优先："+(preferDorm(c)?dorm(c):campus(c))+"，优先网络不可见时使用已配置的另一网络";
        else try{
            WifiManager m=(WifiManager)c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);List<WifiNetworkSuggestion> list=suggestions(c);
            boolean same=Build.VERSION.SDK_INT>=30&&m.getNetworkSuggestions().size()==list.size()&&m.getNetworkSuggestions().containsAll(list);
            int result=WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS;if(!same){m.removeNetworkSuggestions(Collections.emptyList());result=m.addNetworkSuggestions(list);}
            message=result==WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS?"已提交两个网络的自动连接候选；宿舍网优先，实际切换由安卓决定":"系统未接受自动连接建议，请在 Wi-Fi 设置中允许本应用建议网络";
        }catch(Exception e){message="自动连接建议未提交，请检查两类 Wi-Fi 的连接密码及权限";}
        Store.prefs(c).edit().putString("wifi_suggestions",message).apply();return message;
    }
    static void unregister(Context c){if(Build.VERSION.SDK_INT>=29)try{((WifiManager)c.getApplicationContext().getSystemService(Context.WIFI_SERVICE)).removeNetworkSuggestions(Collections.emptyList());}catch(Exception ignored){}((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(8);}
    private Set<String> visible(){
        Set<String> seen=new HashSet<>();long now=SystemClock.elapsedRealtime();boolean requested=false,scanAccepted=false;
        if(now-lastScan>=TimingPolicy.SCAN_INTERVAL){lastScan=now;requested=true;scanAccepted=wifi.startScan();}
        StringBuilder detail=new StringBuilder();observed.clear();
        for(ScanResult s:wifi.getScanResults())if(NetworkPolicy.fresh(now,s.timestamp)&&s.level>=-85){seen.add(s.SSID);if(s.SSID.equals(campus(context))||s.SSID.equals(dorm(context))){observed.put(s.SSID,s.capabilities);if(!firstSeen.containsKey(s.SSID))firstSeen.put(s.SSID,now);detail.append(s.SSID).append(' ').append(s.level).append("dBm ");}}
        firstSeen.keySet().retainAll(seen);
        if(requested)Store.report(context,"Wi-Fi 扫描请求="+scanAccepted+"；有效候选="+(detail.length()==0?"没有配置中的网络":detail.toString()));
        return seen;
    }
    private void notifySwitch(String ssid){
        long now=SystemClock.elapsedRealtime();if(now-lastNotice<600000)return;lastNotice=now;
        NotificationManager m=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);m.createNotificationChannel(new NotificationChannel("dorm","校园 Wi-Fi 连接提示",NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent p=PendingIntent.getActivity(context,8,new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        m.notify(8,new Notification.Builder(context,"dorm").setSmallIcon(context.getApplicationInfo().icon).setContentTitle("发现可用网络 "+ssid).setContentText("自动连接尚未完成，点此在系统设置中确认连接").setContentIntent(p).setAutoCancel(true).build());
    }
    private boolean legacyConnect(String ssid)throws Exception{
        if(!direct())return false;
        long now=SystemClock.elapsedRealtime();if(!attempt.ready(now))return false;
        // Reuse a matching saved profile before creating or updating any configuration.
        List<WifiConfiguration> known=wifi.getConfiguredNetworks();List<WifiConfiguration> matches=new ArrayList<>();
        if(known!=null)for(WifiConfiguration candidate:known)if(NetworkPolicy.target(ssid,candidate.SSID))matches.add(candidate);
        String caps=observed.get(ssid);String desired=caps==null?"":caps.contains("EAP")?"EAP":caps.contains("PSK")?"PSK":caps.contains("SAE")?"SAE":"OPEN";
        int[] ids=new int[matches.size()];String[] types=new String[matches.size()];
        for(int n=0;n<matches.size();n++){WifiConfiguration v=matches.get(n);ids[n]=v.networkId;types[n]=v.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.WPA_EAP)?"EAP":v.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.SAE)?"SAE":v.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.WPA_PSK)?"PSK":"OPEN";}
        WifiInfo info=WifiIdentity.info(context);int id=NetworkPolicy.savedProfile(ids,types,desired,info==null?-1:info.getNetworkId());
        String origin="复用已保存配置";
        if(id<0){
        origin="新建本应用配置";
        WifiConfiguration config=new WifiConfiguration();config.SSID="\""+ssid.replace("\\","\\\\").replace("\"","\\\"")+"\"";
        boolean dorm=ssid.equals(dorm(context));if(dorm||Store.prefs(context).getBoolean("campus_secured",false)){String pass=Store.secret(context,dorm?"dorm_secret":"campus_wifi_secret");config.preSharedKey="\""+pass.replace("\\","\\\\").replace("\"","\\\"")+"\"";if(dorm&&Store.prefs(context).getInt("dorm_security",0)==1&&Build.VERSION.SDK_INT>=29)config.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.SAE);else config.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK);}else config.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
        Integer owned=ownedNetworks.get(ssid);
        if(owned!=null){config.networkId=owned;id=wifi.updateNetwork(config);}
        else id=wifi.addNetwork(config);
        if(id>=0)ownedNetworks.put(ssid,id);
        }
        if(id<0){attempt.failed(now);Store.report(context,"无法建立 "+ssid+" 连接配置；系统未允许或配置不匹配，120秒后再试");return false;}
        boolean accepted=wifi.enableNetwork(id,true);
        // enableNetwork(...,true) already initiates a connection; do not restart negotiation.
        if(accepted)attempt.started(ssid,now);else attempt.failed(now);
        Long detected=firstSeen.get(ssid);
        Store.report(context,ssid+"："+origin+"，配置ID="+id+"，连接请求接受="+accepted+(detected==null?"":"，识别后 "+Math.max(0,now-detected)+"毫秒发出请求"));
        Store.prefs(context).edit().putString("wifi_suggestions",accepted?"系统已接受直接连接请求："+ssid:"系统未允许直接连接，请在 Wi-Fi 设置中手动连接一次").apply();
        return accepted;
    }
    /** Both configured WLANs proceed to campus authentication, even when dorm priority is off. */
    String beforeCampus(){
        if(!permission(context))return "请允许精确位置和附近设备权限，以便识别并连接校园 Wi-Fi";
        if(!locationEnabled(context))return "请开启手机位置服务，以便识别校园 Wi-Fi";
        if(wifi==null||!wifi.isWifiEnabled())return "手机 Wi-Fi 已关闭，请在系统设置中开启 Wi-Fi";
        String current=current(),campus=campus(context),dorm=dorm(context);
        WifiInfo info=WifiIdentity.info(context);long now=SystemClock.elapsedRealtime();
        if(!attempt.target.isEmpty()){
            if(NetworkPolicy.target(attempt.target,current)&&info!=null&&info.getIpAddress()!=0){Store.report(context,"已确认连接 "+current+" 并取得IP（请求后 "+attempt.seconds(now)+"秒），开始检查校园网身份认证");attempt.completed();}
            else if(attempt.pending(now))return "等待连接 "+attempt.target+"（"+attempt.seconds(now)+"秒）；"+snapshot();
            else{Store.report(context,"连接 "+attempt.target+" 超过45秒未确认成功；"+snapshot()+"；120秒内不重复发起连接");attempt.failed(now);}
        }
        try{
            Set<String> seen=visible();String preferred=NetworkPolicy.select(preferDorm(context),Store.prefs(context).getBoolean("dorm_enabled",false),seen.contains(dorm),seen.contains(campus),campus,dorm);
            String state="当前 Wi-Fi："+(current.isEmpty()?"未连接/暂不可识别":current);
            if(!preferred.isEmpty()&&!preferred.equals(current)){
                if(direct()&&legacyConnect(preferred))return "已请求连接 "+preferred+"，等待45秒内确认取得IP";
                notifySwitch(preferred);state+="；发现 "+preferred+"，系统连接尚未完成";
            }else((NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(8);
            Store.prefs(context).edit().putString("wifi_status",state).apply();
        }catch(SecurityException e){Store.prefs(context).edit().putString("wifi_status","Wi-Fi 扫描受权限限制；已连接时仍会尝试认证").apply();}
        catch(Exception e){Store.prefs(context).edit().putString("wifi_status","系统暂未完成扫描；已连接时仍会尝试认证").apply();}
        if(current.isEmpty())return "等待连接宿舍网或 "+campus+"；"+snapshot();
        if(info==null||info.getIpAddress()==0)return "已识别网络 "+current+"，尚未取得IP；"+snapshot();
        if(!NetworkPolicy.authenticate(current,campus,dorm))return "当前连接 "+current+"，不在设置的校园网络中";
        return null;
    }
    boolean isConnectedWithIp(String ssid){
        WifiInfo i=WifiIdentity.info(context);
        return NetworkPolicy.target(ssid,current())&&i!=null&&i.getIpAddress()!=0;
    }
    String connectNow(String ssid){
        if(ssid==null||ssid.trim().isEmpty())return "请先填写要连接的 Wi-Fi 名称";
        if(!permission(context))return "请先授予精确位置和附近设备权限";
        if(!locationEnabled(context))return "请先开启手机位置服务";
        if(wifi==null||!wifi.isWifiEnabled())return "手机 Wi-Fi 已关闭，请先开启 Wi-Fi";
        if(isConnectedWithIp(ssid))return "当前已连接到 "+ssid;
        try{
            visible();
            if(direct()&&legacyConnect(ssid))return "已请求连接 "+ssid+"，正在等待获取 IP…";
        }catch(Exception e){
            return "发起连接 "+ssid+" 失败："+(e.getMessage()==null?"请检查网络配置":e.getMessage());
        }
        notifySwitch(ssid);
        return "系统限制自动切换，请在系统 Wi-Fi 设置中选择 "+ssid;
    }
}
