package local.ashui.checkin;

import android.app.*;
import android.content.*;
import android.os.*;
import android.webkit.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

public class Runner extends Service {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private WebView web;
    private PowerManager.WakeLock lock;
    private String label;
    private boolean finished;
    static boolean busy;
    private long started;
    public IBinder onBind(Intent i){return null;}
    static String read(InputStream stream)throws IOException{
        try(InputStream in=stream){
            byte[] buf=new byte[8192];int n;
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            while((n=in.read(buf))!=-1){
                if(out.size()+n>4*1024*1024)throw new IOException();
                out.write(buf,0,n);
            }
            return out.toString("UTF-8");
        }
    }
    public class Bridge {
        @JavascriptInterface public String settings(){
            try{
                return new JSONObject().put("ZEEKR_MODE",mode).put("ZEEKR_STEPS","10000-20000")
                    .put("ZEEKR_TOKEN",Alarm.prefs(Runner.this).getString("token",""))
                    .put("ZEEKR_NOTIFY","0").put("ZEEKR_POLL","0").toString();
            }catch(Exception e){return "{}";}
        }
        @JavascriptInterface public String http(String raw){
            HttpURLConnection h=null;
            try{
                JSONObject request=new JSONObject(raw);
                URL url=new URL(request.getString("url"));
                if(!"https".equals(url.getProtocol())||url.getPort()!=-1||url.getUserInfo()!=null)throw new IOException();
                boolean apple="itunes.apple.com".equals(url.getHost());
                if(!apple && !"api-gw-toc.zeekrlife.com".equals(url.getHost()))throw new IOException();
                h=(HttpURLConnection)url.openConnection();
                h.setInstanceFollowRedirects(false);
                h.setUseCaches(false);
                h.setConnectTimeout(8000);
                h.setReadTimeout(Math.min(20000,request.getInt("timeoutMs")));
                h.setRequestMethod(request.getString("method"));
                JSONObject headers=request.getJSONObject("headers");
                java.util.Iterator<String> names=headers.keys();
                while(!apple && names.hasNext()){
                    String k=names.next();
                    h.setRequestProperty(k,headers.getString(k));
                }
                if(!request.isNull("body")&&!apple){
                    h.setDoOutput(true);
                    try(OutputStream out=h.getOutputStream()){out.write(request.getString("body").getBytes(StandardCharsets.UTF_8));}
                }
                int code=h.getResponseCode();
                InputStream in=code>=400?h.getErrorStream():h.getInputStream();
                return new JSONObject().put("status",code).put("body",in==null?"":read(in)).toString();
            }catch(Exception e){return "null";}
            finally{if(h!=null)h.disconnect();}
        }
        @JavascriptInterface public void line(String message){
            handler.post(()->History.append(Runner.this,started,message,false));
        }
        @JavascriptInterface public void done(String result){handler.post(()->finishRun(result));}
    }
    String mode;
    private void finishRun(String result){
        if(finished)return;
        finished=true;
        History.append(this,started,result,true);
        Alarm.log(this,label+"  "+result.substring(0,Math.min(result.length(),180)));
        stopSelf();
    }
    public int onStartCommand(Intent intent,int flags,int startId){
        if(busy){
            Alarm.log(this,"已有任务执行中，跳过重复请求");
            return START_NOT_STICKY;
        }
        int id=intent.getIntExtra("id",6);
        History.recover(this);
        busy=true;
        started=History.begin(this,id,intent.getBooleanExtra("manual",false));
        mode=(id<6&&id%2==0)?"all":"claim";
        label=id==6?"测试补领":Alarm.TIMES[id]+("all".equals(mode)?" 签到":" 补领");
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("jobs","任务执行",NotificationManager.IMPORTANCE_LOW));
        startForeground(1,new Notification.Builder(this,"jobs").setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle("极氪签到").setContentText(label+"执行中").build());
        lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"checkin:run");
        lock.acquire(250000L);
        Alarm.log(this,label+"  已启动");
        handler.postDelayed(()->finishRun("执行超时"),240000);
        try{
            String source=read(getAssets().open("core.js"));
            web=new WebView(this);
            WebSettings settings=web.getSettings();
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setBlockNetworkLoads(true);
            settings.setJavaScriptEnabled(true);
            web.addJavascriptInterface(new Bridge(),"Native");
            web.setWebViewClient(new WebViewClient(){
                public void onPageFinished(WebView view,String url){
                    if("about:blank".equals(url))view.evaluateJavascript(source,null);
                }
                public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){return true;}
            });
            web.loadUrl("about:blank");
        }catch(Exception e){finishRun("运行环境异常 "+e.getClass().getSimpleName());}
        return START_NOT_STICKY;
    }
    public void onDestroy(){
        busy=false;
        if(!finished)History.append(this,started,"执行中断",true);
        handler.removeCallbacksAndMessages(null);
        if(web!=null)web.destroy();
        if(lock!=null&&lock.isHeld())lock.release();
        super.onDestroy();
    }
}
