package cn.campus.helper;
import android.content.*;
import android.net.*;
import android.net.wifi.*;
import android.os.Build;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

final class WifiIdentity{
    private static final Map<Network,WifiInfo> callbacks=new ConcurrentHashMap<>();
    static void capture(Network n,NetworkCapabilities caps){if(Build.VERSION.SDK_INT>=29&&caps.getTransportInfo() instanceof WifiInfo)callbacks.put(n,(WifiInfo)caps.getTransportInfo());}
    static void lost(Network n){callbacks.remove(n);}
    static void clear(){callbacks.clear();}
    static WifiInfo info(Context c){
        WifiManager manager=(WifiManager)c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        WifiInfo direct=manager.getConnectionInfo();
        if(direct!=null&&!NetworkPolicy.normalize(direct.getSSID()).isEmpty())return direct;
        ConnectivityManager connectivity=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
        WifiInfo only=null;int candidates=0;Network active=connectivity.getActiveNetwork();
        for(Map.Entry<Network,WifiInfo> e:callbacks.entrySet()){
            NetworkCapabilities caps=connectivity.getNetworkCapabilities(e.getKey());WifiInfo i=e.getValue();
            if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!NetworkPolicy.normalize(i.getSSID()).isEmpty()){
                if(e.getKey().equals(active)||(direct!=null&&direct.getNetworkId()>=0&&direct.getNetworkId()==i.getNetworkId()))return i;
                only=i;candidates++;
            }
        }
        if(candidates==1)return only;
        return direct;
    }
    static String ssid(Context c,WifiInfo info){
        if(info==null)return "";
        String direct=NetworkPolicy.normalize(info.getSSID());if(!direct.isEmpty())return direct;
        if(info.getNetworkId()<0)return "";
        try{
            List<WifiConfiguration> saved=((WifiManager)c.getApplicationContext().getSystemService(Context.WIFI_SERVICE)).getConfiguredNetworks();
            if(saved!=null)for(WifiConfiguration config:saved)if(config.networkId==info.getNetworkId())return NetworkPolicy.normalize(config.SSID);
        }catch(SecurityException ignored){}
        return "";
    }
}
