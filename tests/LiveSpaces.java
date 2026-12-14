package dev.handy;

import java.io.*;
import java.net.URL;
import java.nio.file.*;
import java.util.Collections;
import org.json.JSONArray;

public class LiveSpaces {
    public static void main(String[] args)throws Exception{
        String key=new BufferedReader(new InputStreamReader(System.in)).readLine();
        Spaces spaces=SpacesCheck.create(Files.createTempDirectory(Paths.get("build"),"live-spaces-"));
        Workspace a=spaces.open(spaces.create("甲","研究笔记"),Collections.emptySet());
        Workspace b=spaces.open(spaces.create("乙","研究笔记"),Collections.emptySet());
        SpacesCheck.save(a,SpacesCheck.NOTE,"样品代号：银杏");
        SpacesCheck.save(b,SpacesCheck.NOTE,"样品代号：枫叶");
        for(Workspace ws:new Workspace[]{a,b}){
            String expected=ws==a?"银杏":"枫叶",other=ws==a?"枫叶":"银杏";
            Chat chat=new Chat(new JSONArray(),"请用 search 在 projects 里全文搜索关键词「样品代号」，只回答当前项目名和代号。",false);
            chat.bootstrap(ws);
            Gateway model=new Gateway(new URL("https://api.huaie.xyz/v1/chat/completions"),key,args[0],System.out::println);
            boolean[] searched={false};
            chat.run(model,Engine::run,s->{if(s.startsWith("搜索 "))searched[0]=true;System.out.println(s);},"","");
            System.out.println(chat.answer);
            if(!searched[0]||!chat.answer.contains(expected)||chat.history.toString().contains(other))throw new AssertionError();
        }
    }
}
