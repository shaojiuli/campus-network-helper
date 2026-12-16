package cn.campus.helper;
public final class PriorityTest{
    private static int count=0;
    static void expect(boolean b,String s){if(!b)throw new AssertionError(s);count++;}
    static String select(boolean preferred,boolean configured,boolean dorm,boolean campus){return NetworkPolicy.select(preferred,configured,dorm,campus,"TUST","room");}
    public static void main(String[] args){
        expect(select(false,true,true,true).equals("TUST"),"campus preference with both visible");
        expect(select(true,true,true,true).equals("room"),"dorm preference with both visible");
        expect(select(false,true,true,false).equals("room"),"campus preferred but absent: configured dorm fallback");
        expect(select(true,true,false,true).equals("TUST"),"dorm preferred but absent: campus fallback");
        expect(select(false,false,true,true).equals("TUST"),"missing dorm password does not block campus");
        expect(select(false,false,true,false).isEmpty(),"no attempt to join unconfigured dorm");
        expect(select(true,true,false,false).isEmpty(),"no visible network");
        expect(SetupValidation.validate("TUST",false,"",false,"","").isEmpty(),"campus preference needs no dorm secret");
        expect(!SetupValidation.validate("TUST",false,"",true,"room","").isEmpty(),"dorm preference needs dorm secret");
        System.out.println("PASS: "+count+" selectable network priority assertions");
    }
}
