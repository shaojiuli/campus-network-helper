package cn.campus.helper;

import android.content.Context;
import android.net.*;
import java.net.*;
import java.io.*;

final class WifiTransport implements Portal.Transport {
    private final Network network;
    private final Context context;
    private final String expected;
    private final int localIp;
    WifiTransport(Context c)throws Exception{this(c,new DormWifi(c).current());}
    WifiTransport(Context c,String ssid) throws Exception {
        context=c;expected=ssid;
        android.net.wifi.WifiManager wifi=(android.net.wifi.WifiManager)c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        android.net.wifi.WifiInfo info=WifiIdentity.info(c);
        if(info==null||expected.isEmpty()||!NetworkPolicy.target(expected,WifiIdentity.ssid(c,info))||info.getIpAddress()==0)throw new IOException("Wi-Fi 正在连接，等待取得网络地址");
        localIp=info.getIpAddress();
        ConnectivityManager manager=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
        Network found=null;
        for(Network candidate:manager.getAllNetworks()) {
            NetworkCapabilities caps=manager.getNetworkCapabilities(candidate);
            if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) {
                LinkProperties properties=manager.getLinkProperties(candidate);
                if(properties!=null)for(LinkAddress link:properties.getLinkAddresses()){
                    byte[] ip=link.getAddress().getAddress();
                    if(ip.length==4&&((ip[0]&255)|((ip[1]&255)<<8)|((ip[2]&255)<<16)|((ip[3]&255)<<24))==localIp)found=candidate;
                }
                if(found!=null)break;
            }
        }
        if(found==null) throw new Exception("请连接校园 Wi-Fi；不会通过移动数据提交账号密码");
        network=found;
    }
    public String get(String address) throws Exception {
        android.net.wifi.WifiInfo current=WifiIdentity.info(context);
        if(current==null||!NetworkPolicy.target(expected,WifiIdentity.ssid(context,current))||current.getIpAddress()!=localIp)throw new IOException("Wi-Fi 已切换，停止旧网络的认证请求");
        URL url=new URL(address);
        if(!url.getHost().equals("10.10.102.50")||!url.getProtocol().equals("http")||(url.getPort()!=-1&&url.getPort()!=80&&url.getPort()!=801)) throw new Exception("认证目标不在允许范围");
        HttpURLConnection connection=(HttpURLConnection)network.openConnection(url,java.net.Proxy.NO_PROXY);
        connection.setConnectTimeout(8000); connection.setReadTimeout(8000); connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent","Mozilla/5.0 (Linux; Android) CampusHelper/1.0");
        connection.setRequestProperty("Referer",Portal.BASE+"/a79.htm"); connection.setRequestProperty("Cache-Control","no-cache");
        try {
            if(connection.getResponseCode()!=200) throw new IOException("认证服务暂时不可用");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=connection.getInputStream()) {
                byte[] buffer=new byte[4096]; int n;
                while((n=in.read(buffer))!=-1) { bytes.write(buffer,0,n); if(bytes.size()>2000000) throw new IOException("响应过长"); }
            }
            byte[] raw=bytes.toByteArray();
            String utf8=new String(raw,"UTF-8");
            return utf8.indexOf('\ufffd')>=0?new String(raw,"GB18030"):utf8;
        } finally { connection.disconnect(); }
    }
}
