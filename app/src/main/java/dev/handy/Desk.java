package dev.handy;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;
import java.net.URL;
import java.util.concurrent.Future;

import static dev.handy.Main.*;

final class Desk {
    final Main a;
    final LinearLayout root,feed;
    final ScrollView list;
    EditText prompt;
    final TextView status,submit,attachment,channel;
    JSONArray past=new JSONArray();
    String material="",script="",failed="";
    boolean visible,allowed;
    Gateway active;
    WorkspacePanel panel;
    final TreePanel trees;
    boolean allowWorkspace;
    Future<?> task;

    final String spaceId,spaceName;
    final boolean project;
    Desk(Main main,String id,String name,Workspace ws){
        a=main;spaceId=id;spaceName=name;project=!Spaces.HOME.equals(id);
        trees=new TreePanel(this);
        if(ws!=null)panel=new WorkspacePanel(a,ws);
        root=column();root.setPadding(a.dp(16),a.dp(4),a.dp(16),a.dp(10));root.setBackgroundColor(0xfff5f7f2);
        root.setOnApplyWindowInsetsListener((v,w)->{
            v.setPadding(a.dp(16),w.getSystemWindowInsetTop(),a.dp(16),w.getSystemWindowInsetBottom()+a.dp(8));
            return w.consumeSystemWindowInsets();
        });
        LinearLayout header=a.row(root);
        a.flex(header,a.label("Handy",27,INK,true));
        header.addView(a.button("新对话",false,()->idle(()->{
            new AlertDialog.Builder(a).setTitle("清空这段对话和附件？").setNegativeButton("取消",null)
                .setPositiveButton("新对话",(d,i)->{prompt.setText("");material="";trees.selected=null;reset();}).show();
        })));
        header.addView(a.button("工作台",false,()->idle(this::workbench)));
        if(panel!=null){
            LinearLayout spaces=a.row(root);
            TextView current=a.button(spaceName+"  ▾",true,()->idle(()->a.projects.choose(null)));
            current.setSingleLine(true);current.setEllipsize(android.text.TextUtils.TruncateAt.END);
            a.flex(spaces,current);
            spaces.addView(a.button("搜索",false,()->idle(()->a.projects.search(this))));
            if(project)spaces.addView(a.button("项目",false,()->idle(this::manage)));
        }
        channel=a.button("",false,()->idle(()->a.configure(false,this::refresh)));
        a.add(root,channel,6);
        list=new ScrollView(a);feed=column();list.addView(feed);
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        status=a.label("",13,MUTED,false);a.add(root,status,5);
        status.setOnClickListener(v->{if(active==null&&!failed.isEmpty()){send();}});
        attachment=a.button("",false,()->idle(this::choose));
        a.add(root,attachment,4);
        LinearLayout bottom=a.row(root);
        prompt=a.field("发消息，或描述要做的事","",1);prompt.setMaxLines(4);
        a.flex(bottom,prompt);
        submit=a.button("发送",true,()->{if(active!=null)stop();else send();});
        bottom.addView(submit);
        reset();

    }
    LinearLayout column(){
        LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    void idle(Runnable action){if(active==null)action.run();else a.toast("请先停止当前任务");}
    void open(){visible=true;a.setContentView(root);refresh();}
    void manage(){
        new AlertDialog.Builder(a).setTitle(spaceName).setItems(new String[]{"项目简介 · PROJECT.md","引用个人空间技能","关联只读目录","浏览项目文件","新建资料（可用当前附件）"},(d,i)->panel.attempt(()->{
            if(i==0)panel.edit("PROJECT.md");
            if(i==1)a.projects.linkSkills(this);
            if(i==2)trees.open();
            if(i==3)panel.browse("");
            if(i==4)a.projects.saveNote(this);
        })).show();
    }
    void workbench(){visible=false;a.setContentView(a.scroll);}
    void reset(){
        past=new JSONArray();script="";allowed=false;failed="";
        feed.removeAllViews();
        a.add(feed,a.label(project?spaceName:"今天想做什么？",26,INK,true),20);
        if(project)panel.attempt(()->{
            String brief=panel.ws.read("PROJECT.md").replaceFirst("^# [^\n]*\n?","").trim();
            TextView v=a.label(brief.isEmpty()?"＋ 设置项目目标与进度":brief,16,INK,false);
            v.setMaxLines(4);v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            v.setOnClickListener(x->idle(()->panel.attempt(()->panel.edit("PROJECT.md"))));a.add(feed,v,8);
        });
        if(!project)a.add(feed,a.label("可以直接聊，也可以交给我一份文本。\n需要计算时，我会在手机上运行脚本。",16,MUTED,false),12);
        if(!project)a.add(feed,a.button("试试 · 从周会记录整理待办",false,()->idle(()->{
            attach(SAMPLE);prompt.setText("请写一个可复用的脚本，提取未完成事项，按负责人分组。");
        })),18);
        if(project){
            LinearLayout actions=a.row(feed);
            a.flex(actions,a.button("新建资料",false,()->idle(()->a.projects.saveNote(this))));
            a.flex(actions,a.button("引用技能 · "+panel.ws.shared().size(),false,()->idle(()->a.projects.linkSkills(this))));
        }
        if(panel!=null)a.add(feed,a.button("工作区 · 规则、记忆与技能",false,()->idle(()->panel.browse(""))),8);
        a.add(feed,a.button("外部目录 · 只读",false,()->idle(trees::open)),8);
        a.add(feed,a.button("离线体验 · 打开技能工作台",false,()->idle(this::workbench)),8);
        refresh();
    }
    void refresh(){
        channel.setText((a.key.isEmpty()?"连接模型":"模型设置")+"   ·   "+a.model);
        attachment.setText(trees.selected!=null?"✓ 已选目录 · 管理材料":material.isEmpty()?"＋   添加材料 / 工作区":"附件  ·  "+material.length()+" 字    查看 / 更换");
        status.setText(allowed?(allowWorkspace?"已授权工作区":"已授权普通对话"):"尚未发送 · 仅本次会话保留上下文");
    }
    void choose(){
        new AlertDialog.Builder(a).setTitle("当前材料").setItems(new String[]{"查看或粘贴文本","打开 UTF-8 文件","使用工作台输入和脚本","移除附件和脚本","浏览工作区","外部目录 · 只读","新建资料（可用当前附件）"},(d,i)->{
            if(i==0){
                EditText text=a.field("粘贴材料",material,5);
                new AlertDialog.Builder(a).setTitle("附件").setView(text).setNegativeButton("取消",null)
                    .setPositiveButton("使用",(x,y)->attach(a.value(text))).show();
            }else if(i==1)a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),4);
            else if(i==2){
                if(a.value(a.input).length()>24000||a.value(a.code).length()>12000){a.toast("工作台内容过长");return;}
                attach(a.value(a.input));script=a.value(a.code);
            }
            else if(i==3)attach("");
            else if(i==5)trees.open();
            else if(i==6&&panel!=null)a.projects.saveNote(this);
            else if(panel!=null)panel.browse("");
        }).show();
    }
    void attach(String s){
        if(s.length()>24000){a.toast("附件超过 24000 字");return;}
        material=s;script="";allowed=false;refresh();
    }
    void bubble(String text,boolean user){
        TextView v=a.label(text,16,user?Color.WHITE:INK,false);
        v.setTextIsSelectable(true);v.setLineSpacing(a.dp(3),1);
        v.setPadding(a.dp(15),a.dp(12),a.dp(15),a.dp(12));
        a.surface(v,user?GREEN:Color.WHITE,17);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);
        p.gravity=user?Gravity.END:Gravity.START;p.topMargin=a.dp(12);
        if(user)p.leftMargin=a.dp(32);else p.rightMargin=a.dp(16);
        feed.addView(v,p);down();
    }
    void down(){list.post(()->list.fullScroll(View.FOCUS_DOWN));}
    void send(){
        String q=a.value(prompt).trim();
        if(q.isEmpty()||q.length()>4000){a.toast("消息需为 1 至 4000 字");return;}
        if(a.busy)return;
        if(a.key.isEmpty()){a.configure(false,this::send);return;}
        if(!allowed){
            AlertDialog.Builder consent=new AlertDialog.Builder(a).setTitle("本次对话使用哪些材料？")
                .setMessage(spaceName+"\n"+a.endpoint+"\n"+a.model+(project?"\n工作区包含 PROJECT.md，已引用 "+panel.ws.shared().size()+" 个个人技能。":"")+"\n\n会发送消息和近期上下文，按需发送附件、所选脚本、执行结果和错误。模型可在隔离进程试跑代码。每条消息最多 9 次请求。\n\n启用工作区还会发送 AGENTS.md、MEMORY.md 和技能索引，并允许按需读取私有工作区中的文件和技能源码。修改须经你确认。普通对话仍包含已有聊天记录。"+(trees.selected==null?"":"\n\n启用工作区也将允许读取并发送以下目录及子目录的文件名、文本和运行结果。请勿选择含敏感信息的目录。\n"+trees.title(trees.selected)))
                .setNegativeButton("取消",null).setNeutralButton("普通对话",(d,i)->{allowed=true;allowWorkspace=false;begin(q);});
            if(panel!=null)consent.setPositiveButton("启用工作区",(d,i)->{allowed=true;allowWorkspace=true;begin(q);});
            consent.show();
        }else begin(q);
    }
    void begin(String q){
        try {
            String text=material.isEmpty()?q:material,old=script;
            Chat chat=new Chat(past,q,!material.isEmpty()||!old.isEmpty());
            if(past.length()==0)feed.removeAllViews();
            bubble(q,true);
            TextView trace=a.label("",13,MUTED,false);a.add(feed,trace,8);
            Gateway api=new Gateway(new URL(a.endpoint),a.key,a.model,s->a.runOnUiThread(()->{
                if(active==null||active.stopped)return;
                trace.append(s+"\n");down();
            }));
            active=api;failed=q;
            prompt.setText("");prompt.setEnabled(false);submit.setText("停止");status.setText("正在处理…");
            boolean useWorkspace=allowWorkspace;
            TreeSource external=trees.forRequest();
            task=a.pool.submit(()->{
                String problem=null;
                try {
                    if(useWorkspace){
                        chat.bootstrap(panel.ws);
                        if(external!=null)chat.mount(external);
                        a.runOnUiThread(()->{if(active==api)trace.append("已加载规则、记忆和技能索引\n");});
                    }
                    chat.run(api,a::execute,s->a.runOnUiThread(()->{
                        if(active!=api)return;
                        status.setText(s);
                        if(!s.startsWith("思考"))trace.append(s+"\n");
                        down();
                    }),text,old);
                }catch(Exception e){problem=e.getMessage()==null?"渠道异常":e.getMessage();}
                String err=problem;
                a.runOnUiThread(()->{
                    if(active!=api)return;
                    finish();
                    if(trace.length()==0)trace.setVisibility(View.GONE);
                    if(chat.result!=null){
                        script=chat.code;
                        bubble("本地结果\n"+(chat.result.isEmpty()?"（空）":chat.result),false);
                        a.add(feed,a.button("查看源码 · 保存为技能",false,()->idle(()->{
                            a.input.setText(chat.executedInput);
                            a.display("对话技能",q.substring(0,Math.min(q.length(),2000)),chat.code);
                            a.output.setText(chat.result);a.save.setVisibility(View.VISIBLE);
                            a.export.setVisibility(chat.result.isEmpty()?View.GONE:View.VISIBLE);
                            a.log.setText("已在本机运行");workbench();
                            a.scroll.post(()->a.scroll.fullScroll(View.FOCUS_DOWN));
                        })),6);
                    }
                    if(chat.draft!=null){
                        TextView review=a.button("审阅变更",true,()->{});
                        review.setOnClickListener(v->idle(()->panel.review(chat.draft,review)));
                        a.add(feed,review,8);
                    }
                    if(err!=null){
                        trace.setVisibility(View.VISIBLE);trace.append("未完成 · "+err);
                        status.setText("修改后点发送，或点此重试");prompt.setText(q);
                    }else{
                        try{
                            past.put(Agent.msg("user",q)).put(Agent.msg("assistant",chat.answer+
                                (chat.result==null?"":"\nLocal output: "+chat.result.substring(0,Math.min(4000,chat.result.length())))));
                        }catch(Exception ignored){}
                        bubble(chat.answer,false);failed="";
                        status.setText("本轮 "+api.calls+" 次请求 · "+(chat.result==null?"无本地执行结果":"脚本已在本机运行"));
                    }
                    down();
                });
            });
        }catch(Exception e){a.toast("无法开始，请检查模型设置");}
    }
    void finish(){active=null;prompt.setEnabled(true);submit.setText("发送");}
    void stop(){
        if(active==null)return;
        active.cancel();task.cancel(true);finish();prompt.setText(failed);failed="";
        status.setText("已停止 · 已发出的请求仍可能计费");
    }
}
