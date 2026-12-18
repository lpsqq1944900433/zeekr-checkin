package local.ashui.checkin;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import android.view.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import org.json.*;

public class Main extends Activity {
    static final int INK=0xff142e36, SUB=0xff526a74, BG=0xfff2f6f6, GREEN=0xff006b5b,
        MINT=0xffdcf4eb, WHITE=0xffffffff, RED=0xffad3c24, BLUE=0xff365da0;
    LinearLayout page,nav;
    ScrollView scroll;
    int tab=0, filter=-1;
    long detail=-1;
    final BroadcastReceiver updates=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){render();}
    };
    SharedPreferences prefs(){return Alarm.prefs(this);}
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void bg(View v,int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));v.setBackground(d);
    }
    LinearLayout box(LinearLayout parent,boolean row){
        LinearLayout b=new LinearLayout(this);b.setOrientation(row?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(row)b.setGravity(Gravity.CENTER_VERTICAL);
        if(parent!=null)parent.addView(b,new LinearLayout.LayoutParams(-1,-2));
        return b;
    }
    void gap(LinearLayout parent,int n){parent.addView(new Space(this),dp(n),dp(n));}
    void flex(View v){v.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));}
    LinearLayout card(int color){
        LinearLayout b=box(page,false);bg(b,color,19);pad(b,16,15);return b;
    }
    TextView text(LinearLayout b,String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setIncludeFontPadding(false);t.setLineSpacing(dp(3),1);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        b.addView(t,new LinearLayout.LayoutParams(-2,-2));return t;
    }
    TextView action(LinearLayout b,String label,int color,int fill,View.OnClickListener listener){
        TextView t=text(b,label,14,color,true);t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(42));pad(t,13,8);bg(t,fill,13);t.setOnClickListener(listener);
        t.setForeground(getDrawable(android.R.drawable.list_selector_background));return t;
    }
    void section(String title){gap(page,20);text(page,title,17,INK,true);gap(page,10);}
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    void go(int t){tab=t;detail=-1;filter=-1;render();scroll.scrollTo(0,0);}
    public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout root=box(null,false);root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;
        });
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        page=box(null,false);pad(page,17,18);scroll.addView(page);
        nav=box(root,true);nav.setBackgroundColor(WHITE);pad(nav,12,8);
        setContentView(root);
        History.recover(this);
    }
    void render(){
        page.removeAllViews();nav.removeAllViews();
        String[] titles={"定时任务","执行日志","设置"};
        for(int i=0;i<3;i++){
            final int index=i;
            flex(action(nav,titles[i],i==tab?GREEN:SUB,i==tab?MINT:WHITE,v->go(index)));
        }
        LinearLayout header=box(page,true);
        flex(text(header,tab==0?"极氪签到":titles[tab],26,INK,true));
        if(tab==0)text(header,"北京时间",13,SUB,false);
        gap(page,15);
        if(tab==0)tasks();else if(tab==1)logs();else settings();
        gap(page,16);
    }
    void tasks(){
        boolean on=prefs().getBoolean("enabled",false);
        long next=Long.MAX_VALUE;int slot=-1,count=0;
        for(int i=0;i<6;i++)if(Alarm.selected(this,i)){
            count++;
            long time=prefs().getLong("time"+i,Long.MAX_VALUE);
            if(time<next){next=time;slot=i;}
        }
        LinearLayout hero=card(INK),row=box(hero,true);
        flex(text(row,on?"●  定时已启用  ·  "+count+" / 6":"定时已暂停",14,0xff96ecd2,true));
        action(row,on?"全部暂停":"启用定时",WHITE,0xff30505a,v->{
            if(!on&&!prefs().contains("token")){toast("请先在设置中更新 Token");return;}
            Alarm.enable(this,!on);render();
        });
        gap(hero,8);
        text(hero,on&&slot>=0?Alarm.stamp(next).substring(6):"— — : — —",33,WHITE,true);
        text(hero,on&&slot>=0?"下次执行  ·  "+Alarm.label(slot)+"   "+Alarm.stamp(next).substring(0,5):
            "仍可手动运行单条任务",14,0xffc3d9df,false);
        gap(page,14);
        text(page,"补领会查询当前全部待领奖励，不会重跑签到。",13,SUB,false);
        for(int i=0;i<6;i++){
            final int id=i;
            boolean selected=Alarm.selected(this,i);
            gap(page,11);
            LinearLayout c=card(WHITE),top=box(c,true);
            TextView clock=text(top,Alarm.TIMES[i],20,INK,true);
            clock.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            gap(top,12);
            flex(text(top,Alarm.label(i),16,i%2==0?GREEN:BLUE,true));
            Switch sw=new Switch(this);sw.setContentDescription(Alarm.label(i)+"自动执行");
            sw.setChecked(selected);top.addView(sw);
            sw.setOnCheckedChangeListener((button,checked)->{
                prefs().edit().putBoolean("slot"+id,checked).commit();
                if(checked&&prefs().getBoolean("enabled",false))Alarm.schedule(this,id);
                else getSystemService(AlarmManager.class).cancel(Alarm.pending(this,id));
                Alarm.log(this,Alarm.label(id)+(checked?" 已选中":" 已关闭"));render();
            });
            gap(c,5);
            JSONObject latest=History.latest(this,i);
            String state=selected?(on?"下次 "+Alarm.stamp(prefs().getLong("time"+i,0)):"全局已暂停"):"已关闭自动执行";
            text(c,state,13,SUB,false);
            gap(c,10);
            LinearLayout bottom=box(c,true);
            String last=latest==null?"查看日志":latest.optString("result").split(" · ")[0]+"  › 日志";
            flex(action(bottom,last,GREEN,BG,v->{filter=id;tab=1;detail=-1;render();scroll.scrollTo(0,0);}));
            gap(bottom,10);
            flex(action(bottom,Runner.busy?"执行中…":"立即运行",WHITE,Runner.busy?SUB:GREEN,v->run(id)));
        }
    }
    void run(int id){
        if(Runner.busy){toast("请等待当前任务完成");return;}
        if(!prefs().contains("token")){toast("请先配置 Token");return;}
        new AlertDialog.Builder(this).setTitle("运行 "+Alarm.TIMES[id]+" "+Alarm.label(id))
            .setMessage((id%2==0?"将执行签到、步数上报、阅读、每周点赞和奖励领取。":
            "仅查询并领取账号当前所有可领奖励，不限于这个时段。")+"\n\n本次立即执行，不改变下次定时。")
            .setNegativeButton("取消",null).setPositiveButton("确认运行",(d,w)->{
                if(Runner.busy)return;
                startForegroundService(new Intent(this,Runner.class).putExtra("id",id).putExtra("manual",true));
                tab=1;filter=id;detail=-1;render();scroll.scrollTo(0,0);
            }).show();
    }

    void logs(){
        LinearLayout tools=box(page,true);
        flex(action(tools,filter<0?"全部任务 ▾":Alarm.label(filter)+" ▾",GREEN,MINT,v->{
            String[] list=new String[8];list[0]="全部任务";
            for(int i=0;i<7;i++)list[i+1]=Alarm.label(i);
            new AlertDialog.Builder(this).setTitle("按任务筛选").setItems(list,(d,w)->{
                filter=w-1;detail=-1;render();scroll.scrollTo(0,0);
            }).show();
        }));
        gap(tools,10);action(tools,"操作记录",SUB,WHITE,v->showEvents());
        gap(page,13);
        text(page,"保留最近 60 次执行，点开可查看各步骤。",13,SUB,false);
        JSONArray a=History.read(this);
        int shown=0;
        for(int i=a.length()-1;i>=0;i--){
            JSONObject r=a.optJSONObject(i);int id=r.optInt("id");
            if(filter!=-1&&id!=filter)continue;
            shown++;
            long start=r.optLong("start");
            boolean open=detail==start||!r.has("end");
            gap(page,12);
            LinearLayout c=card(WHITE),head=box(c,true);
            flex(text(head,Alarm.label(id)+(r.optBoolean("manual")?"  ·  手动":"  ·  定时"),16,INK,true));
            text(head,open?"收起  −":"展开  +",13,GREEN,true);
            gap(c,7);
            text(c,Alarm.stamp(start)+(r.has("end")?"   ·   用时 "+Math.max(1,(r.optLong("end")-start+999)/1000)+" 秒":"   ·   正在执行"),13,SUB,false);
            gap(c,7);
            String result=r.optString("result");
            text(c,result,14,result.startsWith("成功")?GREEN:r.has("end")?RED:BLUE,true);
            c.setOnClickListener(v->{detail=detail==start?-1:start;render();});
            if(open){
                gap(c,12);
                TextView lines=text(c,r.optString("lines").trim(),13,INK,false);
                lines.setLineSpacing(dp(5),1);pad(lines,10,10);bg(lines,BG,10);lines.setTextIsSelectable(true);
            }
        }
        if(shown==0){
            gap(page,24);LinearLayout empty=card(WHITE);
            text(empty,"还没有执行详情",18,INK,true);gap(empty,8);
            text(empty,"新版本会从下一次运行开始记录步骤。旧版的测试补领摘要可在「操作记录」中查看。",14,SUB,false);
        }
    }
    void showEvents(){
        ScrollView sc=new ScrollView(this);TextView t=new TextView(this);
        t.setText(prefs().getString("log","暂无记录"));t.setTextSize(14);t.setTextColor(INK);
        t.setLineSpacing(dp(5),1);pad(t,20,12);sc.addView(t);
        new AlertDialog.Builder(this).setTitle("操作记录与旧版摘要").setView(sc).setPositiveButton("关闭",null).show();
    }
    void settings(){
        LinearLayout c=card(WHITE);
        text(c,"账号与凭据",17,INK,true);gap(c,5);
        text(c,prefs().contains("token")?"已导入一个账号，凭据保存在本机。":"请导入本人的 Token。",14,SUB,false);
        gap(c,12);action(c,"更新 Token",GREEN,MINT,v->edit(true));
        section("运行设置");c=card(WHITE);
        int delay=prefs().getInt("delay",88);
        text(c,delay>0?"随机延迟  1～"+delay+" 秒":"随机延迟已关闭",17,INK,true);
        gap(c,6);text(c,"仅影响自动任务。手动运行立即开始。",14,SUB,false);
        gap(c,12);action(c,"调整延迟",GREEN,MINT,v->edit(false));
        section("运行环境");c=card(WHITE);
        boolean exact=Build.VERSION.SDK_INT<31||getSystemService(AlarmManager.class).canScheduleExactAlarms();
        text(c,exact?"精确闹钟已允许":"请允许闹钟和提醒",15,exact?GREEN:RED,true);
        if(!exact)action(c,"打开授权设置",GREEN,MINT,v->startActivity(new Intent(
            "android.settings.REQUEST_SCHEDULE_EXACT_ALARM",android.net.Uri.parse("package:"+getPackageName()))));
        gap(c,8);text(c,"时区  Asia/Shanghai\n步数范围  10000～20000\n版本  2.0   ·   脚本  3.3.6",14,SUB,false);
    }
    void edit(boolean token){
        EditText input=new EditText(this);
        input.setInputType(token?InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_CLASS_NUMBER);
        if(!token)input.setText(""+prefs().getInt("delay",88));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(token?"粘贴新的 Token":"延迟上限（0～300 秒）").setView(input)
            .setPositiveButton("保存",(d,w)->{
                try{
                    if(token)Setup.save(this,input.getText().toString());
                    else{
                        int seconds=Integer.parseInt(input.getText().toString());
                        if(seconds<0||seconds>300)throw new IllegalArgumentException();
                        prefs().edit().putInt("delay",seconds).commit();Alarm.refresh(this);
                    }
                    render();toast("已保存");
                }catch(Exception e){toast("请检查输入内容");}
            }).setNegativeButton("取消",null).create();
        if(token)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }
    protected void onResume(){
        super.onResume();
        IntentFilter f=new IntentFilter("local.ashui.checkin.STATUS");
        if(Build.VERSION.SDK_INT>=33)registerReceiver(updates,f,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(updates,f);
        render();
    }
    protected void onPause(){unregisterReceiver(updates);super.onPause();}
    public void onBackPressed(){if(tab!=0)go(0);else super.onBackPressed();}
}
