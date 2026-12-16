package cn.campus.helper;
public final class TimingTest{
    private static int count=0;
    static void expect(boolean b,String s){if(!b)throw new AssertionError(s);count++;}
    public static void main(String[] args){
        expect(TimingPolicy.authenticationDue("TUST/1","",1000,0),"first connection does not wait a minute");
        expect(TimingPolicy.authenticationDue("dorm/2","TUST/1",1001,1000),"new WLAN authenticates immediately");
        expect(TimingPolicy.authenticationDue("TUST/2","TUST/1",1001,1000),"new IP authenticates immediately");
        expect(!TimingPolicy.authenticationDue("TUST/1","TUST/1",1001,1000),"repeated callbacks do not repeat authentication");
        expect(TimingPolicy.authenticationDue("TUST/1","TUST/1",61000,1000),"stable session retains minute checks");
        expect(TimingPolicy.SCAN_INTERVAL==35000&&TimingPolicy.EVENT_DEBOUNCE==250&&TimingPolicy.ASSOCIATION_POLL==2000,"latency settings");
        expect(!NetworkPolicy.fresh(180000,120000000),"one-minute old signal cannot drive switching");
        expect(NetworkPolicy.fresh(180000,135000000),"45 second cache boundary");
        System.out.println("PASS: "+count+" timing assertions");
    }
}
