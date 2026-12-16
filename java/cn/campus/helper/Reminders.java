package cn.campus.helper;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.widget.*;
import android.text.InputType;
import java.util.*;

public final class Reminders extends JobService {
    static final int OFF=710, SLOT=711;
    static final String CHANNEL="network_reminders";
    private final Map<Integer,DevicePortal> jobs=new HashMap<>();
    static String key(int id){return "remind."+id;}
    static int interval(Context c,int id){return Store.prefs(c).getInt(key(id)+".mins",id==OFF?240:60);}
    static boolean enabled(Context c,int id){return Store.prefs(c).getBoolean(key(id),true);}
    static void schedule(Context c){
        JobScheduler js=c.getSystemService(JobScheduler.class);
        for(int id:new int[]{OFF,SLOT}){
            long ms=interval(c,id)*60000L;
            JobInfo old=js.getPendingJob(id);
            if(!enabled(c,id)){js.cancel(id);c.getSystemService(NotificationManager.class).cancel(id);continue;}
            if(old!=null&&old.getIntervalMillis()==ms)continue;
            js.schedule(new JobInfo.Builder(id,new ComponentName(c,Reminders.class)).setPersisted(true).setPeriodic(ms).build());
        }
    }
    static void settings(Activity a,LinearLayout root){
        LinearLayout card=Ui.card(a,root);Ui.sectionTitle(a,card,"网络提醒");
        Switch off=new Switch(a),slot=new Switch(a);
        off.setText("Wi-Fi 未开启时提醒");off.setChecked(enabled(a,OFF));card.addView(off);
        EditText x=Ui.input(a,card,"未开启提醒间隔（分钟）",false);
        slot.setText("仅 1 台在线时提醒可连接");slot.setChecked(enabled(a,SLOT));card.addView(slot);
        EditText y=Ui.input(a,card,"设备检查间隔（分钟）",false);
        x.setInputType(InputType.TYPE_CLASS_NUMBER);y.setInputType(InputType.TYPE_CLASS_NUMBER);
        x.setText(""+interval(a,OFF));y.setText(""+interval(a,SLOT));
        card.addView(Ui.text(a,"最短 15 分钟。独立于自动守护，系统省电可能延迟。设备检查需要有效的自助站登录。",12,Ui.textMuted(a)));
        Ui.button(a,"保存提醒设置",card,true).setOnClickListener(v->{
            try{
                int offM=Integer.parseInt(x.getText().toString()),slotM=Integer.parseInt(y.getText().toString());
                if(offM<15||slotM<15||offM>10080||slotM>10080)throw new NumberFormatException();
                Store.prefs(a).edit().putBoolean(key(OFF),off.isChecked()).putBoolean(key(SLOT),slot.isChecked())
                    .putInt(key(OFF)+".mins",offM).putInt(key(SLOT)+".mins",slotM).apply();
                schedule(a);
                if((off.isChecked()||slot.isChecked())&&!a.getSystemService(NotificationManager.class).areNotificationsEnabled()){
                    a.startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,a.getPackageName()));
                }
                Toast.makeText(a,"提醒设置已保存",Toast.LENGTH_SHORT).show();
            }catch(NumberFormatException e){Toast.makeText(a,"请输入 15～10080 分钟",Toast.LENGTH_SHORT).show();}
        });
    }
    static void checked(Context c,int count){
        if(DeviceRules.free(count,true))send(c,SLOT,"仅 1 台设备在线，可以连接校园网");
        else c.getSystemService(NotificationManager.class).cancel(SLOT);
    }
    static void send(Context c,int id,String text){
        SharedPreferences p=Store.prefs(c);
        long now=System.currentTimeMillis();
        if(!enabled(c,id)||!DeviceRules.due(now,p.getLong(key(id)+".last",0),interval(c,id)))return;
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(!nm.areNotificationsEnabled())return;
        PendingIntent open=PendingIntent.getActivity(c,id,new Intent(c,MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        nm.notify(id,new Notification.Builder(c,CHANNEL).setContentTitle("校园网助手")
            .setSmallIcon(c.getApplicationInfo().icon).setContentText(text).setAutoCancel(true).setContentIntent(open).build());
        p.edit().putLong(key(id)+".last",now).apply();
    }
    static void init(Context c){
        c.getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel(CHANNEL,"网络提醒",NotificationManager.IMPORTANCE_DEFAULT));
        schedule(c);
    }
    public boolean onStartJob(JobParameters p){
        int id=p.getJobId();
        if(!enabled(this,id))return false;
        if(id==OFF){
            if(!DevicePortal.wifiOn(this))send(this,id,"Wi-Fi 尚未开启，点击查看校园网");
            else getSystemService(NotificationManager.class).cancel(id);
            return false;
        }
        if(DevicePortal.local(this).isEmpty())return false;
        DevicePortal portal=new DevicePortal(this);jobs.put(id,portal);
        new android.os.Handler(getMainLooper()).post(()->{
            if(jobs.get(id)!=portal)return;
            portal.open(false,(rows,msg)->{
                if(jobs.remove(id)!=portal)return;
                if(rows!=null)checked(this,rows.length());
                else if(DevicePortal.LOGIN.equals(msg)||DevicePortal.MANUAL.equals(msg)){
                    getSystemService(NotificationManager.class).cancel(id);
                    if((DevicePortal.MANUAL.equals(msg)||Store.prefs(this).getBoolean("uss_seen",false))&&!Store.prefs(this).getBoolean("uss_expired",false)){
                        send(this,id,"自助站登录已过期，点击重新登录以恢复设备检查");
                        Store.prefs(this).edit().putBoolean("uss_expired",true).apply();
                    }
                }
                jobFinished(p,false);
            });
        });
        return true;
    }
    public boolean onStopJob(JobParameters p){
        DevicePortal portal=jobs.remove(p.getJobId());if(portal!=null)portal.close();return false;
    }
}
