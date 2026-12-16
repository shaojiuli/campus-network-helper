package cn.campus.helper;
import org.json.JSONObject;
import java.net.*;
import java.io.*;
import java.util.*;

public final class ProtocolTest {
    private static int checks=0;
    static void expect(boolean value,String message) { if(!value) throw new AssertionError(message); checks++; }
    static class Fake implements Portal.Transport {
        String last="";
        String online="0";
        String login="{\"result\":1}";
        public String get(String url) {
            last=url;
            if(url.contains("a79.htm")) return "<!--Dr.COMWebLoginID_0.htm-->v46ip='192.0.2.10';ss4='AABBCCDDEEFF';";
            if(url.contains("online_list")) return "cb({\"result\":"+online+"});";
            if(url.contains("loadConfig")) return "cb({\"code\":1,\"data\":{\"login_method\":\"1\",\"account_prefix\":\"0\"}});";
            return "cb("+login+");";
        }
    }
    public static void main(String[] args) throws Exception {
        Fake f=new Fake(); Portal p=new Portal(f);
        expect(Portal.parse("cb({\"result\":0});").getInt("result")==0,"jsonp");
        boolean rejected=false;
        try { Portal.parse("cb({\"result\":0});evil()"); } catch(Exception e) { rejected=true; }
        expect(rejected,"jsonp must not evaluate code");
        Map<String,String> c=p.context(); expect(c.get("ip").equals("192.0.2.10"),"fresh IP");
        expect(!p.online(c),"offline status");
        expect(f.last.contains("wlan_user_ip=170919538"),"IP to unsigned integer");
        f.online="1"; expect(p.online(c),"online status");
        f.online="99"; rejected=false;
        try { p.online(c); } catch(Exception e) { rejected=true; }
        expect(rejected,"unknown status must not become offline");
        JSONObject settings=p.settings(c); p.login(c,settings,"student","secret","@cmcc");
        String decoded=URLDecoder.decode(f.last,"UTF-8");
        expect(decoded.contains("user_account=,1,student@cmcc"),"official mobile prefix and carrier");
        expect(decoded.contains("terminal_type=2"),"mobile terminal");
        p.login(c,settings,"student@cmcc","secret","@cmcc");
        expect(!URLDecoder.decode(f.last,"UTF-8").contains("@cmcc@cmcc"),"no duplicate suffix");
        f.login="{\"result\":0,\"msg\":\"student secret\"}"; rejected=false;
        try { p.login(c,settings,"student","secret",""); } catch(Exception e) { rejected=!e.getMessage().contains("secret")&&!e.getMessage().contains("student"); }
        expect(rejected,"redact credentials in server message");
        Portal.Retry retry=new Portal.Retry(); expect(retry.ready(0),"initial retry"); retry.attempted(0);
        expect(!retry.ready(59999)&&retry.ready(60000),"first retry delay"); retry.attempted(60000);
        expect(!retry.ready(179999)&&retry.ready(180000),"second retry delay");
        retry.online(); expect(retry.ready(0),"online resets backoff");
        for(int i=0;i<20;i++) retry.attempted(0);
        expect(retry.remaining(0)==1800,"30 minute maximum");
        if(args.length>0&&args[0].equals("--live-check")) {
            Portal real=new Portal(url->{
                HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection(Proxy.NO_PROXY);
                conn.setConnectTimeout(8000);conn.setReadTimeout(8000);conn.setInstanceFollowRedirects(false);
                try(InputStream in=conn.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()) {
                    byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1) bytes.write(buf,0,n);
                    byte[] raw=bytes.toByteArray();String t=new String(raw,"UTF-8");return t.contains("\ufffd")?new String(raw,"GB18030"):t;
                } finally {conn.disconnect();}
            });
            Map<String,String> ctx=real.context();
            System.out.println("Read-only live check: "+(real.online(ctx)?"online":"offline"));
            real.settings(ctx); System.out.println("Live portal configuration accepted. No login was sent.");
        }
        System.out.println("PASS: "+checks+" protocol assertions");
    }
}
