package cn.campus.helper;

import org.json.JSONObject;
import org.json.JSONTokener;
import java.util.*;
import java.util.regex.*;
import java.net.URLEncoder;

/** The protocol is independent of Android for offline tests. */
public final class Portal {
    public interface Transport { String get(String url) throws Exception; }
    public interface Reporter { void show(String message); }
    public static final String BASE="http://10.10.102.50";
    private final Transport transport;
    public Portal(Transport t) { transport=t; }
    public static JSONObject parse(String text) throws Exception {
        text=text.trim();
        if (!text.startsWith("{")) {
            Matcher m=Pattern.compile("[\\w.$]+\\s*\\((.*)\\)\\s*;?",Pattern.DOTALL).matcher(text);
            if(!m.matches()) throw new Exception("认证接口返回格式已变化");
            text=m.group(1);
        }
        JSONTokener tokener=new JSONTokener(text);
        JSONObject value=new JSONObject(tokener);
        if(tokener.nextClean()!=0) throw new Exception("认证接口返回格式已变化");
        return value;
    }
    private JSONObject api(String path, Map<String,String> fields) throws Exception {
        StringBuilder url=new StringBuilder(BASE+":801/eportal/portal/"+path+"?callback=campusHelper&v="+System.currentTimeMillis());
        for(Map.Entry<String,String> e:fields.entrySet()) url.append('&').append(e.getKey()).append('=').append(URLEncoder.encode(e.getValue(),"UTF-8"));
        return parse(transport.get(url.toString()));
    }
    public static Map<String,String> fields(String... pairs) {
        Map<String,String> result=new LinkedHashMap<>();
        for(int i=0;i<pairs.length;i+=2) result.put(pairs[i],pairs[i+1]);
        return result;
    }
    private String field(String page,String key,String fallback) {
        Matcher m=Pattern.compile("\\b"+Pattern.quote(key)+"\\s*=\\s*['\"]([^'\"]*)").matcher(page);
        return m.find()?m.group(1).trim():fallback;
    }
    public Map<String,String> context() throws Exception {
        String page=transport.get(BASE+"/a79.htm");
        if(!page.contains("Dr.COMWebLoginID_")) throw new Exception("当前 Wi-Fi 未返回校园网认证页");
        String ip=field(page,"v46ip",field(page,"ss5",""));
        String[] parts=ip.split("\\.");
        if(parts.length!=4 || !parts[0].equals("10")) throw new Exception("未取得有效校园网 IP");
        for(String part:parts) if(!part.matches("[0-9]{1,3}")||Integer.parseInt(part)>255) throw new Exception("校园网 IP 格式异常");
        String mac=field(page,"ss4","000000000000").replaceAll("[^a-fA-F0-9]","");
        return fields("ip",ip,"mac",mac,"ac",field(page,"AC",""),"acip","10.10.102.49");
    }
    public boolean online(Map<String,String> c) throws Exception {
        long n=0; for(String part:c.get("ip").split("\\.")) n=(n<<8)|Integer.parseInt(part);
        JSONObject r=api("online_list",fields("user_account","","user_password","","wlan_user_mac",c.get("mac").toUpperCase(Locale.ROOT),"wlan_user_ip",Long.toString(n),"curr_user_ip",Long.toString(n),"jsVersion","4.1.3"));
        String result=r.optString("result","unknown");
        if(result.equals("1")||result.equals("ok")) return true;
        if(result.equals("0")) return false;
        throw new Exception("无法确认在线状态，本轮不提交登录");
    }
    public JSONObject settings(Map<String,String> c) throws Exception {
        String ip=Base64.getEncoder().encodeToString(c.get("ip").getBytes("UTF-8"));
        String ac=Base64.getEncoder().encodeToString(c.get("acip").getBytes("UTF-8"));
        JSONObject response=api("page/loadConfig",fields("program_index","","wlan_vlan_id","0","wlan_user_ip",ip,"wlan_user_ipv6","","wlan_ac_ip",ac,"wlan_ap_mac","000000000000","wlan_user_ssid","","wlan_user_areaid","","gw_id","000000000000"));
        JSONObject s=response.optJSONObject("data");
        if(!response.optString("code").equals("1")||s==null||!s.optString("login_method").equals("1")) throw new Exception("学校认证配置已变化，需要更新工具");
        if(s.optInt("en_md5",0)!=0||s.optInt("password_cut",0)!=0) throw new Exception("学校密码处理方式已变化，需要更新工具");
        return s;
    }
    public void login(Map<String,String> c,JSONObject s,String user,String pass,String suffix) throws Exception {
        // Match official a41.js: parseInt(account_prefix) || 1.
        int prefix=s.optInt("account_prefix",0); if(prefix==0) prefix=1;
        String account=prefix==1?(s.optInt("custom_perceive",0)==1?",a,":",1,"):"";
        account+=user+(suffix.length()>0&&!user.endsWith(suffix)?suffix:"");
        JSONObject r=api("login",fields("login_method","1","user_account",account,"user_password",pass,"wlan_user_ip",c.get("ip"),"wlan_user_ipv6","","wlan_user_mac",c.get("mac"),"wlan_ac_ip",c.get("acip"),"wlan_ac_name",c.get("ac"),"jsVersion","4.1.3","terminal_type","2","lang","zh-cn"));
        if(!r.optString("result").equals("1")&&!r.optString("result").equals("ok")) {
            String msg=r.optString("msg","认证被拒绝，请检查账号、密码、运营商及设备数限制").replaceAll("<[^>]*>","");
            for(String secret:new String[]{pass,user,URLEncoder.encode(pass,"UTF-8")}) if(!secret.isEmpty()) msg=msg.replace(secret,"***");
            throw new Exception("登录失败："+msg.substring(0,Math.min(msg.length(),150)));
        }
    }
    public static final class Retry {
        private long next=0; private int failures=0;
        public boolean ready(long now) { return now>=next; }
        public void attempted(long now) { failures++; next=now+Math.min(1800000L,60000L*(1L<<Math.min(failures-1,5))); }
        public void online() { failures=0; next=0; }
        public long remaining(long now) { return Math.max(0,(next-now+999)/1000); }
    }
}
