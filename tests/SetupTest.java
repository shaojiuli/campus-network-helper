package cn.campus.helper;
public final class SetupTest{
    private static int count=0;
    static void expect(boolean b,String s){if(!b)throw new AssertionError(s);count++;}
    public static void main(String[] args){
        expect(SetupValidation.validate("TUST",false,"",false,"","").isEmpty(),"campus-only setup needs no dorm configuration");
        expect(SetupValidation.validate("TUST",false,"",false,"TUST","bad").isEmpty(),"unused dorm fields do not block campus authentication");
        expect(SetupValidation.validate("TUST",false,"",true,"","").contains("宿舍"),"enabled dorm needs own SSID");
        expect(SetupValidation.validate("TUST",false,"",true,"room","short").contains("宿舍 Wi-Fi 连接密码"),"specific dorm password message");
        expect(SetupValidation.validate("TUST",false,"",true,"room","test12345").isEmpty(),"valid dual-network setup");
        expect(!SetupValidation.validate("TUST",true,"",false,"","").isEmpty(),"secured campus wireless still needs a wireless key");
        expect(!SetupValidation.validate("TUST",false,"",true,"TUST","test12345").isEmpty(),"enabled networks must have distinct SSIDs");
        System.out.println("PASS: "+count+" optional dorm setup assertions");
    }
}
