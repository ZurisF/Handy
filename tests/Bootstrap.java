package dev.handy;
import java.io.*;
import java.nio.file.*;
import org.json.*;

final class Bootstrap {
    interface Action{void call()throws Exception;}
    static void denied(Action action)throws Exception{
        try{action.call();throw new AssertionError("unexpected access");}catch(IOException expected){}
    }
    static Workspace fresh()throws Exception{
        return new Workspace(Files.createTempDirectory(Paths.get("build"),"workspace-").toFile());
    }
    static void verify()throws Exception{
        File dir=Files.createTempDirectory(Paths.get("build"),"restart-").toFile();
        Workspace w=new Workspace(dir);
        w.commit(w.userEdit("MEMORY.md","","青竹"));
        w.commit(w.userEdit("AGENTS.md",Workspace.GUIDE,"custom guide"));
        Workspace ws=new Workspace(dir);
        assert ws.bootstrap().contains("青竹")&&ws.bootstrap().contains("custom guide");
        assert !ws.bootstrap().contains("明确输入和输出");
        for(String p:new String[]{"../other","/etc/file","outputs/../../test.md","outputs/a/b.txt","outputs/..","skills/fake/tool.js","AGENTS.md"}){
            denied(()->ws.propose(new JSONObject().put("action","write").put("path",p).put("content","bad"),null));
        }
        Files.createSymbolicLink(dir.toPath().resolve("outputs/link.md"),dir.toPath().resolve("MEMORY.md"));
        denied(()->ws.read("outputs/link.md"));
        denied(()->ws.propose(new JSONObject().put("action","edit").put("path","AGENTS.md"),null));
        JSONObject write=new JSONObject().put("action","write").put("path","projects/a.md").put("content","hello");
        Workspace.Draft draft=ws.propose(write,null);
        denied(()->ws.read(draft.path));ws.commit(draft);
        denied(()->ws.commit(draft));
        Workspace.Draft edit=ws.propose(write.put("action","edit").put("old","hello").put("replacement","bye"),null);
        ws.commit(edit);denied(()->ws.commit(edit));
        assert ws.read("projects/a.md").equals("bye");
        Chat create=new Chat(new JSONArray(),"create",true);
        create.bootstrap(ws);
        String[] seq={"{\"action\":\"read\",\"path\":\"skills/skill-creator/SKILL.md\"}",
            "{\"action\":\"exec\",\"code\":\"t=>t.toUpperCase()\"}",
            "{\"action\":\"propose_skill\",\"name\":\"Caps\",\"description\":\"Uppercase\"}","draft"};
        int[] count={0};
        create.run(h->seq[count[0]++],Engine::run,System.out::println,"hi","");
        assert create.result.equals("HI")&&!ws.bootstrap().contains("Caps");
        String id=ws.commit(create.draft);
        Chat reuse=new Chat(new JSONArray(),"reuse",true);
        reuse.bootstrap(new Workspace(dir));
        assert reuse.history.toString().contains("Caps")&&!reuse.history.toString().contains("toUpperCase");
        reuse.run(h->h.length()==2?"{\"action\":\"exec\",\"skill\":\""+id+"\"}":"done",Engine::run,s->{},"new","");
        assert reuse.result.equals("NEW");
        Chat file=new Chat(new JSONArray(),"use document",false);
        file.bootstrap(ws);
        file.run(h->h.length()==2?"{\"action\":\"exec\",\"path\":\"projects/a.md\",\"skill\":\""+id+"\"}":"done",Engine::run,s->{},"wrong","");
        assert file.result.equals("BYE")&&file.executedInput.equals("bye");
        Chat deniedSession=new Chat(new JSONArray(),"plain",false);
        deniedSession.run(h->h.length()==2?"{\"action\":\"read\",\"path\":\"MEMORY.md\"}":"done",Engine::run,s->{},"input","");
        assert !deniedSession.history.toString().contains("青竹");
        assert deniedSession.history.toString().contains("Workspace disabled");
        Chat repair=new Chat(new JSONArray(),"create",true);
        repair.bootstrap(ws);
        String[] repairSequence={"Preface "+seq[0],seq[0],seq[1],"please approve",seq[2],"done"};
        int[] index={0};
        repair.run(h->repairSequence[index[0]++],Engine::run,s->{},"hello","");
        assert repair.draft!=null&&index[0]==6;
        ws.disable(id);denied(()->ws.code(id));assert !ws.bootstrap().contains("Caps");
        System.out.println("Workspace, bootstrap, approval and cross-session reuse PASS");
    }
}
