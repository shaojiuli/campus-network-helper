package cn.campus.helper;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.text.SimpleDateFormat;
import java.util.*;

final class Store {
    static android.content.SharedPreferences prefs(Context c) { return c.getSharedPreferences("campus",Context.MODE_PRIVATE); }
    private static javax.crypto.SecretKey key() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore"); store.load(null);
        if(!store.containsAlias("campus.password")) {
            KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder("campus.password",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            generator.generateKey();
        }
        return (javax.crypto.SecretKey)store.getKey("campus.password",null);
    }
    static void save(Context c,String user,String pass,int carrier,boolean awake) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE,key());
        String payload=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(cipher.doFinal(pass.getBytes("UTF-8")),Base64.NO_WRAP);
        if(!prefs(c).edit().putString("user",user).putString("secret",payload).putInt("carrier",carrier).putBoolean("awake",awake).commit()) throw new Exception("无法保存设置");
    }
    static String password(Context c) throws Exception { return secret(c,"secret"); }
    static String secret(Context c,String name) throws Exception {
        String saved=prefs(c).getString(name,""); if(saved.isEmpty()) return "";
        String[] parts=saved.split(":");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),"UTF-8");
    }
    static void saveDorm(Context c,String ssid,String pass,int security,boolean enabled) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE,key());
        String payload=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(cipher.doFinal(pass.getBytes("UTF-8")),Base64.NO_WRAP);
        if(!prefs(c).edit().putString("dorm_ssid",ssid).putString("dorm_secret",payload).putInt("dorm_security",security).putBoolean("dorm_enabled",enabled).commit()) throw new Exception("无法保存宿舍网设置");
    }
    static void saveCampusWifi(Context c,String ssid,String pass,boolean secured) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        String payload=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(cipher.doFinal(pass.getBytes("UTF-8")),Base64.NO_WRAP);
        if(!prefs(c).edit().putString("campus_ssid",ssid).putString("campus_wifi_secret",payload).putBoolean("campus_secured",secured).commit())throw new Exception("无法保存校园 Wi-Fi 设置");
    }
    static synchronized void report(Context c,String message) {
        String line=new SimpleDateFormat("MM-dd HH:mm:ss",Locale.CHINA).format(new Date())+"  "+message;
        String previous=prefs(c).getString("history","");
        String[] lines=(line+"\n"+previous).split("\n");
        StringBuilder text=new StringBuilder(); for(int i=0;i<Math.min(80,lines.length);i++) text.append(lines[i]).append('\n');
        prefs(c).edit().putString("status",message).putString("history",text.toString()).putLong("updated",System.currentTimeMillis()).apply();
    }
}
