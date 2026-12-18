package local.ashui.checkin;

import android.content.*;
import org.json.*;
import java.util.regex.Pattern;

final class History {
    static final int LIMIT=60;
    static final Pattern PRIVATE=Pattern.compile("(?i)(?:Bearer\\s+)?eyJ[\\w-]+\\.[\\w-]+\\.[\\w-]+|\\b\\d{10,}\\b");
    static JSONArray read(Context c){
        try{return new JSONArray(Alarm.prefs(c).getString("history","[]"));}
        catch(JSONException e){return new JSONArray();}
    }
    static void save(Context c,JSONArray a){
        Alarm.prefs(c).edit().putString("history",a.toString()).apply();
        c.sendBroadcast(new Intent("local.ashui.checkin.STATUS").setPackage(c.getPackageName()));
    }
    static synchronized long begin(Context c,int id,boolean manual){
        try{
            JSONArray a=read(c);
            long time=System.currentTimeMillis();
            JSONObject r=new JSONObject().put("id",id).put("manual",manual).put("start",time)
                .put("lines","").put("result","执行中");
            a.put(r);
            while(a.length()>LIMIT)a.remove(0);
            save(c,a);
            return time;
        }catch(JSONException e){throw new IllegalStateException(e);}
    }
    static synchronized void append(Context c,long start,String message,boolean done){
        try{
            JSONArray a=read(c);
            JSONObject r=a.optJSONObject(a.length()-1);
            if(r==null||r.optLong("start")!=start||r.has("end"))return;
            String safe=PRIVATE.matcher(message).replaceAll("***").replaceAll("[\\r\\n]+"," ");
            long now=System.currentTimeMillis();
            String lines=r.optString("lines")+Alarm.stamp(now).substring(6)+"  "+safe.substring(0,Math.min(400,safe.length()))+"\n";
            r.put("lines",lines.substring(Math.max(0,lines.length()-8500)));
            if(done)r.put("result",safe).put("end",now);
            save(c,a);
        }catch(JSONException e){throw new IllegalStateException(e);}
    }
    static JSONObject latest(Context c,int id){
        JSONArray a=read(c);
        for(int i=a.length()-1;i>=0;i--){
            JSONObject r=a.optJSONObject(i);
            if(id<0||r.optInt("id")==id)return r;
        }
        return null;
    }
    static void recover(Context c){
        JSONObject r=latest(c,-1);
        if(r!=null&&!r.has("end")&&!Runner.busy)append(c,r.optLong("start"),"上次执行中断",true);
    }
}
