package cn.campus.helper;

import java.net.URLEncoder;

final class UssForm {
    static final String INSPECT="(function(){"+
        "let f=document.querySelector('form[method=\"post\"]'),code=document.getElementById('randomDiv');"+
        "if(!f||!code||!f.querySelector('#account[name=account]')||!f.querySelector('#password[name=password]'))return null;"+
        "let u=new URL(f.action);if(u.origin!==location.origin||u.pathname.split(';')[0]!='/login/verify')return null;"+
        "if(!code.classList.contains('hide')||getComputedStyle(code).display!=='none')return 'manual';"+
        "let h=f.querySelector('input[type=hidden][name=checkcode]');return h&&/^\\d{1,12}$/.test(h.value)?h.value:null;})()";
    static byte[] body(String user,String password,String token) throws Exception{
        if(user.isEmpty()||password.isEmpty()||!token.matches("[0-9]{1,12}"))throw new IllegalArgumentException();
        return ("foo=&bar=&checkcode="+token+"&account="+URLEncoder.encode(user,"UTF-8")+
            "&password="+URLEncoder.encode(password,"UTF-8")+"&code=").getBytes("UTF-8");
    }
    static boolean allowed(boolean once,boolean enabled,boolean paused,long last,long now){
        if(once)return last==0||now-last>=15000L;
        return eligible(enabled,paused,last,now);
    }
    static boolean eligible(boolean enabled,boolean paused,long last,long now){
        return enabled&&!paused&&(last==0||now-last>=300000L);
    }
}
