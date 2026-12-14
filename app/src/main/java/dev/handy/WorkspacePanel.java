package dev.handy;

import android.app.AlertDialog;
import android.widget.*;
import java.util.*;

final class WorkspacePanel {
    final Main a;
    final Workspace ws;
    WorkspacePanel(Main a,Workspace ws){this.a=a;this.ws=ws;}
    interface Operation {void run()throws Exception;}
    void attempt(Operation op){
        try{op.run();}catch(Exception e){a.toast("工作区 · "+e.getMessage());}
    }
    void browse(String folder){
        attempt(()->{
            List<String> names=ws.list(folder);
            if(names.isEmpty()){a.toast(folder+" 目录为空");return;}
            String[] labels=names.toArray(new String[0]);
            if(folder.equals("skills")){
                for(int i=0;i<names.size();i++){
                    String id=names.get(i);
                    String title=ws.read("skills/"+id+"/SKILL.md").split("\n",2)[0];
                    labels[i]=title.replaceFirst("^#+ *","")+" · "+(id.startsWith("s-")?id.substring(0,Math.min(8,id.length())):id);
                }
            }
            new AlertDialog.Builder(a).setTitle(folder.isEmpty()?"Handy · 私有工作区":folder)
                .setItems(labels,(d,i)->attempt(()->{
                    String n=names.get(i),path=folder.isEmpty()?n:folder+"/"+n;
                    if(folder.equals("skills"))showSkill(n);
                    else if(Search.file(path))edit(path);
                    else browse(path);
                })).setNegativeButton("关闭",null).show();
        });
    }
    void edit(String path)throws Exception{
        String before=ws.read(path);
        if(path.startsWith("global/")){
            new AlertDialog.Builder(a).setTitle("只读引用 · "+path).setMessage(before).setPositiveButton("关闭",null).show();
            return;
        }
        EditText field=a.field("输入内容",before,6);
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle(path).setView(field).setNegativeButton("取消",null);
        if(Workspace.profile(path))b.setMessage("授权工作区后，每轮都会发送本文件。请勿存入密钥。");
        if(path.endsWith("/tool.js")){
            field.setKeyListener(null);
            b.setMessage("源码只读。可让 Handy 在对话中修改并试跑。");
        }else b.setPositiveButton("预览",(d,i)->attempt(()->review(ws.userEdit(path,before,a.value(field)),null)));
        b.setNeutralButton("历史版本",(d,i)->history(Workspace.group(path)));
        if(Workspace.document(path)){
            b.setMessage("可将已保存的文本附加到当前对话。");
            b.setNeutralButton("更多",(d,i)->new AlertDialog.Builder(a)
                .setItems(new String[]{"作为附件","历史版本"},(v,n)->{if(n==0)a.desk.attach(before);else history(path);}).show());
        }
        b.show();
    }
    void showSkill(String id)throws Exception{
        String scope="skills/"+id+"/",guide=ws.read(scope+"SKILL.md");
        List<String> items=new ArrayList<>(Arrays.asList("查看或修改 SKILL.md","浏览全部文件","历史版本与恢复"));
        boolean script=ws.list("skills/"+id).contains("tool.js");
        if(script)items.add("在工作台试跑");
        if(!id.equals("skill-creator"))items.add("停用技能");
        new AlertDialog.Builder(a).setTitle(id).setItems(items.toArray(new String[0]),(d,i)->attempt(()->{
            if(i==0)edit(scope+"SKILL.md");
            else if(i==1)browse("skills/"+id);
            else if(i==2)history(scope);
            else if(script&&i==3){
                String[] parts=guide.split("\n",2);
                a.display(parts[0].replaceFirst("^#+ *",""),parts.length>1?parts[1]:parts[0],ws.code(id));
                if(!a.desk.material.isEmpty())a.input.setText(a.desk.material);
                a.desk.workbench();
            }else new AlertDialog.Builder(a).setTitle("停用这个技能？").setMessage("从当前索引移出，旧版本仍保留。已有对话可能包含其内容。")
                .setNegativeButton("取消",null).setPositiveButton("停用",(x,y)->attempt(()->{
                    ws.disable(id);changed();a.toast("已停用");
                })).show();
        })).setNegativeButton("关闭",null).show();
    }
    void history(String scope){
        attempt(()->{
            List<Integer> versions=ws.history(scope);
            String[] labels=new String[versions.size()];
            for(int i=0;i<labels.length;i++)labels[i]=versions.get(i)==0?"恢复出厂指南":(i==0?"当前 · ":"恢复到 ")+"版本 "+versions.get(i);
            new AlertDialog.Builder(a).setTitle("版本 · "+scope).setItems(labels,(d,i)->attempt(()->{
                if(i==0){a.toast("当前版本");return;}
                review(ws.restore(scope,versions.get(i)),null);
            })).setNegativeButton("取消",null).show();
        });
    }
    void changed(){
        if(a.desk.panel!=this)return;
        a.desk.allowed=false;a.desk.script="";a.desk.refresh();
        if(a.desk.past.length()==0&&a.desk.failed.isEmpty()&&a.desk.active==null)a.desk.reset();
    }
    void review(Workspace.Draft draft,TextView source){
        if(a.desk.panel!=this)return;
        attempt(()->{
            draft.validate();
            if(draft.needsTests()){
                a.toast("正在本地验证测试样例");
                a.pool.submit(()->{
                    try{draft.verify(a::execute);a.runOnUiThread(()->{if(!a.isDestroyed())review(draft,source);});}
                    catch(Exception e){a.runOnUiThread(()->a.toast("未通过检查 · "+e.getMessage()));}
                });return;
            }
            String preview=draft.preview();
            AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle("审阅变更 · "+draft.size()+" 个文件")
                .setMessage("− 移除　+ 新增　其余行保留。\n应用后授权的模型可读取，历史版本保留。\n"+preview)
                .setNegativeButton("取消",null)
                .setPositiveButton("全部应用",(d,i)->attempt(()->{
                    ws.commit(draft);changed();a.toast("已应用 · 可在历史版本中恢复");
                    if(source!=null){source.setText("已应用");source.setEnabled(false);}
                }));
            if(source!=null)b.setNeutralButton("放弃变更",(d,i)->{source.setText("已放弃");source.setEnabled(false);});
            b.show();
        });
    }
}
