package dev.handy;

import java.io.*;
import java.net.URL;
import org.json.JSONArray;

public class LiveExternal {
    public static void main(String[] args)throws Exception{
        String key=new BufferedReader(new InputStreamReader(System.in)).readLine();
        Chat chat=new Chat(new JSONArray(),"请从外部目录逐层查找 Notes 里的 demo.txt，用 exec 直接以这个文件为输入，将其中英文大写并显示结果。",false);
        chat.bootstrap(Bootstrap.fresh());
        chat.mount(new External.Sample());
        Gateway model=new Gateway(new URL("https://api.huaie.xyz/v1/chat/completions"),key,args[0],System.out::println);
        chat.run(model,Engine::run,System.out::println,"wrong","");
        System.out.println(chat.result);
        if(!"HANDY EXTERNAL SAMPLE 42".equals(chat.result)||!"Handy external sample 42".equals(chat.executedInput))throw new AssertionError();
    }
}
