package cn.campus.helper;

/** Prevent duplicate requests during association/DHCP, then allow a bounded retry. */
public final class JoinAttempt{
    public String target="";private long started=0,next=0;
    public boolean ready(long now){return target.isEmpty()&&now>=next;}
    public void started(String ssid,long now){target=ssid;started=now;}
    public boolean pending(long now){return !target.isEmpty()&&now-started<45000;}
    public long seconds(long now){return Math.max(0,(now-started)/1000);}
    public void failed(long now){target="";next=now+120000;}
    public void completed(){target="";next=0;}
}
