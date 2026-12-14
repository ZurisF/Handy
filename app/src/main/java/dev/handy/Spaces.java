package dev.handy;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Space ids, permissions and names are host metadata, never model-controlled paths. */
final class Spaces {
    static final String HOME="home";
    final Path root;
    final Workspace home;
    private final Workspace.Assets assets;
    Spaces(File files,Workspace.Assets assets)throws IOException{
        this.assets=assets;
        root=files.toPath().resolve("Spaces");
        if(Files.isSymbolicLink(root))throw new IOException("无效项目目录");
        Files.createDirectories(root);
        home=new Workspace(new File(files,"Handy"),assets);
    }
    Path dir(String id)throws IOException{
        if(!id.matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}"))throw new IOException("无效项目编号");
        return Versions.resolve(root,id);
    }
    Map<String,String> names()throws IOException{
        Map<String,String> names=new LinkedHashMap<>();
        names.put(HOME,"个人空间");
        try(DirectoryStream<Path> dirs=Files.newDirectoryStream(root)){
            for(Path p:dirs){
                String id=p.getFileName().toString();
                if(Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)&&Files.isRegularFile(p.resolve("name"),LinkOption.NOFOLLOW_LINKS))
                    names.put(id,Agent.read(Files.newInputStream(dir(id).resolve("name")),48));
            }
        }
        return names;
    }
    String create(String title,String description)throws IOException{
        synchronized(Spaces.class){
            title=title.trim();
            if(title.isEmpty()||title.length()>48||title.matches("(?s).*[\\p{Cc}\\p{Cf}].*"))throw new IOException("项目名称需为 1 至 48 字，不能含换行或控制字符");
            if(description.length()>2800)throw new IOException("项目简介最多 2800 字");
            for(String name:names().values())if(name.equalsIgnoreCase(title))throw new IOException("已有同名空间");
            String id=UUID.randomUUID().toString();
            Path path=dir(id);
            Files.createDirectory(path);
            new Workspace(path.toFile(),assets,home,"# "+title+"\n"+description.trim());
            Files.write(path.resolve("name"),title.getBytes(StandardCharsets.UTF_8),StandardOpenOption.CREATE_NEW);
            return id;
        }
    }
    Workspace open(String id,Set<String> shared)throws IOException{
        if(HOME.equals(id))return home;
        if(!names().containsKey(id))throw new IOException("项目不存在");
        Workspace ws=new Workspace(dir(id).toFile(),assets,home,null);
        ws.share(shared);
        return ws;
    }
}
