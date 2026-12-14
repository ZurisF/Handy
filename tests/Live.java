package dev.handy;
import java.net.URL;
import org.json.JSONArray;
public class Live {
 public static void main(String[] args)throws Exception{
    String key=new java.io.BufferedReader(new java.io.InputStreamReader(System.in)).readLine();
    JSONArray history=new JSONArray();
    String sample="A,12\nB,5\nA,8";
    String previous="";
    for(String q:new String[]{"请记住这次练习代号为青竹。只回复代号。","代号是什么？请再用脚本把附件按首列分组加总，输出 A=20 这样的格式。","沿用刚才的脚本，改成按总数降序，只保留第一名。"}){
        Gateway api=new Gateway(new URL("https://api.huaie.xyz/v1/chat/completions"),key,args[0],System.out::println);
        Chat chat=new Chat(history,q,true);
        if(args.length>1)api=new Gateway(h->{
            String body=new org.json.JSONObject().put("model",args[0]).put("messages",h)
              .put("stream",false).put("max_tokens",3000).toString();
            Process proc=new ProcessBuilder("curl","-sS","--noproxy","*","--max-time","65","-K","-","-w","%{http_code}","https://api.huaie.xyz/v1/chat/completions").start();
            try(java.io.OutputStream out=proc.getOutputStream()){
                out.write(("header = \"Authorization: Bearer "+key+"\"\nheader = \"Content-Type: application/json\"\ndata-binary = "+org.json.JSONObject.quote(body)+"\n").getBytes("UTF-8"));
            }
            String buf=Agent.read(proc.getInputStream(),180000);
            int n=Integer.parseInt(buf.substring(buf.length()-3));
            if(n!=200)throw Gateway.status(n,null);
            return new org.json.JSONObject(buf.substring(0,buf.length()-3)).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
        },Thread::sleep,System.out::println);
        chat.run(api,Engine::run,System.out::println,sample,previous);
        System.out.println("answer="+chat.answer+" output="+chat.result+" requests="+api.calls);
        if(chat.code!=null){previous=chat.code;System.out.println("reuse="+Engine.run(previous,"B,12\nA,7\nB,9"));}
        history.put(Agent.msg("user",q)).put(Agent.msg("assistant",chat.answer+" "+chat.result));
    }
 }
}
