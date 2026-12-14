package dev.handy;

import java.io.*;
import java.util.*;
import org.json.*;

/** Literal substring search over the same scoped draft used by read and list. */
final class Search {
    private final Workspace.Draft files;
    private final ExternalFiles external;
    private final String query;
    private final JSONArray hits=new JSONArray();
    private int scanned,skipped,visited;
    private boolean truncated;
    Search(Workspace.Draft files,ExternalFiles external,String query)throws IOException{
        this.files=files;this.external=external;this.query=query.trim();
        if(this.query.isEmpty()||this.query.length()>120)throw new IOException("关键词需为 1 至 120 字");
    }
    static boolean file(String path){
        return Workspace.profile(path)||Workspace.document(path)||Workspace.skillFile(path)||
            (path.startsWith("global/")&&Workspace.skillFile("skills/"+path.substring(7)));
    }
    JSONObject find(String root)throws Exception{
        boolean tree=root.equals("external")||root.startsWith("external/");
        if(tree&&external==null)throw new IOException("没有已授权的外部目录");
        Deque<String> queue=new ArrayDeque<>();
        queue.add(root);
        while(!queue.isEmpty()){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            if(++visited>600||scanned>=256||hits.length()>=12){truncated=true;break;}
            String path=queue.removeFirst();
            ExternalFiles.Entry entry=tree?external.item(path):null;
            if(tree&&entry==null&&!path.equals("external"))throw new IOException("请重新列出外部目录");
            if(tree?!path.equals("external")&&!entry.folder:file(path)){
                scanned++;
                try{
                    String text=tree?external.read(path):files.read(path);
                    match(path,tree?entry.name:path,text);
                }catch(IOException e){
                    if(path.equals(root))throw e;
                    skipped++;
                    if(tree&&skipped>=3){truncated=true;break;}
                }
            }else if(tree){
                if(visited>96){truncated=true;break;}
                queue.addAll(external.list(path));
            }else{
                for(String n:files.list(path))queue.addLast(path.isEmpty()?n:path+"/"+n);
            }
        }
        return new JSONObject().put("matches",hits).put("scanned",scanned)
            .put("skipped",skipped).put("truncated",truncated);
    }
    private int index(String value){
        for(int i=0;i<=value.length()-query.length();i++)
            if(value.regionMatches(true,i,query,0,query.length()))return i;
        return -1;
    }
    private void match(String path,String name,String text)throws Exception{
        int pos=index(text);
        if(pos<0&&index(name)<0)return;
        JSONObject hit=new JSONObject().put("path",path).put("name",name);
        if(pos>=0){
            int line=1;
            for(int i=0;i<pos;i++)if(text.charAt(i)=='\n')line++;
            hit.put("line",line).put("snippet",text.substring(Math.max(0,pos-45),Math.min(text.length(),pos+query.length()+65)));
        }
        hits.put(hit);
    }
}
