package dev.handy;

import java.net.URL;
import java.io.*;
import org.json.JSONArray;

public class LiveWorkspace {
    public static void main(String[] args)throws Exception{
        String key=new BufferedReader(new InputStreamReader(System.in)).readLine();
        Workspace ws=Bootstrap.fresh();
        ws.commit(ws.userEdit("MEMORY.md","","测试代号：青竹"));
        String id="";
        for(int i=0;i<2;i++){
            String q=i==0?"创建并提交一个可复用技能，名称为大写转换，功能是把附件中的英文转为大写。请先阅读创建指南，再试跑、提交技能草稿。":
                "说出记忆里的测试代号。查找并复用已启用的大写转换技能处理附件，直接按技能 id 调用，不要重新编写代码。";
            Gateway api=new Gateway(new URL("https://api.huaie.xyz/v1/chat/completions"),key,args[0],System.out::println);
            Chat chat=new Chat(new JSONArray(),q,true);
            chat.bootstrap(ws);
            chat.run(api,Engine::run,System.out::println,i==0?"hello":"second","");
            System.out.println("answer="+chat.answer+" result="+chat.result+" calls="+api.calls);
            if(i==0){
                if(chat.draft==null||!chat.draft.skill()||!"HELLO".equals(chat.result))throw new AssertionError();
                id=ws.commit(chat.draft);
            }else if(!"SECOND".equals(chat.result)||!chat.answer.contains("青竹")||!ws.code(id).equals(chat.code))throw new AssertionError();
        }
    }
}
