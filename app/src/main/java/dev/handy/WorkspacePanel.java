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
                    if(Workspace.skillId(id))labels[i]=ws.read("skills/"+id+"/SKILL.md").split("\n",2)[0]+" · "+id.substring(2,8);
                }
            }
            new AlertDialog.Builder(a).setTitle(folder.isEmpty()?"Handy · 私有工作区":folder)
                .setItems(labels,(d,i)->attempt(()->{
                    String n=names.get(i);
                    if(folder.isEmpty()&&!Workspace.profile(n))browse(n);
                    else if(folder.equals("skills"))showSkill(n);
                    else edit(folder.isEmpty()?n:folder+"/"+n);
                })).setNegativeButton("关闭",null).show();
        });
    }
    void edit(String path)throws Exception{
        String before=ws.read(path);
        EditText field=a.field("输入内容",before,6);
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle(path).setView(field).setNegativeButton("取消",null);
        if(Workspace.profile(path))b.setMessage("允许使用工作区时，每轮会自动发送本文件。请勿存入密钥等敏感信息。");
        b.setPositiveButton("保存",(d,i)->attempt(()->commit(ws.userEdit(path,before,a.value(field)))));
        if(!Workspace.profile(path))b.setNeutralButton("作为附件",(d,i)->a.desk.attach(before));
        b.show();
    }
    void showSkill(String id)throws Exception{
        String guide=ws.read("skills/"+id+"/SKILL.md");
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle("技能说明").setMessage(guide)
            .setNegativeButton("关闭",null);
        if(Workspace.skillId(id)){
            String js=ws.code(id);
            b.setMessage(guide+"\n\n"+js);
            b.setPositiveButton("在工作台打开",(d,i)->{
                String[] parts=guide.split("\n",2);
                a.display(parts[0].substring(2),parts[1],js);
                if(!a.desk.material.isEmpty())a.input.setText(a.desk.material);
                a.desk.workbench();
            });
            b.setNeutralButton("停用",(d,i)->new AlertDialog.Builder(a).setTitle("移出模型可见的技能索引？")
                .setMessage("保留本地文件。已经进入对话的内容仍可能保留，请开启新对话。")
                .setNegativeButton("取消",null).setPositiveButton("停用",(x,y)->attempt(()->{
                    ws.disable(id);a.desk.allowed=false;a.desk.script="";a.desk.refresh();a.toast("已停用");
                })).show());
        }
        b.show();
    }
    void commit(Workspace.Draft draft)throws Exception{
        ws.commit(draft);
        a.desk.allowed=false;
        a.desk.refresh();
        a.toast(draft.skill()?"已启用 · 授权后可跨会话复用":"已保存 "+draft.path);
    }
    void review(Workspace.Draft draft,TextView source){
        new AlertDialog.Builder(a).setTitle(draft.skill()?"启用新技能？":"应用工作区变更？")
            .setMessage("授权工作区后，模型可读取这些内容。\n\n"+draft.preview())
            .setNegativeButton("取消",null)
            .setPositiveButton(draft.skill()?"启用":"应用",(d,i)->attempt(()->{
                commit(draft);
                if(source!=null){source.setText(draft.skill()?"已启用":"已应用");source.setEnabled(false);}
            })).show();
    }
}
