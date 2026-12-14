package dev.handy;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.*;
import java.util.*;
import org.json.*;

import static dev.handy.Main.*;

final class Projects {
    final Main a;
    final Spaces spaces;
    final SharedPreferences prefs;
    private final Map<String,Desk> sessions=new HashMap<>();

    Projects(Main a)throws Exception{
        this.a=a;spaces=new Spaces(a.getFilesDir(),a.getAssets()::open);
        prefs=a.getSharedPreferences("space-links",0);
    }
    private Set<String> shared(String id){
        return prefs.getStringSet("skills."+id,Collections.emptySet());
    }
    void start()throws Exception{
        String id=prefs.getString("last",Spaces.HOME);
        if(!spaces.names().containsKey(id))id=Spaces.HOME;
        select(id);
        if(a.shared!=null){
            String text=a.shared;a.shared=null;
            a.input.setText(SAMPLE);
            choose(text);
        }
    }
    void select(String id)throws Exception{
        if(a.busy||a.desk!=null&&a.desk.active!=null)throw new IllegalStateException("请先停止当前任务");
        Desk next=sessions.get(id);
        if(next==null){
            Workspace workspace=spaces.open(id,shared(id));
            next=new Desk(a,id,spaces.names().get(id),workspace);
            sessions.put(id,next);
        }
        if(a.desk!=null&&a.desk!=next){
            a.desk.visible=false;a.desk.allowed=false;a.desk.trees.selected=null;
            a.pending=null;a.input.setText(SAMPLE);a.example();
        }
        a.desk=next;
        next.allowed=false;next.allowWorkspace=false;next.trees.selected=null;
        next.open();prefs.edit().putString("last",id).apply();
    }
    void clearOtherSessions(){
        sessions.clear();sessions.put(a.desk.spaceId,a.desk);
    }
    void choose(String incoming){
        a.desk.panel.attempt(()->{
            Map<String,String> all=spaces.names();
            List<String> ids=new ArrayList<>(all.keySet());
            List<String> labels=new ArrayList<>();
            for(String id:ids)labels.add((id.equals(a.desk.spaceId)?"✓  ":"     ")+all.get(id));
            labels.add("＋  创建项目");
            new AlertDialog.Builder(a).setTitle(incoming==null?"切换空间":"把分享的文本放到哪个空间？")
                .setItems(labels.toArray(new String[0]),(d,i)->a.desk.panel.attempt(()->{
                    if(i==ids.size()){create(incoming);return;}
                    select(ids.get(i));
                    if(incoming!=null)a.desk.attach(incoming);
                })).setNegativeButton("取消",null).show();
        });
    }
    private void create(String incoming){
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(18),0,a.dp(18),0);
        EditText title=a.field("项目名称","",1),goal=a.field("目标、背景或当前进度（可选）","",4);
        title.setSingleLine(true);
        a.add(box,title,8);a.add(box,goal,8);
        a.add(box,a.label("简介写入 PROJECT.md。项目有独立的记忆和技能，外部目录需单独关联。",14,MUTED,false),8);
        ScrollView wrap=new ScrollView(a);wrap.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("创建项目").setView(wrap)
            .setNegativeButton("取消",null).setPositiveButton("创建",null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                select(spaces.create(a.value(title),a.value(goal)));
                if(incoming!=null)a.desk.attach(incoming);
                dialog.dismiss();
            }catch(Exception e){title.setError(e.getMessage());}
        });
    }
    void linkSkills(Desk desk){
        desk.panel.attempt(()->{
            List<String> ids=new ArrayList<>(spaces.home.list("skills"));
            ids.remove("skill-creator");
            if(ids.isEmpty()){a.toast("个人空间尚无自定义技能");return;}
            String[] labels=new String[ids.size()];
            boolean[] selected=new boolean[ids.size()];
            for(int i=0;i<ids.size();i++){
                String id=ids.get(i);
                labels[i]=spaces.home.read("skills/"+id+"/SKILL.md").split("\n",2)[0]+" · "+id;
                selected[i]=desk.panel.ws.shared().contains(id);
            }
            new AlertDialog.Builder(a).setTitle("只读引用个人空间技能（含后续更新）")
                .setMultiChoiceItems(labels,selected,(d,i,on)->selected[i]=on)
                .setNegativeButton("取消",null).setPositiveButton("应用",(d,i)->desk.panel.attempt(()->{
                    Set<String> refs=new HashSet<>();
                    for(int j=0;j<selected.length;j++)if(selected[j])refs.add(ids.get(j));
                    desk.panel.ws.share(refs);
                    prefs.edit().putStringSet("skills."+desk.spaceId,refs).apply();
                    desk.panel.changed();a.toast("下次发送将重新确认。既有对话仍可能包含旧内容。");
                })).show();
        });
    }
    void saveNote(Desk desk){
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(18),0,a.dp(18),0);
        EditText path=a.field("inbox/文件名.md","inbox/",1);
        path.setSingleLine(true);path.setSelection(path.length());
        EditText body=a.field("粘贴文本，或先添加附件",desk.material,5);
        a.add(box,a.label("填写相对路径，可用 / 分目录。例如 projects/调研/笔记.md",14,MUTED,false),8);
        a.add(box,path,8);a.add(box,body,8);
        ScrollView wrap=new ScrollView(a);wrap.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("新建资料 · "+desk.spaceName)
            .setView(wrap).setNegativeButton("取消",null).setPositiveButton("预览",null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                String file=a.value(path).trim();
                if(!Workspace.document(file))throw new java.io.IOException("请输入工作区文档路径，后缀为 md、txt、csv、json 或 js");
                Workspace.Draft draft=desk.panel.ws.begin();
                draft.stage(new JSONObject().put("action","write").put("path",file).put("content",a.value(body)));
                draft.validate();
                dialog.dismiss();
                desk.panel.review(draft,null);
            }catch(Exception e){path.setError(e.getMessage());}
        });
    }
    void search(Desk desk){
        EditText query=a.field("搜索名称或正文","",1);
        new AlertDialog.Builder(a).setTitle("搜索 · "+desk.spaceName).setView(query)
            .setNegativeButton("取消",null).setPositiveButton("本地搜索",(d,i)->{
                String q=a.value(query);
                a.pool.submit(()->{
                    try{
                        JSONObject result=new Search(desk.panel.ws.begin(),null,q).find("");
                        JSONArray matches=result.getJSONArray("matches");
                        String[] labels=new String[matches.length()],paths=new String[matches.length()];
                        for(int j=0;j<matches.length();j++){
                            JSONObject hit=matches.getJSONObject(j);
                            paths[j]=hit.getString("path");
                            labels[j]=paths[j]+(hit.has("line")?" · L"+hit.getInt("line")+"\n"+hit.getString("snippet"):"");
                        }
                        String title=matches.length()+" 项 · 扫描 "+result.getInt("scanned")+" 份"+(result.getBoolean("truncated")?"（已截断）":"");
                        a.runOnUiThread(()->{
                            if(a.isDestroyed()||a.desk!=desk||!desk.visible||desk.active!=null)return;
                            new AlertDialog.Builder(a).setTitle(title).setItems(labels,(x,j)->desk.panel.attempt(()->desk.panel.edit(paths[j])))
                                .setNegativeButton("关闭",null).show();
                        });
                    }catch(Exception e){a.runOnUiThread(()->{if(a.desk==desk)a.toast(e.getMessage());});}
                });
            }).show();
    }
}
