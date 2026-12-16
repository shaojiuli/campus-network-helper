package cn.campus.helper;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import android.view.*;
import org.json.*;
import java.util.*;

final class Devices {
    private final MainActivity a;
    private final LinearLayout list;
    private final TextView status,count;
    private final Button login;
    private final LinearLayout recovery;
    
    private final Handler h=new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private DevicePortal request;
    private AlertDialog dialog;
    private boolean active;
    private String owner="",ip="",pending="";
    private long next;
    private JSONArray live;
    private final Map<String,JSONArray> known=new LinkedHashMap<>();
    private final Set<String> online=new HashSet<>();
    Devices(MainActivity context,LinearLayout root){
        a=context;prefs=Store.prefs(a);
        LinearLayout card=Ui.card(a,root);
        LinearLayout heading=new LinearLayout(a);
        heading.setGravity(Gravity.CENTER_VERTICAL);heading.setBaselineAligned(false);
        card.setPadding(Ui.dp(a,16),Ui.dp(a,4),Ui.dp(a,16),Ui.dp(a,10));
        card.addView(heading);
        TextView title=Ui.sectionTitle(a,heading,"在线设备");title.setPadding(0,0,0,0);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        count=Ui.text(a,"",14,Ui.primary(a));heading.addView(count);
        status=Ui.text(a,"连接校园 Wi-Fi 后可查询",13,Ui.textMuted(a));card.addView(status);
        ImageButton refresh=new ImageButton(a);
        refresh.setImageResource(a.getResources().getIdentifier("ic_refresh","drawable",a.getPackageName()));
        refresh.setColorFilter(Ui.primary(a));
        refresh.setContentDescription("刷新在线设备");refresh.setTooltipText("刷新在线设备");
        android.util.TypedValue ripple=new android.util.TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,ripple,true);
        refresh.setBackgroundResource(ripple.resourceId);
        refresh.setPadding(0,0,0,0);
        LinearLayout.LayoutParams iconLp=new LinearLayout.LayoutParams(Ui.dp(a,48),Ui.dp(a,48));
        iconLp.rightMargin=-Ui.dp(a,10);heading.addView(refresh,iconLp);
        recovery=new LinearLayout(a);card.addView(recovery);recovery.setVisibility(View.GONE);
        LinearLayout row=recovery;
        login=Ui.button(a,"用已存账号登录",row,true);
        login.setTextSize(14);
        Button verify=Ui.button(a,"网页验证",row,false);
        for(Button b:new Button[]{login,verify}){
            b.setTextSize(13);b.setPadding(Ui.dp(a,3),0,Ui.dp(a,3),0);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,Ui.dp(a,44),b==login?1.8f:1f);
            lp.setMargins(0,Ui.dp(a,8),Ui.dp(a,5),Ui.dp(a,6));b.setLayoutParams(lp);
        }
        refresh.setOnClickListener(v->a.withWifiPermission(()->query(false,null)));
        login.setOnClickListener(v->{
            if(prefs.getString("user","").trim().isEmpty()||prefs.getString("secret","").isEmpty()){
                Toast.makeText(a,"请先在设置中保存校园网账号和密码",Toast.LENGTH_LONG).show();return;
            }
            a.withWifiPermission(()->query(false,null,true));
        });
        verify.setOnClickListener(v->a.withWifiPermission(()->query(true,null)));
        list=new LinearLayout(a);list.setOrientation(LinearLayout.VERTICAL);card.addView(list);
    }
    void resume(){
        
        String user=prefs.getString("user","").trim();
        if(!owner.equals(user)||!prefs.contains("devices."+user)){
            owner=user;known.clear();live=null;
            try{
                JSONObject obj=new JSONObject(prefs.getString("devices."+owner,"{}"));
                for(Iterator<String> it=obj.keys();it.hasNext();){
                    String k=it.next();known.put(k,obj.getJSONArray(k));
                }
            }catch(JSONException ignored){}
        }
        active=true;next=0;live=null;render();tick.run();
    }
    void pause(){
        active=false;h.removeCallbacksAndMessages(null);
        if(dialog==null&&request!=null&&pending.isEmpty()){request.close();request=null;}
    }
    void destroy(){
        pause();if(dialog!=null)dialog.dismiss();
        if(request!=null)request.close();
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            if(!active)return;
            String current=DevicePortal.local(a);
            if(!ip.equals(current)){
                ip=current;next=0;live=null;render();
            }
            if(request==null&&SystemClock.elapsedRealtime()>=next)query(false,null);
            h.postDelayed(this,4000);
        }
    };
    private void query(boolean interactive,JSONArray kick){query(interactive,kick,false);}
    private void query(boolean interactive,JSONArray kick,boolean once){
        if(request!=null){
            if(once||interactive)Toast.makeText(a,"上次请求还在进行，请稍候再点",Toast.LENGTH_SHORT).show();
            return;
        }
        if(kick!=null&&!ip.equals(DevicePortal.local(a))){
            Toast.makeText(a,"网络已变化，请刷新后重试",Toast.LENGTH_SHORT).show();return;
        }
        next=SystemClock.elapsedRealtime()+60000;
        ip=DevicePortal.local(a);
        recovery.setVisibility(View.GONE);
        status.setVisibility(View.VISIBLE);
        if(ip.isEmpty()){
            live=null;status.setText(DevicePortal.wifiOn(a)?"请连接配置的校园 Wi-Fi 并允许定位":"Wi-Fi 未开启");
            render();return;
        }
        status.setText(kick!=null?"核对连接并请求下线…":"正在查询自助站…");
        request=new DevicePortal(a);
        if(once){request.useSavedOnce();status.setText("正在检查会话，需要时使用已存账号登录…");}
        if(kick!=null){
            pending=kick.optString(0)+"|"+kick.optString(2);
            try{
                request.kick(kick,a::stopForDevice,(rows,msg)->{
                    request=null;status.setText(msg);
                    if(!msg.startsWith("已请求"))pending="";
                    Toast.makeText(a,msg,Toast.LENGTH_SHORT).show();
                    next=0;if(active)query(false,null);
                });
            }catch(JSONException e){pending="";request=null;status.setText("设备信息不完整");}
            return;
        }
        DevicePortal current=request;
        current.open(interactive,(rows,msg)->{
            request=null;
            if(dialog!=null){dialog.setOnDismissListener(null);dialog.dismiss();dialog=null;}
            live=rows;
            if(rows!=null){
                boolean remains=false;
                for(int i=0;i<rows.length();i++){
                    JSONArray d=rows.optJSONArray(i);known.put(key(d),d);
                    if(pending.equals(d.optString(0)+"|"+d.optString(2)))remains=true;
                }
                save();
                prefs.edit().putBoolean("uss_seen",true).putBoolean("uss_expired",false).apply();
                status.setVisibility(View.GONE);
                if(!pending.isEmpty())Toast.makeText(a,remains?"该连接仍在线，请稍后刷新":"已确认该连接下线",Toast.LENGTH_LONG).show();
                Reminders.checked(a,rows.length());
            }else {
                status.setText(msg+" · 状态未知");
                recovery.setVisibility(current.needsSignIn()?View.VISIBLE:View.GONE);
            }
            pending="";render();
        });
        if(interactive&&request!=null){
            FrameLayout panel=new FrameLayout(a);
            ProgressBar loading=new ProgressBar(a);
            panel.addView(request.web,new FrameLayout.LayoutParams(-1,(int)(a.getResources().getDisplayMetrics().heightPixels*.51)));
            panel.addView(loading,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
            request.web.setWebChromeClient(new android.webkit.WebChromeClient(){
                public void onProgressChanged(android.webkit.WebView w,int progress){
                    loading.setVisibility(progress>=95?View.GONE:View.VISIBLE);
                }
            });
            dialog=new AlertDialog.Builder(a).setTitle("学校网页验证")
                .setMessage("学校使用 HTTP，连接未加密。仅在可信校园网络操作。登录后将自动返回。")
                .setView(panel).setNegativeButton("关闭",null).create();
            dialog.setOnDismissListener(d->{
                dialog=null;
                if(request!=null){request.close();request=null;}
                next=0;
            });
            dialog.show();
            dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
            dialog.getWindow().setLayout(-1,-2);
        }
    }
    private String key(JSONArray d){return DeviceRules.key(d.optString(0),d.optString(1));}
    private String tag(String k){return "device."+owner+"."+k+".";}
    
    private boolean protect(String k){return prefs.getBoolean(tag(k)+"protect",true);}
    private void save(){prefs.edit().putString("devices."+owner,new JSONObject(known).toString()).apply();}
    private void render(){
        list.removeAllViews();online.clear();
        count.setText(live==null?"":live.length()+" 台在线");
        // Render each server session in order, including distinct sessions for one device.
        if(live!=null)for(int i=0;i<live.length();i++){
            JSONArray session=live.optJSONArray(i);
            online.add(key(session));
            renderRow(session,true);
        }
        for(Map.Entry<String,JSONArray> e:known.entrySet())
            if(!online.contains(e.getKey()))renderRow(e.getValue(),false);
    }
    private void renderRow(JSONArray d,boolean on){
            String k=key(d);
            boolean self=on&&ip.equals(d.optString(0));
            String name=prefs.getString(tag(k)+"name","");
            if(name.isEmpty())name=d.optString(3);
            String addr=d.optString(0);
            if(list.getChildCount()>0){
                View divider=new View(a);
                divider.setBackgroundColor(Ui.isDark(a)?0xFF38383D:0xFFE1E4EB);
                list.addView(divider,new LinearLayout.LayoutParams(-1,Math.max(1,Ui.dp(a,1))));
            }
            LinearLayout item=new LinearLayout(a);item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0,Ui.dp(a,8),0,Ui.dp(a,4));list.addView(item);
            LinearLayout head=new LinearLayout(a);head.setGravity(Gravity.CENTER_VERTICAL);head.setBaselineAligned(false);
            item.addView(head,new LinearLayout.LayoutParams(-2,-2));
            TextView labelName=Ui.text(a,name,15,on?Ui.textPrimary(a):Ui.textMuted(a));
            labelName.setTypeface(null,android.graphics.Typeface.BOLD);
            labelName.setSingleLine();labelName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            head.addView(labelName,new LinearLayout.LayoutParams(-2,-2,1));
            if(self)head.addView(chip("本机",true));
            if(protect(k))head.addView(chip("保护",on));
            TextView address=Ui.text(a,addr,13,on?Ui.textPrimary(a):Ui.textMuted(a));
            address.setSingleLine();address.setPadding(Ui.dp(a,6),0,Ui.dp(a,6),0);head.addView(address);
            head.addView(Ui.text(a,on?"在线":live==null?"未知":"离线",13,on?Ui.successText(a):Ui.textMuted(a)));
            head.setOnClickListener(v->edit(k,d));
            LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);item.addView(row);
            LinearLayout text=new LinearLayout(a);text.setOrientation(LinearLayout.VERTICAL);
            text.setPadding(0,Ui.dp(a,3),0,Ui.dp(a,3));
            row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            text.addView(Ui.text(a,(on?"上线时间  ":"上次上线  ")+d.optString(2),13,Ui.textMuted(a)));
            if(on)text.addView(Ui.text(a,d.optString(4)+" 分钟  ·  "+d.optString(5)+" M",12,Ui.textMuted(a)));
            text.setOnClickListener(v->edit(k,d));
            if(on){
                Button b=Ui.button(a,"下线",row,Ui.dangerBg(a),Ui.dangerText(a));
                b.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(a,72),Ui.dp(a,40)));
                String label=name;
                b.setOnClickListener(v->{
                    if(request!=null){Toast.makeText(a,"正在刷新，请稍候",Toast.LENGTH_SHORT).show();return;}
                    if(!protect(k)){query(false,d);return;}
                    new AlertDialog.Builder(a).setTitle("确认下线？")
                        .setMessage(label+"  "+addr+(self?"\n下线本机将先停止自动守护。":""))
                        .setPositiveButton("下线",(x,i)->query(false,d)).setNegativeButton("取消",null).show();
                });
            }
    }
    private TextView chip(String label,boolean on){
        TextView t=Ui.text(a,label,11,on?Ui.secondaryText(a):Ui.textMuted(a));
        t.setBackground(Ui.shape(a,on?Ui.secondaryBg(a):Ui.surfaceVariant(a),6));
        int x=Ui.dp(a,5),y=Ui.dp(a,2);
        t.setPadding(x,y,x,y);t.setSingleLine();
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);
        lp.leftMargin=Ui.dp(a,4);t.setLayoutParams(lp);
        return t;
    }
    private void edit(String k,JSONArray d){
        LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
        int p=Ui.dp(a,20);body.setPadding(p,p,p,0);
        EditText name=Ui.input(a,body,"设备备注",false);
        name.setText(prefs.getString(tag(k)+"name",""));
        CheckBox lock=new CheckBox(a);
        lock.setText("保护设备 · 下线前确认");lock.setChecked(protect(k));body.addView(lock);
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle(d.optString(0)).setView(body)
            .setNegativeButton("取消",null).setPositiveButton("保存",(x,i)->{
                prefs.edit().putString(tag(k)+"name",name.getText().toString().trim())
                    .putBoolean(tag(k)+"protect",lock.isChecked()).apply();
                render();
            });
        if(!online.contains(k))b.setNeutralButton("移除记录",(x,i)->{
            known.remove(k);save();prefs.edit().remove(tag(k)+"name").remove(tag(k)+"protect").apply();render();
        });
        b.show();
    }
}
