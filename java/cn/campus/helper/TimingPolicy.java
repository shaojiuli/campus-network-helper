package cn.campus.helper;
public final class TimingPolicy{
    public static final long SCAN_INTERVAL=35000;
    public static final long EVENT_DEBOUNCE=250;
    public static final long ASSOCIATION_POLL=2000;
    public static final long AUTH_INTERVAL=60000;
    public static boolean authenticationDue(String identity,String previous,long now,long last){return !identity.equals(previous)||now-last>=AUTH_INTERVAL;}
}
