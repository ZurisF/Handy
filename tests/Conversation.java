package dev.handy;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicInteger;

final class Conversation {
    static void verify()throws Exception{
        JSONArray past=new JSONArray().put(Agent.msg("user","codeword")).put(Agent.msg("assistant","blue"));
        AtomicInteger calls=new AtomicInteger(),runs=new AtomicInteger();
        Chat chat=new Chat(past,"calculate",true);
        Gateway retry=new Gateway(h->{
            assert h.toString().contains("blue");
            switch(calls.incrementAndGet()){
                case 1:throw Gateway.status(429,"3");
                case 2:return "{\"action\":\"read\"}";
                case 3:assert h.toString().contains("sample");return "{\"action\":\"exec\",\"code\":\"s=>s.toUpperCase()\"}";
                case 4:throw Gateway.status(502,null);
                case 5:throw new SocketTimeoutException();
                default:assert h.toString().contains("SAMPLE");return "done";
            }
        },ms->{if(calls.get()==1)assert ms>=3000;},x->{});
        chat.run(retry,(js,s)->{runs.incrementAndGet();return Engine.run(js,s);},x->{},"sample","");
        assert runs.get()==1 && retry.calls==6 && chat.answer.equals("done") && chat.result.equals("SAMPLE");
        for(int n:new int[]{400,401,403,404,408,429,500,503,504}){
            Gateway down=new Gateway(h->{throw Gateway.status(n,null);},ms->{},s->{});
            try{down.reply(past);throw new AssertionError();}catch(Gateway.Failure expected){}
            assert down.calls==(n>=408?3:1);
        }
        assert !Gateway.status(429,"80").temporary;
        Gateway empty=new Gateway(h->" ",ms->{},s->{});
        try{empty.reply(past);throw new AssertionError();}catch(IOException expected){}
        assert empty.calls==3;
        empty.cancel();
        try{empty.reply(past);throw new AssertionError();}catch(InterruptedException expected){}
        Gateway bounded=new Gateway(h->"ok",ms->{},s->{});
        for(int i=0;i<9;i++)bounded.reply(past);
        try{bounded.reply(past);throw new AssertionError();}catch(IOException expected){}
        assert bounded.calls==9;
        Chat repair=new Chat(new JSONArray(),"modify",true);
        String[] script={"\"read\"","function(text){return text;}","\"exec\",\"code\":\"s=>s.trim()\"","ok"};
        AtomicInteger i=new AtomicInteger();
        repair.run(h->{
            int j=i.getAndIncrement();
            return j%2==0?"{\"action\":"+script[j]+"}":script[j];
        },Engine::run,s->{}," x ","");
        assert repair.answer.equals("ok")&&repair.result.equals("x");
        System.out.println("Chat, retries, cancellation, request limits PASS");
    }
}
