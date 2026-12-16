package cn.campus.helper;
import java.nio.charset.StandardCharsets;
public final class SetupValidation{
    private static boolean name(String s){return s!=null&&!s.isEmpty()&&s.getBytes(StandardCharsets.UTF_8).length<=32;}
    public static String validate(String campus,boolean campusSecured,String campusKey,boolean dormEnabled,String dorm,String dormKey){
        if(!name(campus))return "请填写校园 Wi-Fi 名称（默认 TUST）";
        if(campusSecured&&!NetworkPolicy.validPassword(campusKey))return "校园 Wi-Fi 连接密码需为8至63位；若TUST是开放网络，请关闭“连接本身需要密码”";
        if(!dormEnabled)return "";
        if(!name(dorm))return "选择宿舍 Wi-Fi 优先后，请填写你自己的宿舍 Wi-Fi 名称";
        if(campus.equals(dorm))return "校园 Wi-Fi 与宿舍 Wi-Fi 名称不能相同";
        if(!NetworkPolicy.validPassword(dormKey))return "宿舍 Wi-Fi 连接密码需为8至63位，与上方校园网认证密码分开；只用TUST请选择校园 Wi-Fi 优先";
        return "";
    }
    public static String validateAny(String campus,boolean campusSecured,String campusKey,String dorm,String dormKey){
        boolean hasCampus=campus!=null&&!campus.trim().isEmpty();
        boolean hasDorm=dorm!=null&&!dorm.trim().isEmpty();
        if(!hasCampus&&!hasDorm)return "请至少填写校园 Wi-Fi 或宿舍 Wi-Fi 之一的名称";
        if(hasCampus){
            if(!name(campus.trim()))return "校园 Wi-Fi 名称长度不能超过 32 字节";
            if(campusSecured&&!NetworkPolicy.validPassword(campusKey))return "校园 Wi-Fi 连接密码需为 8 至 63 位；若为开放网络，请关闭“需要连接密码”";
        }
        if(hasDorm){
            if(!name(dorm.trim()))return "宿舍 Wi-Fi 名称长度不能超过 32 字节";
            if(!NetworkPolicy.validPassword(dormKey))return "宿舍 Wi-Fi 连接密码需为 8 至 63 位（与校园网账号密码分开）";
        }
        if(hasCampus&&hasDorm&&campus.trim().equals(dorm.trim()))return "校园 Wi-Fi 与宿舍 Wi-Fi 名称不能相同";
        return "";
    }
}
