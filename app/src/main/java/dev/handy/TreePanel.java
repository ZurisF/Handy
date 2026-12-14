package dev.handy;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.util.*;

final class TreePanel {
    static final int PICK=5;
    private final Main a;
    private final Desk desk;
    private final ContentResolver resolver;
    TreeSource selected;
    private final SharedPreferences links;
    private final String key;
    TreePanel(Desk desk){
        this.desk=desk;a=desk.a;resolver=a.getContentResolver();
        links=a.getSharedPreferences("directory-links",0);
        key=desk.spaceId;
        if(!links.contains(Spaces.HOME)){
            Set<String> old=new HashSet<>();
            for(UriPermission p:resolver.getPersistedUriPermissions())
                if(p.isReadPermission()&&DocumentsContract.isTreeUri(p.getUri()))old.add(p.getUri().toString());
            links.edit().putStringSet(Spaces.HOME,old).apply();
        }
    }
    private Set<String> bound(){
        return new HashSet<>(links.getStringSet(key,Collections.emptySet()));
    }
    TreeSource forRequest(){
        if(selected==null||!bound().contains(selected.tree.toString()))return null;
        return selected;
    }
    private void unlink(Uri tree,boolean all){
        SharedPreferences.Editor edit=links.edit();
        for(String id:links.getAll().keySet())if(all||id.equals(key)){
            Set<String> values=new HashSet<>(links.getStringSet(id,Collections.emptySet()));
            if(values.remove(tree.toString()))edit.putStringSet(id,values);
        }
        edit.apply();
    }
    String title(TreeSource source){
        String id=DocumentsContract.getTreeDocumentId(source.tree);
        return id+" · "+source.tree.getAuthority();
    }
    void open(){
        List<TreeSource> sources=new ArrayList<>();
        List<String> names=new ArrayList<>();
        names.add("＋ 为当前空间关联只读目录");
        Set<String> allowed=bound();
        for(UriPermission p:resolver.getPersistedUriPermissions()){
            if(!p.isReadPermission()||!DocumentsContract.isTreeUri(p.getUri())||!allowed.contains(p.getUri().toString()))continue;
            TreeSource src=new TreeSource(resolver,p.getUri());
            sources.add(src);
            names.add((selected!=null&&selected.tree.equals(src.tree)?"✓ ":"")+title(src));
        }
        new AlertDialog.Builder(a).setTitle(desk.spaceName+" · 只读目录").setItems(names.toArray(new String[0]),(d,i)->{
            if(i==0){
                Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                a.startActivityForResult(intent,PICK);
            }else options(sources.get(i-1));
        }).setNegativeButton("关闭",null).show();
    }
    void picked(Uri tree){
        try{
            if(!DocumentsContract.isTreeUri(tree))throw new IllegalArgumentException();
            resolver.takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Set<String> values=bound();values.add(tree.toString());
            links.edit().putStringSet(key,values).apply();
            options(new TreeSource(resolver,tree));
        }catch(RuntimeException error){a.toast("无法保留读权限，请重新选择目录");}
    }
    void change(TreeSource source){
        selected=source;desk.allowed=false;desk.refresh();
        a.toast(source==null?"已断开 · 如需清空已读内容，请新建对话":"已选择 · 发送时确认是否允许模型读取");
    }
    private void options(TreeSource src){
        boolean attached=selected!=null&&src.tree.equals(selected.tree);
        new AlertDialog.Builder(a).setTitle(title(src))
            .setItems(new String[]{"本地浏览",attached?"从本次对话断开":"选择给本次对话","解除当前空间关联","撤销所有空间对此目录的授权"},(d,i)->{
                if(i==0)browse(new ExternalFiles(src),"external",title(src));
                if(i==1)change(attached?null:src);
                if(i==2){
                    unlink(src.tree,false);
                    if(attached)change(null);
                    boolean used=false;
                    for(String id:links.getAll().keySet())if(links.getStringSet(id,Collections.emptySet()).contains(src.tree.toString()))used=true;
                    if(!used)try{resolver.releasePersistableUriPermission(src.tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
                    catch(SecurityException ignored){}
                    a.toast("已解除当前空间关联");
                }
                if(i==3)new AlertDialog.Builder(a).setTitle("撤销 Handy 对此目录的读取权限？")
                    .setMessage("原文件保持不变。已读内容可能保留在附件、对话或模型服务商处。")
                    .setNegativeButton("取消",null).setPositiveButton("撤销",(x,y)->{
                        try{
                            resolver.releasePersistableUriPermission(src.tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            unlink(src.tree,true);a.toast("目录授权已撤销");
                        }catch(RuntimeException e){a.toast("撤销失败，请检查系统授权");}
                        if(attached)change(null);
                    }).show();
            }).setNegativeButton("关闭",null).show();
    }
    // Provider queries can block, and a late callback must never attach a file by itself.
    private int generation;
    private interface Query {Runnable fetch()throws Exception;}
    private void load(Query query){
        int id=++generation;
        AlertDialog dialog=new AlertDialog.Builder(a).setMessage("正在读取…").setNegativeButton("取消",null).create();
        dialog.setOnDismissListener(d->{if(generation==id)generation++;});dialog.show();
        Thread worker=new Thread(()->{
            try{
                Runnable show=query.fetch();
                a.runOnUiThread(()->{
                    if(a.desk!=desk||id!=generation||a.isDestroyed()||!dialog.isShowing())return;
                    dialog.dismiss();show.run();
                });
            }catch(Exception e){
                a.runOnUiThread(()->{
                    if(a.desk!=desk||id!=generation||a.isDestroyed()||!dialog.isShowing())return;
                    dialog.dismiss();a.toast(e.getMessage());
                });
            }
        },"SAF-preview");
        worker.start();
    }
    private void browse(ExternalFiles files,String path,String name){
        load(()->{
            List<String> ids=files.list(path);
            String[] labels=new String[ids.size()];
            for(int i=0;i<labels.length;i++){
                ExternalFiles.Entry item=files.item(ids.get(i));
                labels[i]=(item.folder?"▸ ":"")+item.name;
            }
            return ()->{
                if(ids.isEmpty()){a.toast("没有支持的文本文件或子目录");return;}
                new AlertDialog.Builder(a).setTitle(name).setItems(labels,(d,i)->{
                    String key=ids.get(i);
                    ExternalFiles.Entry entry=files.item(key);
                    if(entry.folder)browse(files,key,entry.name);
                    else load(()->{
                        String text=files.read(key);
                        return ()->new AlertDialog.Builder(a).setTitle(entry.name).setMessage(text)
                            .setNegativeButton("关闭",null).setPositiveButton("作为附件",(x,y)->desk.attach(text)).show();
                    });
                }).setNegativeButton("关闭",null).show();
            };
        });
    }
}
