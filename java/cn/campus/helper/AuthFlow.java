package cn.campus.helper;
import java.util.*;
import java.util.function.BooleanSupplier;

/** The configured dorm WLAN and campus WLAN both require campus authentication. */
public final class AuthFlow {
    public interface Pause {void waitForSession() throws Exception;}
    private final Pause pause;
    private final BooleanSupplier stopped;
    private final Portal.Reporter report;
    private final Map<String,Portal.Retry> retries=new LinkedHashMap<>();
    public AuthFlow(Pause p,BooleanSupplier cancelled,Portal.Reporter r){pause=p;stopped=cancelled;report=r;}
    public String check(String ssid,String campus,String dorm,Portal portal,String user,String pass,String suffix,long now)throws Exception{
        if(!NetworkPolicy.authenticate(ssid,campus,dorm))return "当前 Wi-Fi 不在配置的校园网络中，不提交账号密码";
        Map<String,String> context=portal.context();String key=ssid+"/"+context.get("ip");
        Portal.Retry retry=retries.get(key);
        if(retry==null){if(retries.size()>=32)retries.remove(retries.keySet().iterator().next());retry=new Portal.Retry();retries.put(key,retry);}
        if(portal.online(context)){retry.online();return ssid+" · 校园网身份已认证 · "+context.get("ip");}
        if(!retry.ready(now))return ssid+" · 未认证，等待 "+retry.remaining(now)+" 秒后重试";
        if(user.isEmpty()||pass.isEmpty())return "请先保存校园网账号和密码";
        if(stopped.getAsBoolean())throw new InterruptedException();
        org.json.JSONObject settings=portal.settings(context);
        if(stopped.getAsBoolean())throw new InterruptedException();
        retry.attempted(now);report.show(ssid+" · 正在进行校园网身份认证…");
        portal.login(context,settings,user,pass,suffix);pause.waitForSession();
        if(stopped.getAsBoolean())throw new InterruptedException();
        Map<String,String> fresh=portal.context();
        if(!Objects.equals(context.get("ip"),fresh.get("ip")))return "连接地址已变化，稍后重新确认校园网认证";
        if(portal.online(fresh)){retry.online();return ssid+" · 校园网认证成功 · "+fresh.get("ip");}
        return ssid+" · 认证请求已接受，等待再次确认在线状态";
    }
}
