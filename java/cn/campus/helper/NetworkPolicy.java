package cn.campus.helper;

/** Pure decision logic: exact SSID, fresh scans, no signal-based guessing. */
public final class NetworkPolicy {
    public static final String DEFAULT_DORM="";
    public static String normalize(String ssid) {
        if(ssid==null || ssid.equals("<unknown ssid>")) return "";
        if(ssid.length()>=2&&ssid.startsWith("\"")&&ssid.endsWith("\"")) return ssid.substring(1,ssid.length()-1);
        return ssid;
    }
    public static boolean target(String desired,String actual) { return !desired.isEmpty()&&desired.equals(normalize(actual)); }
    public static boolean campus(String ssid) { return "TUST".equalsIgnoreCase(normalize(ssid)); }
    public static boolean authenticate(String current,String campus,String dorm) {return target(campus,current)||target(dorm,current);}
    public static String preferred(boolean dormEnabled,boolean dormVisible,boolean campusVisible,String campus,String dorm) {
        if(dormEnabled&&dormVisible)return dorm;
        return campusVisible?campus:"";
    }
    public static String select(boolean preferDorm,boolean dormConfigured,boolean dormVisible,boolean campusVisible,String campus,String dorm){
        if(preferDorm&&dormConfigured&&dormVisible)return dorm;
        if(campusVisible)return campus;
        return dormConfigured&&dormVisible?dorm:"";
    }
    public static boolean fresh(long nowMillis,long scanMicros) { long age=nowMillis-scanMicros/1000; return age>=0&&age<=45000; }
    public static boolean validPassword(String pass) { return pass!=null&&pass.length()>=8&&pass.length()<=63&&pass.matches("[\\x20-\\x7e]+"); }
    public static int savedProfile(int[] ids,String[] types,String observed,int currentId){
        int best=-1,score=-1;
        for(int i=0;i<ids.length;i++){
            int candidate=(!observed.isEmpty()&&observed.equals(types[i])?10:0)+(ids[i]==currentId?1:0);
            if(candidate>score){score=candidate;best=ids[i];}
        }
        return best;
    }
}
