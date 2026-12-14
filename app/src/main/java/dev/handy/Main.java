package dev.handy;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class Main extends Activity {
    static final int INK=0xff163732,GREEN=0xff15594b,PALE=0xffe4f0e9,MUTED=0xff516a63;
    static final String SAMPLE="周会记录 · 周一\n[ ] 小林：整理调研记录\n[x] 阿青：确认时间\n[ ] 阿青：发邀请\n[ ] 小林：更新原型";
    static final String DEMO="function(text) {\n  var groups = Object.create(null);\n  text.split('\\n').forEach(function(line) {\n    var m = line.match(/^\\s*\\[ \\]\\s*([^：:]+)[：:]\\s*(.+)/);\n    if (!m) return;\n    var who = m[1].trim();\n    (groups[who] || (groups[who] = [])).push('• ' + m[2]);\n  });\n  return Object.keys(groups).map(function(k) {\n    return k + '\\n' + groups[k].join('\\n');\n  }).join('\\n\\n') || '没有找到 [ ] 姓名：事项';\n}";
    final ExecutorService pool=Executors.newSingleThreadExecutor();
    LinearLayout page;
    ScrollView scroll;
    EditText input,goal,code;
    TextView output,log,skill,save,export,run,teach,details;
    String endpoint="https://api.huaie.xyz/v1/chat/completions",key="",model="gpt-6-astra",pending;
    Desk desk;
    Projects projects;
    String shared;
    boolean busy;
    String value(EditText e){return e.getText().toString();}
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    void surface(View v,int color,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(dp(radius));v.setBackground(bg);
    }
    void add(LinearLayout p, View v,int gap){
        LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(-1,-2);
        l.topMargin=dp(gap);p.addView(v,l);
    }
    LinearLayout row(LinearLayout p){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);add(p,r,10);return r;
    }
    void flex(LinearLayout p,View v){
        LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,-2,1);l.setMarginEnd(dp(6));p.addView(v,l);
    }
    TextView label(String s,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);return v;
    }
    TextView button(String title,boolean primary,Runnable click){
        TextView b=label(title,15,primary?Color.WHITE:GREEN,true);
        b.setGravity(Gravity.CENTER);b.setPadding(dp(12),dp(12),dp(12),dp(12));b.setMinHeight(dp(48));
        surface(b,primary?GREEN:PALE,15); b.setOnClickListener(v->{if(!busy)click.run();});return b;
    }
    EditText field(String hint,String text,int lines){
        EditText e=new EditText(this);e.setHint(hint);e.setText(text);e.setMinLines(lines);e.setMaxLines(lines+5);
        e.setGravity(Gravity.TOP|Gravity.START);e.setTextSize(16);e.setTextColor(INK);e.setHintTextColor(MUTED);
        e.setPadding(dp(14),dp(12),dp(14),dp(12));surface(e,Color.WHITE,14);e.setSaveEnabled(false);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setOnTouchListener((v,event)->{if(v.canScrollVertically(1)||v.canScrollVertically(-1))v.getParent().requestDisallowInterceptTouchEvent(true);return false;});
        return e;
    }
    void invalidateResult(){
        output.setText("");save.setVisibility(View.GONE);export.setVisibility(View.GONE);log.setText("就绪 · 仅在本机运行");
    }
    void display(String title,String desc,String js){
        skill.setText(title); goal.setText(desc);code.setText(js);invalidateResult();
    }
    void example(){display("按人整理待办","提取 [ ] 开头的未完成事项，按负责人分组。",DEMO);}
    public void onCreate(Bundle b){
        super.onCreate(b);
        scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff5f7f2);
        scroll.setOnApplyWindowInsetsListener((v,w)->{v.setPadding(w.getSystemWindowInsetLeft(),w.getSystemWindowInsetTop(),w.getSystemWindowInsetRight(),w.getSystemWindowInsetBottom());return w.consumeSystemWindowInsets();});
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);page.setPadding(dp(20),dp(6),dp(20),dp(40));
        page.setFocusableInTouchMode(true);scroll.addView(page);setContentView(scroll);
        getWindow().setStatusBarColor(0xfff5f7f2);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        LinearLayout head=row(page);
        TextView title=label("Handy",32,INK,true);title.setCompoundDrawablesWithIntrinsicBounds(getApplicationInfo().icon,0,0,0);title.setCompoundDrawablePadding(dp(10));flex(head,title);
        head.addView(button("对话",false,()->desk.open()));
        head.addView(button("技能库",false,this::library));
        LinearLayout in=row(page);flex(in,label("输入文本",17,INK,true));
        in.addView(button("打开文件",false,()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),1)));
        shared=Intent.ACTION_SEND.equals(getIntent().getAction())?getIntent().getStringExtra(Intent.EXTRA_TEXT):null;
        input=field("粘贴文本，或打开 UTF-8 文件",shared==null?SAMPLE:shared,5);add(page,input,6);
        LinearLayout choice=row(page);skill=label("",18,INK,true);flex(choice,skill);
        choice.addView(button("导出技能",false,()->{
            try {
                if(value(code).trim().isEmpty())throw new IOException("请先生成脚本");
                pending=serialize(skill.getText().toString());
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE,"Handy.skill.json"),2);
            }catch(Exception e){toast(e.getMessage());}
        }));
        goal=field("描述新技能或改进要求","",2);add(page,goal,8);
        details=button("查看脚本  ▾",false,()->{
            boolean open=code.getVisibility()==View.GONE;code.setVisibility(open?View.VISIBLE:View.GONE);
            details.setText(open?"收起脚本  ▴":"查看脚本  ▾");
        });add(page,details,8);
        code=field("function(text) { return text; }","",6);code.setTypeface(Typeface.MONOSPACE);code.setTextSize(13);code.setVisibility(View.GONE);add(page,code,6);
        LinearLayout actions=row(page);
        run=button("运行脚本",true,()->start(false));flex(actions,run);
        teach=button("AI 生成 / 改进",false,()->configure(true,()->start(true)));flex(actions,teach);
        log=label("",13,MUTED,false);add(page,log,14);
        output=label("",17,INK,false);output.setTextIsSelectable(true);output.setLineSpacing(dp(3),1);add(page,output,12);
        LinearLayout controls=row(page);
        save=button("保存为技能",true,this::saveSkill);flex(controls,save);
        export=button("导出结果",false,()->{
            pending=output.getText().toString();
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"Handy.txt"),2);
        });flex(controls,export);
        add(page,button("将试跑通过的技能加入工作区",false,()->{
            if(desk.panel==null||save.getVisibility()!=View.VISIBLE){toast("请先在工作台试跑成功");return;}
            EditText name=field("技能名称",skill.getText().toString(),1);
            new AlertDialog.Builder(this).setTitle("为技能命名").setView(name).setNegativeButton("取消",null)
                .setPositiveButton("预览",(d,i)->desk.panel.attempt(()->desk.panel.review(
                    desk.panel.ws.publish(value(name),value(goal),value(code)),null))).show();
        }),8);
        add(page,label("运行脚本使用当前源码。修改需求后，点「AI 生成 / 改进」才会联网重写脚本。",13,MUTED,false),12);
        for(EditText e:new EditText[]{input,goal,code})e.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int n,int m){}
            public void onTextChanged(CharSequence s,int a,int n,int m){invalidateResult();}
            public void afterTextChanged(Editable e){}
        });
        example();page.requestFocus();
        try{projects=new Projects(this);projects.start();}
        catch(Exception e){
            projects=null;desk=new Desk(this,Spaces.HOME,"普通对话",null);desk.open();
            toast("空间无法打开，已关闭文件工具 · "+e.getMessage());
        }
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    File offlineDir()throws IOException{
        if(Spaces.HOME.equals(desk.spaceId))return getFilesDir();
        File dir=projects.spaces.dir(desk.spaceId).resolve("offline").toFile();
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("技能库无法打开");
        return dir;
    }
    void library(){
        ArrayList<String> names=new ArrayList<>(Arrays.asList("＋ 新技能（空白）","示例 · 按人整理待办","示例 · 去重并保留顺序","从 JSON 导入草稿…"));
        ArrayList<JSONObject> items=new ArrayList<>();
        File[] fs;
        try{fs=offlineDir().listFiles(f->f.getName().endsWith(".json"));}
        catch(IOException e){toast(e.getMessage());return;}
        if(fs!=null){
            Arrays.sort(fs,Collections.reverseOrder());
            for(File f:fs)try{
                JSONObject o=new JSONObject(Agent.read(new FileInputStream(f),60000));
                names.add(o.getString("name")+" · "+android.text.format.DateFormat.format("MM/dd HH:mm:ss",f.lastModified()));items.add(o);
            }catch(Exception ignored){}
        }
        new AlertDialog.Builder(this).setTitle("技能库 · 历史版本").setItems(names.toArray(new String[0]),(d,i)->{
            if(i==0)display("新技能","","");
            else if(i==1)example();
            else if(i==2)display("逐行去重","忽略空行，保留首次出现的行。","function(t){return Array.from(new Set(t.split('\\n').filter(function(x){return x.trim();}))).join('\\n')}");
            else if(i==3)startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),3);
            else {JSONObject o=items.get(i-4);display(o.optString("name"),o.optString("goal"),o.optString("code"));}
        }).show();
    }
    String serialize(String n)throws Exception {
        String data=new JSONObject().put("version",1).put("name",n).put("goal",value(goal)).put("code",value(code)).toString(2);
        if(data.length()>60000||value(code).length()>12000||value(goal).length()>2000)throw new IOException("技能过长");
        return data;
    }
    void saveSkill(){
        EditText name=field("技能名称",skill.getText().toString(),1);
        new AlertDialog.Builder(this).setTitle("保存新版本").setView(name).setNegativeButton("取消",null).setPositiveButton("保存",(d,i)->{
            try{
                String n=value(name).trim();
                if(n.isEmpty()||n.length()>50)throw new IOException("名称需为 1 至 50 字");
                String data=serialize(n);
                if(data.length()>60000)throw new IOException("技能过长");
                try(FileOutputStream out=new FileOutputStream(new File(offlineDir(),System.currentTimeMillis()+".json"))){out.write(data.getBytes(StandardCharsets.UTF_8));}
                skill.setText(n);toast("已保存，旧版本仍在技能库中");
            }catch(Exception e){toast(e.toString());}
        }).show();
    }
    void configure(boolean teaching,Runnable done){
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(20),0,dp(20),0);
        EditText url=field("完整 HTTPS Chat Completions 地址",endpoint,1), m=field("模型 ID",model,1), k=field("API Key，仅本次打开有效",key,1);
        k.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        for(EditText e:new EditText[]{url,m,k})add(box,e,8);
        ScrollView wrap=new ScrollView(this);wrap.addView(box);
        new AlertDialog.Builder(this).setTitle("连接模型").setView(wrap).setNegativeButton("取消",null).setPositiveButton("下一步",(d,i)->{
            try {
                String base=value(url).trim().replaceFirst("/+$","");
                URL u=new URL(base.endsWith("/chat/completions")?base:base+"/chat/completions");
                if(!"https".equals(u.getProtocol())||u.getHost().isEmpty()||u.getUserInfo()!=null||u.getQuery()!=null||u.getRef()!=null||value(k).trim().isEmpty()||value(m).trim().isEmpty())throw new IOException();
                if(!endpoint.equals(u.toString())&&key.length()>0&&key.equals(value(k).trim())) {key="";endpoint=u.toString();toast("地址已变化，请重新输入对应密钥");return;}
                String next=value(m).trim();
                if(!endpoint.equals(u.toString())||!model.equals(next)||!key.equals(value(k).trim())){desk.reset();if(projects!=null)projects.clearOtherSessions();}
                endpoint=u.toString();model=next;key=value(k).trim();
                desk.refresh();
                if(!teaching){done.run();return;}
                new AlertDialog.Builder(this).setTitle("允许本次联网？").setMessage(endpoint+"\n模型 "+model+"\n\n将向该地址发送密钥、需求、当前输入、源码、试跑结果和错误。最多 9 次请求，可能产生费用。生成的脚本将自动在隔离进程中试跑，替换当前草稿。请只用非敏感样本。")
                    .setNegativeButton("取消",null).setPositiveButton("允许本次",(a,j)->done.run()).show();
            }catch(Exception e){toast("请填写 HTTPS 地址、模型和密钥");}
        }).show();
    }
    String execute(String js,String text)throws Exception {
        CompletableFuture<String> future=new CompletableFuture<>();
        ServiceConnection conn=new ServiceConnection(){
            public void onServiceConnected(ComponentName name,IBinder binder){
                if(future.isDone())return;
                Message req=Message.obtain();req.getData().putString("js",js);req.getData().putString("text",text);
                req.replyTo=new Messenger(new Handler(getMainLooper(),reply->{
                    Bundle data=reply.getData();
                    if(data.containsKey("ok"))future.complete(data.getString("ok"));
                    else future.completeExceptionally(new IOException(data.getString("error")));
                    return true;
                }));
                try{new Messenger(binder).send(req);}catch(Exception e){future.completeExceptionally(e);}
            }
            public void onServiceDisconnected(ComponentName name){future.completeExceptionally(new IOException("脚本进程已停止"));}
        };
        if(!bindService(new Intent(this,Runner.class),conn,BIND_AUTO_CREATE))throw new IOException("无法启动隔离进程");
        try{return future.get(6,TimeUnit.SECONDS);}
        catch(TimeoutException e){throw new IOException("试跑超时");}
        finally {future.cancel(false);unbindService(conn);}
    }
    void lock(boolean state){
        busy=state;
        for(View v:new View[]{input,goal,code,run,teach})v.setEnabled(!state);
        run.setAlpha(state?.5f:1);teach.setAlpha(state?.5f:1);
    }
    void start(boolean ai){
        String text=value(input),js=value(code),task=value(goal);
        if(text.length()>24000||js.length()>12000||task.length()>2000){toast("输入 / 脚本 / 需求上限分别为 24000 / 12000 / 2000 字");return;}
        if(ai?task.trim().isEmpty():js.trim().isEmpty()){toast(ai?"请填写需求":"请先选择或生成脚本");return;}
        getWindow().getDecorView().requestFocus();lock(true);invalidateResult();log.setText(ai?"已授权本次联网":"本地试跑中…");
        pool.execute(()->{
            try{
                Agent agent=new Agent();
                if(ai)agent.teach(new Gateway(new URL(endpoint),key,model,s->runOnUiThread(()->log.append("\n"+s))),this::execute,
                    s->runOnUiThread(()->log.append("\n"+s)),task,text,js);
                String result=ai?agent.result:execute(js,text);
                runOnUiThread(()->{
                    String trace=log.getText().toString();
                    if(ai)code.setText(agent.code);
                    lock(false);log.setText((ai?trace+"\n":"")+"✓ 已完成 · "+result.length()+" 字");
                    output.setText(result.isEmpty()?"（返回空字符串）":result);
                    save.setVisibility(View.VISIBLE);export.setVisibility(result.isEmpty()?View.GONE:View.VISIBLE);
                    scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
                });
            }catch(Exception e){runOnUiThread(()->{lock(false);log.append("\n未完成 · "+e.getMessage());});}
        });
    }
    protected void onActivityResult(int request,int status,Intent data){
        super.onActivityResult(request,status,data);
        if(status!=RESULT_OK||data==null||data.getData()==null)return;
        android.net.Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){toast("请选择系统文档");return;}
        if(request==TreePanel.PICK){desk.trees.picked(uri);return;}
        String copy=pending;pending=null;
        lock(true);
        pool.execute(()->{
            try{
                if(request==1||request==4){
                    String s=Agent.read(getContentResolver().openInputStream(uri),24000);
                    if(s.contains("\u0000")||s.contains("\ufffd"))throw new IOException("请选择 UTF-8 文本");
                    runOnUiThread(()->{if(request==4)desk.attach(s);else input.setText(s);});
                } else if(request==3){
                    JSONObject o=new JSONObject(Agent.read(getContentResolver().openInputStream(uri),60000));
                    String n=o.getString("name"),g=o.getString("goal"),js=o.getString("code");
                    if(o.getInt("version")!=1||n.length()>50||g.length()>2000||js.length()>12000)
                        throw new IOException("技能格式不支持或内容过长");
                    runOnUiThread(()->{
                        display(n,g,js);code.setVisibility(View.VISIBLE);details.setText("收起脚本  ▴");
                        log.setText("已导入草稿 · 请检查脚本，确认来源可信后再运行");
                    });
                } else if(copy!=null){
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){out.write(copy.getBytes(StandardCharsets.UTF_8));}
                    runOnUiThread(()->toast("已导出"));
                }
            }catch(Exception e){runOnUiThread(()->toast(e.toString()));}
            finally {runOnUiThread(()->lock(false));}
        });
    }
    public void onBackPressed(){
        if(desk!=null && !desk.visible && !busy){desk.open();return;}
        if(desk!=null && desk.active!=null){desk.stop();return;}
        super.onBackPressed();
    }
    protected void onDestroy(){if(desk!=null)desk.stop();pool.shutdownNow();super.onDestroy();}
}
