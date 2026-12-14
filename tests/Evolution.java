package dev.handy;

import java.nio.file.*;
import org.json.*;
import java.io.IOException;

final class Evolution {
    static JSONObject write(String path,String data)throws Exception{
        return new JSONObject().put("action","write").put("path",path).put("content",data);
    }
    static JSONObject edit(String path,String old,String replacement)throws Exception{
        return new JSONObject().put("action","edit").put("path",path).put("old",old).put("replacement",replacement);
    }
    static void verify()throws Exception{
        Workspace ws=Bootstrap.fresh();
        String group="skills/notes/",guide=group+"SKILL.md",js=group+"tool.js";
        Workspace.Draft first=ws.begin();
        first.stage(write(guide,"# Notes\nUse concise titles."));
        first.stage(write(group+"references/example.md","Example"));
        first.stage(write("projects/one.md","A"));
        Chat markdown=new Chat(new JSONArray(),"teach me",false);
        markdown.bootstrap(ws);
        String[] steps={write("skills/plain/SKILL.md","# Example").toString(),"ready"};
        int[] turn={0};
        markdown.run(h->steps[turn[0]++],(j,t)->{throw new AssertionError("unexpected exec");},s->{},"","");
        assert markdown.draft!=null&&markdown.result==null;
        assert !ws.bootstrap().contains("Example");
        assert first.list(group+"references").contains("example.md");
        Bootstrap.denied(()->ws.read(guide));
        ws.commit(first);
        int before=ws.versions.latest();
        assert ws.bootstrap().contains("Notes");
        Bootstrap.denied(()->ws.code("notes"));
        Workspace.Draft change=ws.begin();
        change.stage(edit(guide,"concise","short"));
        change.stage(write(js,"s=>s.trim()"));
        change.stage(write(group+"tests/cases.json","[{\"input\":\" x \",\"expected\":\"X\"}]"));
        Bootstrap.denied(()->ws.commit(change));
        change.passed(change.code("notes"));
        Bootstrap.denied(()->change.verify(Engine::run));
        Bootstrap.denied(()->ws.commit(change));
        change.stage(edit(js,"trim()","trim().toUpperCase()"));
        Bootstrap.denied(()->change.verify(Engine::run));
        change.passed(change.code("notes"));change.verify(Engine::run);
        assert change.preview().contains("− Use concise")&&change.preview().contains("+ Use short");
        ws.commit(change);
        int after=ws.versions.latest();
        assert Engine.run(ws.code("notes")," hi ").equals("HI");
        ws.commit(ws.userEdit("projects/one.md","A","B"));
        ws.commit(ws.restore(group,before));
        assert ws.read(guide).contains("concise")&&ws.read("projects/one.md").equals("B");
        Bootstrap.denied(()->ws.read(js));
        ws.commit(ws.restore(group,after));
        assert ws.read(guide).contains("short")&&ws.read(js).contains("toUpperCase");
        String creator=Workspace.CREATOR+"SKILL.md",original=ws.read(creator);
        Workspace.Draft teach=ws.begin();
        teach.stage(edit(creator,original,original+"\nTEST"));
        teach.stage(write(Workspace.CREATOR+"references/extra.md","sample"));
        ws.commit(teach);ws.commit(ws.restore(Workspace.CREATOR,0));
        assert original.equals(ws.read(creator));
        Bootstrap.denied(()->ws.read(Workspace.CREATOR+"references/extra.md"));
        Bootstrap.denied(()->ws.disable("skill-creator"));
        for(String forbidden:new String[]{"skills/foo/../../bad.md","skills/notes/enabled","external/1","skills/notes/tests/evil.js","skills/../SKILL.md",".versions/1/AGENTS.md"})
            Bootstrap.denied(()->ws.begin().stage(write(forbidden,"no")));
        Workspace.Draft conflict=ws.begin();
        conflict.stage(write("projects/new.md","A"));conflict.stage(edit(guide,"short","tiny"));
        ws.commit(ws.userEdit("MEMORY.md","","Bamboo"));
        Bootstrap.denied(()->ws.commit(conflict));
        Bootstrap.denied(()->ws.read("projects/new.md"));
        assert ws.read(guide).contains("short");
        // Upgrade a pre-0.4 installation without modifying the old files.
        Path old=Files.createTempDirectory(Paths.get("build"),"upgrade-");
        String id="s-"+java.util.UUID.randomUUID();
        Path skill=Files.createDirectories(old.resolve("skills/"+id));
        Files.writeString(old.resolve("MEMORY.md"),"remember");
        Files.writeString(skill.resolve("enabled"),"1");
        Files.writeString(skill.resolve("SKILL.md"),"# Old");
        Files.writeString(skill.resolve("tool.js"),"x=>x");
        Workspace migrated=new Workspace(old.toFile());
        assert migrated.code(id).equals("x=>x")&&migrated.read("MEMORY.md").equals("remember");
        assert Files.exists(skill.resolve("enabled"));
        System.out.println("Markdown, regression cases, version restore, factory reset, conflicts and upgrade PASS");
    }
}
