package cn.campus.helper;
import java.util.*;

public final class AuthFlowTest{
    private static int count=0;
    static void expect(boolean b,String s){if(!b)throw new AssertionError(s);count++;}
    static class Fake implements Portal.Transport{
        boolean online=false,deny=false,unknown=false;int requests=0,logins=0;
        String ip="192.0.2.10";
        public String get(String u){requests++;
            if(u.contains("a79.htm"))return "<!--Dr.COMWebLoginID_0.htm-->v46ip='"+ip+"';ss4='AABBCCDDEEFF';";
            if(u.contains("online_list"))return "cb({\"result\":"+(unknown?99:(online?1:0))+"});";
            if(u.contains("loadConfig"))return "cb({\"code\":1,\"data\":{\"login_method\":\"1\",\"account_prefix\":\"0\"}});";
            if(u.contains("/login?")){logins++;if(!deny)online=true;return "cb({\"result\":"+(deny?0:1)+"});";}
            throw new AssertionError("Unexpected request");
        }
    }
    static AuthFlow flow(){return new AuthFlow(()->{},()->false,m->{});}
    static String check(AuthFlow f,String s,Fake t,long now)throws Exception{return f.check(s,"TUST","EXAMPLE_DORM_WIFI",new Portal(t),"student","secret","",now);}
    public static void main(String[] a)throws Exception{
        for(String ssid:new String[]{"TUST","EXAMPLE_DORM_WIFI"}){
            Fake t=new Fake();String result=check(flow(),ssid,t,0);
            expect(t.logins==1,ssid+" requires authentication");expect(result.contains("认证成功"),"verify session after login");
            check(flow(),ssid,t,0);expect(t.logins==1,"online session is not relogged");
        }
        Fake other=new Fake();check(flow(),"other-WiFi",other,0);expect(other.requests==0,"do not send credentials to unrelated WLAN");
        Fake bad=new Fake();bad.deny=true;AuthFlow f=flow();
        try{check(f,"EXAMPLE_DORM_WIFI",bad,0);}catch(Exception expected){}
        check(f,"EXAMPLE_DORM_WIFI",bad,1000);expect(bad.logins==1,"dorm failures have retry backoff");
        bad.deny=false;bad.online=false;check(f,"TUST",bad,1000);expect(bad.logins==2,"new WLAN does not inherit previous WLAN retry delay");
        Fake unknown=new Fake();unknown.unknown=true;try{check(flow(),"TUST",unknown,0);}catch(Exception expected){}
        expect(unknown.logins==0,"unknown session state does not cause a login");
        expect(NetworkPolicy.authenticate("EXAMPLE_DORM_WIFI","TUST","EXAMPLE_DORM_WIFI"),"dorm authentication independent of priority setting");
        expect(NetworkPolicy.preferred(true,true,true,"TUST","EXAMPLE_DORM_WIFI").equals("EXAMPLE_DORM_WIFI"),"both visible: dorm preferred");
        expect(NetworkPolicy.preferred(true,false,true,"TUST","EXAMPLE_DORM_WIFI").equals("TUST"),"only campus visible: campus fallback");
        expect(NetworkPolicy.preferred(false,true,true,"TUST","EXAMPLE_DORM_WIFI").equals("TUST"),"priority disabled: campus only suggestions");
        Fake stopped=new Fake();try{check(new AuthFlow(()->{},()->true,m->{}),"TUST",stopped,0);}catch(InterruptedException expected){}
        expect(stopped.logins==0,"stop before login");
        Fake waiting=new Fake();AuthFlow changing=new AuthFlow(()->{waiting.ip="192.0.2.11";},()->false,m->{});
        expect(check(changing,"TUST",waiting,0).contains("地址已变化"),"do not claim success on a changed connection");
        System.out.println("PASS: "+count+" authentication workflow assertions");
    }
}
