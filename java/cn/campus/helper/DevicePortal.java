package cn.campus.helper;

import android.content.*;
import android.net.*;
import android.net.wifi.*;
import android.os.*;
import android.webkit.*;
import org.json.*;
import java.io.*;

final class DevicePortal {
    static final String HOST="uss.tust.edu.cn", ROOT="http://"+HOST;
    static final String LOGIN="请登录自助服务";
    interface Result {void done(JSONArray rows,String message);}
    final Context context;
    final Handler handler=new Handler(Looper.getMainLooper());
    final ConnectivityManager cm;
    WebView web;
    private volatile Network network;
    private static volatile Network recognized;
    private static volatile String recognizedAddress="",recognizedSsid="";
    private static int leases;
    private static Network bound,previous;
    private String source;
    private Result callback;
    private boolean login,once,loginRequired;
    boolean needsSignIn(){return loginRequired;}
    void useSavedOnce(){once=true;}
    private boolean permitted(SharedPreferences p){return once||p.getBoolean(AUTO,true);}
    private int tries;
    private String target;
    private Runnable beforeKick;
    private boolean sent;

    DevicePortal(Context c){context=c;cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);}
    static boolean wifiOn(Context c){
        return ((WifiManager)c.getApplicationContext().getSystemService(Context.WIFI_SERVICE)).isWifiEnabled();
    }
    static String local(Context c){
        try{
            if(!wifiOn(c))return "";
            WifiInfo info=WifiIdentity.info(c);
            String ssid=WifiIdentity.ssid(c,info);
            if(info==null)return "";
            int ip=info.getIpAddress();
            if(ip==0)return "";
            String address=(ip&255)+"."+((ip>>>8)&255)+"."+((ip>>>16)&255)+"."+(ip>>>24);
            if(NetworkPolicy.authenticate(ssid,DormWifi.campus(c),DormWifi.dorm(c)))return address;
            // Background location restrictions can hide the SSID. Only reuse the same live Wi-Fi link.
            Network n=recognized;
            if(ssid.isEmpty()&&n!=null&&address.equals(recognizedAddress)
                    &&NetworkPolicy.authenticate(recognizedSsid,DormWifi.campus(c),DormWifi.dorm(c))){
                ConnectivityManager m=c.getSystemService(ConnectivityManager.class);
                LinkProperties lp=m.getLinkProperties(n);
                if(lp!=null)for(LinkAddress link:lp.getLinkAddresses())
                    if(address.equals(link.getAddress().getHostAddress()))return address;
            }
            return "";
        }catch(Exception e){return "";}
    }
    static boolean allowed(Uri u){
        return u!=null&&HOST.equalsIgnoreCase(u.getHost())&&u.getUserInfo()==null&&u.getPort()==-1
            &&("http".equals(u.getScheme())||"https".equals(u.getScheme()));
    }
    private boolean same(){Network n=network;return n!=null&&source.equals(local(context))&&cm.getNetworkCapabilities(n)!=null;}
    private boolean bind(){
        source=local(context);
        if(source.isEmpty())return false;
        for(Network n:cm.getAllNetworks()){
            NetworkCapabilities cap=cm.getNetworkCapabilities(n);
            LinkProperties lp=cm.getLinkProperties(n);
            if(cap==null||lp==null||!cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    ||!cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))continue;
            for(LinkAddress a:lp.getLinkAddresses())if(source.equals(a.getAddress().getHostAddress())){
                if(leases==0){
                    previous=cm.getBoundNetworkForProcess();
                    if(!cm.bindProcessToNetwork(n))return false;
                    bound=n;
                }
                if(!n.equals(bound))return false;
                leases++;network=n;
                String ssid=WifiIdentity.ssid(context,WifiIdentity.info(context));
                if(NetworkPolicy.authenticate(ssid,DormWifi.campus(context),DormWifi.dorm(context))){
                    recognizedAddress=source;recognizedSsid=ssid;recognized=n;
                }
                return true;
            }
        }
        return false;
    }
    void open(boolean interactive,Result result){
        callback=result;login=interactive;
        try{
            if(!bind()){finish(null,"请连接已配置的校园 Wi-Fi，检查定位权限");return;}
            web=new WebView(context);
            WebSettings ws=web.getSettings();
            ws.setAllowFileAccess(false);ws.setAllowContentAccess(false);
            ws.setJavaScriptEnabled(true);ws.setDomStorageEnabled(true);
            ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
            ws.setUseWideViewPort(true);ws.setLoadWithOverviewMode(true);
            ws.setSupportMultipleWindows(false);
            CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
            web.setWebViewClient(new WebViewClient(){
                public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                    return !allowed(r.getUrl())||!same();
                }
                public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                    if(!allowed(r.getUrl())||!same())
                        return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
                    return null;
                }
                public void onPageStarted(WebView v,String url,android.graphics.Bitmap b){
                    if(!allowed(Uri.parse(url))||!same()){v.stopLoading();finish(null,"网络或站点已切换");return;}
                    if(login)v.setVisibility(Uri.parse(url).getPath().startsWith("/login")?android.view.View.VISIBLE:android.view.View.INVISIBLE);
                }
                public void onPageFinished(WebView v,String url){
                    if(callback==null||!url.equals(v.getUrl())||!allowed(Uri.parse(url)))return;
                    String path=Uri.parse(url).getPath();
                    if(path.startsWith("/login")){
                        loginRequired=true;
                        if(!login)loginPage(url);
                        else v.setVisibility(android.view.View.VISIBLE);
                        return;
                    }
                    if(path.startsWith("/dashboard")&&!sent){loginRequired=false;read();}
                }
                public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){
                    if(r.isForMainFrame())finish(null,"自助站无法访问，请检查校园 Wi-Fi");
                }
            });
            handler.postDelayed(()->finish(null,"自助站请求超时，请刷新"),login?180000:20000);
            web.loadUrl(ROOT+(interactive?"/login/":"/dashboard"));
        }catch(Exception e){finish(null,"无法打开自助站，请检查 WebView 和 Wi-Fi");}
    }
    static final String AUTO="uss_auto",PAUSED="uss_paused",LAST="uss_last";
    static final String MANUAL="登录未确认，已暂停自动尝试。请检查账号或点网页验证";
    private boolean inspecting,submitted;
    private volatile java.net.HttpURLConnection posting;
    private void loginPage(String url){
        SharedPreferences p=Store.prefs(context);
        if(submitted){finish(null,MANUAL);return;}
        if(inspecting)return;
        if(target!=null||!permitted(p)){finish(null,LOGIN);return;}
        if(!once&&p.getBoolean(PAUSED,false)){finish(null,MANUAL);return;}
        if(!url.startsWith(ROOT+"/login/")||!same()){finish(null,LOGIN);return;}
        inspecting=true;
        web.evaluateJavascript(UssForm.INSPECT,value->{
            if(callback==null||!url.equals(web.getUrl())||!same())return;
            if(!UssForm.allowed(once,p.getBoolean(AUTO,true),p.getBoolean(PAUSED,false),p.getLong(LAST,0),System.currentTimeMillis())){
                finish(null,once?"刚提交过登录，请稍后再试":LOGIN);return;
            }
            String token="";
            try{token=new JSONArray("["+value+"]").optString(0);}catch(Exception ignored){}
            String user=p.getString("user","").trim();
            String cookies=CookieManager.getInstance().getCookie(ROOT+"/login/verify");
            if(!token.matches("[0-9]{1,12}")||user.isEmpty()||cookies==null||cookies.isEmpty()){
                p.edit().putBoolean(PAUSED,true).apply();
                finish(null,"manual".equals(token)?"学校要求验证码，请点网页验证":user.isEmpty()?"请在设置中保存校园网账号":"未识别登录表单或会话，请点网页验证");return;
            }
            String field=token,agent=web.getSettings().getUserAgentString(),credential=p.getString("secret","");
            if(!p.edit().putBoolean(PAUSED,true).putLong(LAST,System.currentTimeMillis()).commit()){
                finish(null,MANUAL);return;
            }
            Network wifi=network;
            new Thread(()->{
                java.net.HttpURLConnection conn=null;
                try{
                    byte[] data=UssForm.body(user,Store.password(context),field);
                    if(network!=wifi||!same()||!permitted(p)||!credential.equals(p.getString("secret","")))return;
                    conn=(java.net.HttpURLConnection)wifi.openConnection(new java.net.URL(ROOT+"/login/verify"),java.net.Proxy.NO_PROXY);
                    posting=conn;
                    conn.setInstanceFollowRedirects(false);conn.setUseCaches(false);
                    conn.setConnectTimeout(4500);conn.setReadTimeout(6500);
                    conn.setRequestMethod("POST");conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
                    conn.setRequestProperty("User-Agent",agent);
                    conn.setRequestProperty("Origin",ROOT);conn.setRequestProperty("Referer",ROOT+"/login/");
                    conn.setRequestProperty("Cookie",cookies);
                    conn.setFixedLengthStreamingMode(data.length);
                    if(network!=wifi||!same()||!permitted(p))return;
                    try(OutputStream out=conn.getOutputStream()){out.write(data);}
                    int rc=conn.getResponseCode();
                    if(rc!=200&&rc!=302&&rc!=303)throw new IOException();
                    java.util.List<String> headers=new java.util.ArrayList<>();
                    for(java.util.Map.Entry<String,java.util.List<String>> e:conn.getHeaderFields().entrySet())
                        if("Set-Cookie".equalsIgnoreCase(e.getKey()))headers.addAll(e.getValue());
                    handler.post(()->{
                        if(callback==null)return;
                        if(!same()||!permitted(p)||!credential.equals(p.getString("secret",""))){finish(null,MANUAL);return;}
                        for(String header:headers)CookieManager.getInstance().setCookie(ROOT+"/login/verify",header);
                        submitted=true;web.loadUrl(ROOT+"/dashboard");
                    });
                }catch(Exception e){handler.post(()->finish(null,"自助站登录请求失败，请检查校园网络或点网页验证"));}
                finally{posting=null;if(conn!=null)conn.disconnect();}
            },"uss-sign-in").start();
        });
    }
    void kick(JSONArray row,Runnable stop,Result result) throws JSONException {
        target=new JSONArray().put(row.getString(0)).put(row.getString(1)).put(row.getString(2)).toString();
        beforeKick=stop;
        open(false,result);
    }
    private void read(){
        if(callback==null||sent)return;
        if(!same()){finish(null,"Wi-Fi 已切换，请重新刷新");return;}
        web.evaluateJavascript(DeviceRules.SCRIPT+"(null)",s->{
            if(callback==null||sent)return;
            try{
                JSONArray rows=new JSONArray(s);
                if(!same()){finish(null,"网络已更改");return;}
                if(rows.length()==0&&tries++<3){handler.postDelayed(this::read,450);return;}
                if(target==null){
                    Store.prefs(context).edit().putBoolean(PAUSED,false).putBoolean("uss_seen",true).putBoolean("uss_expired",false).apply();
                    finish(rows,"");return;
                }
                int count=0;
                JSONArray expected=new JSONArray(target);
                for(int i=0;i<rows.length();i++){
                    JSONArray d=rows.getJSONArray(i);
                    if(d.getString(0).equals(expected.getString(0))&&d.getString(1).equals(expected.getString(1))
                        &&d.getString(2).equals(expected.getString(2)))count++;
                }
                if(count!=1){finish(null,"连接已变化，未执行下线");return;}
                sent=true;
                if(expected.getString(0).equals(source))beforeKick.run();
                web.evaluateJavascript(DeviceRules.SCRIPT+"("+target+")",v->{
                    if(!"true".equals(v))finish(null,"未找到唯一的下线入口，请刷新");
                    else handler.postDelayed(()->finish(null,"已请求下线，正在核实"),1800);
                });
            }catch(JSONException e){
                if(++tries<10)handler.postDelayed(this::read,500);
                else finish(null,"已访问自助站，未识别设备列表，请刷新");
            }
        });
    }
    private void finish(JSONArray data,String msg){
        Result r=callback;
        if(r==null)return;
        callback=null;handler.removeCallbacksAndMessages(null);
        try{r.done(data,msg);}finally{close();}
    }
    void close(){
        java.net.HttpURLConnection conn=posting;if(conn!=null)new Thread(conn::disconnect).start();
        callback=null;handler.removeCallbacksAndMessages(null);
        if(web!=null){
            WebView v=web;web=null;
            v.stopLoading();v.setWebViewClient(new WebViewClient());
            if(v.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)v.getParent()).removeView(v);
            handler.post(v::destroy);
        }
        if(network!=null){
            network=null;
            if(--leases==0){
                if(bound.equals(cm.getBoundNetworkForProcess()))cm.bindProcessToNetwork(previous);
                bound=null;previous=null;
            }
        }
    }
}
