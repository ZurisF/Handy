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
        for(String p:new String[]{"../other","/etc/file","outputs/../../test.md","outputs/a/b/c/d/e.txt","outputs/..","skills/fake/../tool.js","AGENTS.md"}){
            denied(()->ws.begin().stage(new JSONObject().put("action","write").put("path",p).put("content","bad")));
        }
        Path current=ws.versions.revision(ws.versions.latest()); Files.createDirectories(current.resolve("outputs"));
        Files.createSymbolicLink(current.resolve("outputs/link.md"),current.resolve("MEMORY.md"));
        denied(()->ws.read("outputs/link.md"));
        denied(()->ws.begin().stage(new JSONObject().put("action","edit").put("path","AGENTS.md")));
        JSONObject write=new JSONObject().put("action","write").put("path","projects/a.md").put("content","hello");
        Workspace.Draft draft=ws.begin();draft.stage(write);
        denied(()->ws.read(draft.first()));ws.commit(draft);
        denied(()->ws.commit(draft));
        Workspace.Draft edit=ws.begin();edit.stage(write.put("action","edit").put("old","hello").put("replacement","bye"));
        ws.commit(edit);denied(()->ws.commit(edit));
        assert ws.read("projects/a.md").equals("bye");
        Chat create=new Chat(new JSONArray(),"create",true);
        create.bootstrap(ws);
        String[] seq={"{\"action\":\"read\",\"path\":\"skills/skill-creator/SKILL.md\"}",
            "{\"action\":\"write\",\"path\":\"skills/caps/SKILL.md\",\"content\":\"# Caps\"}",
            "{\"action\":\"write\",\"path\":\"skills/caps/tool.js\",\"content\":\"t=>t.toUpperCase()\"}",
            "{\"action\":\"exec\",\"skill\":\"caps\"}","draft"};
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
        repair.bootstrap(fresh());
        String[] repairSequence={"Preface "+seq[0],seq[0],seq[1],seq[2],"please approve",seq[3],"done"};
        int[] index={0};
        repair.run(h->repairSequence[index[0]++],Engine::run,s->{},"hello","");
        assert repair.draft!=null&&index[0]==7;
        ws.disable(id);denied(()->ws.code(id));assert !ws.bootstrap().contains("Caps");
        System.out.println("Workspace, bootstrap, approval and cross-session reuse PASS");
    }
}
