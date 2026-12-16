package cn.campus.helper;
public final class ConnectionTest{
    private static int count=0;
    static void expect(boolean b,String s){if(!b)throw new AssertionError(s);count++;}
    public static void main(String[] args){
        expect(NetworkPolicy.savedProfile(new int[]{7,8},new String[]{"OPEN","PSK"},"PSK",7)==8,"reuse saved security match instead of duplicate open profile");
        expect(NetworkPolicy.savedProfile(new int[]{7,8},new String[]{"OPEN","OPEN"},"OPEN",8)==8,"prefer active saved profile when security equal");
        expect(NetworkPolicy.savedProfile(new int[]{},new String[]{},"OPEN",-1)==-1,"create profile only when none saved");
        expect(NetworkPolicy.savedProfile(new int[]{12},new String[]{"EAP"},"EAP",-1)==12,"reuse existing enterprise profile without needing its secret");
        JoinAttempt a=new JoinAttempt();expect(a.ready(0),"first attempt allowed");a.started("TUST",0);
        expect(!a.ready(3000)&&a.pending(3000),"three-second pending is not failure");
        expect(a.pending(44999)&&!a.pending(45000),"45 second connection deadline");
        a.failed(45000);expect(!a.ready(164999)&&a.ready(165000),"two minute backoff after failure");
        a.started("TUST",165000);a.completed();expect(a.ready(166000)&&a.target.isEmpty(),"confirmed connection clears pending state");
        System.out.println("PASS: "+count+" connection control assertions");
    }
}
