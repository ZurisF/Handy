package dev.handy;

import java.io.IOException;
import java.util.*;
import org.json.*;

final class External {
    static final class Sample implements ExternalFiles.Source {
        boolean revoked;
        int reads;
        public List<ExternalFiles.Entry> children(String parent)throws IOException{
            if(revoked)throw new IOException("revoked");
            if(parent==null)return Arrays.asList(
                new ExternalFiles.Entry("provider-secret","Notes",true),
                new ExternalFiles.Entry("hidden",".env.txt",false),
                new ExternalFiles.Entry("secret","credentials.json",false),
                new ExternalFiles.Entry("fake","../fake.txt",false),
                new ExternalFiles.Entry("other","photo.jpg",false));
            assert parent.equals("provider-secret");
            return Collections.singletonList(new ExternalFiles.Entry("entry-id","demo.txt",false));
        }
        public String read(String id)throws IOException{
            if(revoked)throw new IOException("revoked");
            assert id.equals("entry-id");reads++;
            return "Handy external sample 42";
        }
    }
    static void verify()throws Exception{
        Sample src=new Sample();
        ExternalFiles files=new ExternalFiles(src);
        Bootstrap.denied(()->files.read("external/2"));
        assert files.index("external").length()==1;
        assert !files.index("external").toString().contains("provider-secret");
        assert files.index("external/1").getJSONObject(0).getString("name").equals("demo.txt");
        assert files.read("external/2").contains("42");
        for(String invalid:new String[]{"external","external/1","external/../2","content://x","entry-id"})
            Bootstrap.denied(()->files.read(invalid));
        Workspace ws=Bootstrap.fresh();
        Chat plain=new Chat(new JSONArray(),"plain",false);
        Bootstrap.denied(()->plain.mount(src));
        Bootstrap.denied(()->ws.begin().stage(new JSONObject().put("action","write").put("path","external/2").put("content","changed")));
        Chat c=new Chat(new JSONArray(),"read",false);c.bootstrap(ws);c.mount(src);
        String[] steps={"{\"action\":\"list\",\"path\":\"external\"}",
            "{\"action\":\"list\",\"path\":\"external/1\"}",
            "{\"action\":\"read\",\"path\":\"external/2\"}",
            "{\"action\":\"exec\",\"path\":\"external/2\",\"code\":\"t=>t.toUpperCase()\"}","done"};
        int[] i={0};
        c.run(h->{assert !h.toString().contains("provider-secret");return steps[i[0]++];},Engine::run,s->{},"wrong","");
        assert "HANDY EXTERNAL SAMPLE 42".equals(c.result)&&src.reads==3;
        src.revoked=true;Bootstrap.denied(()->files.read("external/2"));
        System.out.println("Read-only folder, selection, opaque handles and revocation PASS");
    }
}
