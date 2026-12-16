package cn.campus.helper;
public class DeviceRulesTest {
    public static void main(String[] args){
        if(args.length>0){System.out.print(DeviceRules.SCRIPT);return;}
        assert DeviceRules.key("10.1.1.1","02-11-22-33-44-55").equals(DeviceRules.key("10.1.1.2","02:11:22:33:44:55"));
        assert !DeviceRules.key("10.1.1.1","").equals(DeviceRules.key("10.1.1.2",""));
        assert DeviceRules.free(1,true)&&!DeviceRules.free(1,false)&&!DeviceRules.free(2,true)&&!DeviceRules.free(0,true);
        assert DeviceRules.due(3601000L,1000L,60)&&!DeviceRules.due(3600999L,1000L,60);
        assert DeviceRules.due(14401000L,1000L,240)&&!DeviceRules.due(14400999L,1000L,240);
        System.out.println("Device rules passed");
    }
}
