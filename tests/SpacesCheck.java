package dev.handy;

import java.nio.file.*;
import java.util.*;
import org.json.*;

final class SpacesCheck {
    static final String NOTE="projects/research/2026/Dec/log.md";
    static Spaces create(Path path)throws Exception{
        return new Spaces(path.toFile(),name->Files.newInputStream(Paths.get("app/src/main/assets",name)));
    }
    static void save(Workspace ws,String path,String data)throws Exception{
        Workspace.Draft d=ws.begin();
        d.stage(Evolution.write(path,data));
        ws.commit(d);
    }
    static void check()throws Exception{
        Path temp=Files.createTempDirectory(Paths.get("build"),"spaces-");
        Spaces spaces=create(temp);
        Workspace home=spaces.home;
        home.commit(home.userEdit("MEMORY.md","","home-confidential"));
        save(home,"skills/other/SKILL.md","# Do not share");
        Workspace.Draft common=home.begin();
        common.stage(Evolution.write("skills/style/SKILL.md","# Shared headings"));
        common.stage(Evolution.write("skills/style/tool.js","s=>s.trim()"));
        common.passed("s=>s.trim()");
        home.commit(common);
        String alpha=spaces.create("Alpha","项目甲"),beta=spaces.create("Beta","项目乙");
        Bootstrap.denied(()->spaces.create("alpha","重复"));
        Bootstrap.denied(()->spaces.open("../Handy",Collections.emptySet()));
        Workspace a=spaces.open(alpha,Collections.singleton("style"));
        Workspace b=spaces.open(beta,Collections.emptySet());
        assert !a.bootstrap().contains("home-confidential")&&!a.bootstrap().contains("Do not share");
        assert a.bootstrap().contains("Shared headings")&&a.bootstrap().contains("项目甲");
        assert !b.bootstrap().contains("Shared headings")&&!b.bootstrap().contains("项目甲");
        assert a.code("global/style").equals("s=>s.trim()");
        Bootstrap.denied(()->a.read("global/other/SKILL.md"));
        Bootstrap.denied(()->a.read("global/style/../../MEMORY.md"));
        Bootstrap.denied(()->b.code("global/style"));
        Bootstrap.denied(()->a.begin().stage(Evolution.edit("global/style/SKILL.md","Shared","bad")));
        save(a,"skills/style/SKILL.md","# Local version");
        assert a.read("skills/style/SKILL.md").contains("Local");
        assert a.read("global/style/SKILL.md").contains("Shared");
        assert a.begin().list("global").equals(Collections.singletonList("style"));
        Workspace.Draft d=a.begin();
        d.stage(Evolution.write(NOTE,"first\n武汉 Agent\nthird"));
        d.stage(Evolution.edit("PROJECT.md","项目甲","进度甲"));
        assert d.list("projects").contains("research");
        JSONObject hit=new Search(d,null,"agent").find("projects").getJSONArray("matches").getJSONObject(0);
        assert hit.getInt("line")==2&&hit.getString("path").equals(NOTE)&&hit.getString("snippet").contains("武汉");
        Bootstrap.denied(()->b.commit(d));
        a.commit(d);
        Bootstrap.denied(()->b.read(NOTE));
        Bootstrap.denied(()->a.read("projects/../../Beta/MEMORY.md"));
        Bootstrap.denied(()->new Search(a.begin(),null,"hello").find("external"));
        Bootstrap.denied(()->new Search(a.begin(),null,"hello").find("../"));
        assert new Search(b.begin(),null,"武汉").find("").getJSONArray("matches").length()==0;
        assert new Search(a.begin(),null,"武汉").find("").getJSONArray("matches").length()==1;
        assert new Search(a.begin(),null,"home-confidential").find("").getJSONArray("matches").length()==0;
        assert new Search(a.begin(),new ExternalFiles(new External.Sample()),"sample").find("external").getJSONArray("matches").length()==1;
        Spaces restart=create(temp);
        Workspace reopened=restart.open(alpha,Collections.emptySet());
        assert reopened.bootstrap().contains("进度甲")&&!reopened.bootstrap().contains("武汉");
        assert reopened.read(NOTE).contains("武汉");
        Chat chat=new Chat(new JSONArray(),"找武汉",false);
        chat.bootstrap(reopened);
        chat.run(h->{
            if(h.length()==2)return "{\"action\":\"search\",\"query\":\"武汉\",\"path\":\"projects\"}";
            assert h.getJSONObject(3).getString("content").contains("log.md");
            return "found";
        },Engine::run,s->{},"","");
        assert chat.answer.equals("found");
        System.out.println("Spaces, nested paths, draft ownership, search, shared skills and restart PASS");
    }
}
