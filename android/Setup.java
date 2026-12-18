package local.ashui.checkin;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;

public class Setup extends ContentProvider {
    static void shell(){
        if(Binder.getCallingUid()!=2000) throw new SecurityException("USB shell only");
    }
    static void save(Context c,String raw){
        Matcher m=Pattern.compile("eyJ[\\w-]+\\.[\\w-]+\\.[\\w-]+").matcher(raw);
        if(!m.find())throw new IllegalArgumentException();
        String jwt=m.group();
        if(m.find())throw new IllegalArgumentException();
        try{
            String json=new String(android.util.Base64.decode(jwt.split("\\.")[1],android.util.Base64.URL_SAFE),StandardCharsets.UTF_8);
            if(new org.json.JSONObject(json).getLong("exp")<=System.currentTimeMillis()/1000)throw new IllegalArgumentException();
        }catch(Exception e){throw new IllegalArgumentException();}
        Alarm.prefs(c).edit().putString("token","Bearer "+jwt).commit();
        Alarm.log(c,"已更新账号");
    }
    public ParcelFileDescriptor openFile(Uri u,String mode) throws FileNotFoundException {
        shell();
        if(!"/token".equals(u.getPath())||!mode.startsWith("w"))throw new FileNotFoundException();
        try{
            ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createPipe();
            new Thread(()->{
                try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(pipe[0])){
                    ByteArrayOutputStream data=new ByteArrayOutputStream();
                    byte[] buf=new byte[4096]; int n;
                    while((n=in.read(buf))!=-1){
                        if(data.size()+n>32768)throw new IOException();
                        data.write(buf,0,n);
                    }
                    save(getContext(),data.toString("UTF-8"));
                }catch(Exception e){Alarm.log(getContext(),"导入失败，请检查 Token");}
            }).start();
            return pipe[1];
        }catch(IOException e){throw new FileNotFoundException();}
    }
    public Bundle call(String method,String arg,Bundle extras){
        shell();
        long binder=Binder.clearCallingIdentity();
        try{
            Context c=getContext();
            switch(method){
                case "enable":Alarm.enable(c,true);break;
                case "disable":Alarm.enable(c,false);break;
                case "test":Alarm.set(c,6,System.currentTimeMillis()+20000);Alarm.log(c,"20 秒后测试补领");break;
                case "status":break;
                default:throw new IllegalArgumentException();
            }
            Bundle b=new Bundle(); b.putString("status",Alarm.status(c));return b;
        }finally{Binder.restoreCallingIdentity(binder);}
    }
    public boolean onCreate(){return true;}
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
    public String getType(Uri u){return null;}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){return 0;}
    public int delete(Uri u,String s,String[] a){return 0;}
}
