package local.ashui.checkin;

import android.app.*;
import android.content.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

public class Alarm extends BroadcastReceiver {
    static final String[] TIMES={"00:01","00:10","08:10","08:20","21:30","21:40"};
    static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
    static String label(int i){
        return i==6?"测试补领":new String[]{"凌晨","早间","晚间"}[i/2]+(i%2==0?"签到":"补领");
    }
    static boolean selected(Context c,int i){return prefs(c).getBoolean("slot"+i,true);}
    static SharedPreferences prefs(Context c){ return c.getSharedPreferences("checkin",0); }
    static String stamp(long time){
        return Instant.ofEpochMilli(time).atZone(ZONE).format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss"));
    }
    static synchronized void log(Context c,String message){
        SharedPreferences p=prefs(c);
        String history=stamp(System.currentTimeMillis())+"  "+message+"\n"+p.getString("log","");
        p.edit().putString("log",history.substring(0,Math.min(4000,history.length()))).commit();
        c.sendBroadcast(new Intent("local.ashui.checkin.STATUS").setPackage(c.getPackageName()));
    }
    static PendingIntent pending(Context c,int i){
        return PendingIntent.getBroadcast(c,i,new Intent(c,Alarm.class).setAction("slot").putExtra("id",i),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static void set(Context c,int i,long time){
        AlarmManager a=c.getSystemService(AlarmManager.class);
        if(android.os.Build.VERSION.SDK_INT>=31 && !a.canScheduleExactAlarms())
            a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,time,pending(c,i));
        else a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,time,pending(c,i));
    }
    static void schedule(Context c,int i){
        ZonedDateTime now=ZonedDateTime.now(ZONE);
        ZonedDateTime target=now.with(LocalTime.parse(TIMES[i]));
        if(!target.isAfter(now)) target=target.plusDays(1);
        int max=prefs(c).getInt("delay",88);
        long time=target.plusSeconds(max==0?0:ThreadLocalRandom.current().nextInt(1,max+1)).toInstant().toEpochMilli();
        set(c,i,time);
        prefs(c).edit().putLong("time"+i,time).commit();
    }
    static void refresh(Context c){
        for(int i=0;i<TIMES.length;i++){
            if(prefs(c).getBoolean("enabled",false)&&selected(c,i)) schedule(c,i);
            else c.getSystemService(AlarmManager.class).cancel(pending(c,i));
        }
    }
    static void enable(Context c,boolean on){
        if(on && !prefs(c).contains("token")) throw new IllegalStateException("请先设置 Token");
        prefs(c).edit().putBoolean("enabled",on).commit();
        refresh(c);
        log(c,on?"已启用六场定时":"定时已暂停");
    }
    static String status(Context c){
        SharedPreferences p=prefs(c);
        boolean on=p.getBoolean("enabled",false);
        StringBuilder s=new StringBuilder(on?"运行中":"已暂停");
        s.append(p.contains("token")?"  ·  已配置账号":"  ·  未配置账号");
        if(android.os.Build.VERSION.SDK_INT>=31 && !c.getSystemService(AlarmManager.class).canScheduleExactAlarms())
            s.append("\n需允许「闹钟和提醒」以准时执行");
        for(int i=0;i<TIMES.length;i++){
            s.append("\n").append(TIMES[i]).append(i%2==0?"   签到":"   补领");
            if(!selected(c,i))s.append(" 已关闭");
            else if(on) s.append("     ").append(stamp(p.getLong("time"+i,0)));
        }
        return s+"\n\n最近记录\n"+p.getString("log","");
    }
    public void onReceive(Context c,Intent intent){
        if(!"slot".equals(intent.getAction())){refresh(c);return;}
        int i=intent.getIntExtra("id",-1);
        if(i>=0 && i<6){
            if(!prefs(c).getBoolean("enabled",false)||!selected(c,i))return;
            long due=prefs(c).getLong("time"+i,0);
            if(due>System.currentTimeMillis()+2000)return;
            schedule(c,i);
            if(System.currentTimeMillis()-due>30*60000L){log(c,TIMES[i]+" 超时跳过");return;}
        }else if(i!=6)return;
        try{c.startForegroundService(new Intent(c,Runner.class).putExtra("id",i));}
        catch(RuntimeException e){log(c,"后台启动失败 "+e.getClass().getSimpleName());}
    }
}
