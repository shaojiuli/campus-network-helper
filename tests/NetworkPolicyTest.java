package cn.campus.helper;
public final class NetworkPolicyTest {
    private static int count=0;
    static void expect(boolean b,String s) {if(!b) throw new AssertionError(s);count++;}
    public static void main(String[] args) {
        String d="EXAMPLE_DORM_WIFI";
        expect(d.equals("EXAMPLE_DORM_WIFI"),"example SSID");
        expect(NetworkPolicy.target(d,"\"EXAMPLE_DORM_WIFI\""),"Android quoted SSID");
        expect(!NetworkPolicy.target(d,"EXAMPLE_DORM"),"do not confuse 2.4GHz network");
        expect(!NetworkPolicy.target(d,"EXAMPLE_NEIGHBOR"),"do not match neighbour");
        expect(!NetworkPolicy.target(d,"example_dorm_wifi"),"SSID is case sensitive");
        expect(!NetworkPolicy.target("","<unknown ssid>"),"redacted identity not a match");
        expect(NetworkPolicy.campus("TUST")&&NetworkPolicy.campus("tust"),"campus fallback");
        expect(!NetworkPolicy.campus(d),"dorm SSID differs from TUST");
        expect(NetworkPolicy.fresh(240000,210000000),"fresh scan");
        expect(!NetworkPolicy.fresh(240000,10000000),"reject stale scan");
        expect(!NetworkPolicy.fresh(240000,250000000),"reject future scan");
        expect(NetworkPolicy.validPassword("test12345"),"normal WPA password");
        expect(!NetworkPolicy.validPassword("short"),"short password");
        expect(!NetworkPolicy.validPassword(null),"missing password");
        System.out.println("PASS: "+count+" Wi-Fi policy assertions");
    }
}
