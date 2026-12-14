package dev.handy;
import org.json.JSONObject;
public class Check {
 public static void main(String[] args)throws Exception{
    assert Engine.run("t=>t.trim()"," 你好 ").equals("你好");
    assert Engine.run("t=>typeof Packages+' '+typeof java+' '+typeof fetch","").equals("undefined undefined undefined");
    for(String bad:new String[]{"t=>{while(true){}}","t=>java.lang.System.exit(0)","t=>({})","t=>'x'.repeat(24001)"}){
        try{Engine.run(bad,"");throw new AssertionError(bad);}catch(RuntimeException expected){}
    }
    Agent a=new Agent();
    String[] actions={"read","exec","exec","finish"};
    int[] turn={0};
    a.teach(h->{
        int i=turn[0]++;
        if(i==2) assert h.toString().contains("error");
        return new JSONObject().put("action",actions[i]).put("code",i==1?"broken":"s=>s.toUpperCase()").toString();
    },Engine::run,System.out::println,"upper","hello","");
    assert a.result.equals("HELLO");
    assert Engine.run(a.code,"new").equals("NEW");
    try {new Agent().teach(h->"{\"action\":\"read\"}",Engine::run,s->{},"","","");throw new AssertionError();}
    catch(java.io.IOException expected){assert expected.getMessage().contains("6");}
    Conversation.verify();
    Bootstrap.verify();
    Evolution.verify();
    SpacesCheck.check();
    External.verify();
    System.out.println("PASS");
 }
}
