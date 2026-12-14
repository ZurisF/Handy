package dev.handy;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Immutable revisions. Only a completed, atomically renamed directory is visible. */
final class Versions {
    private final Path store;
    Versions(Path root)throws IOException{
        if(Files.isSymbolicLink(root))throw new IOException("无效工作区");
        store=root.resolve(".versions");
        if(Files.isSymbolicLink(store))throw new IOException("无效版本目录");
        Files.createDirectories(store);
    }
    List<Integer> all()throws IOException{
        List<Integer> ids=new ArrayList<>();
        try(DirectoryStream<Path> ds=Files.newDirectoryStream(store)){
            for(Path p:ds)if(p.getFileName().toString().matches("[0-9]{1,9}")&&Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))
                ids.add(Integer.parseInt(p.getFileName().toString()));
        }
        ids.sort(Collections.reverseOrder());return ids;
    }
    int latest()throws IOException{
        List<Integer> ids=all();return ids.isEmpty()?0:ids.get(0);
    }
    Path revision(int n){return store.resolve(Integer.toString(n));}
    static Path resolve(Path dir,String name)throws IOException{
        Path out=dir;
        if(Files.isSymbolicLink(out))throw new IOException("无效目录");
        for(String part:name.split("/",-1)){
            if(!part.matches("[\\p{L}\\p{N}_-][\\p{L}\\p{N}_. -]{0,79}"))throw new IOException("无效路径");
            out=out.resolve(part);
            if(Files.isSymbolicLink(out))throw new IOException("禁止符号链接");
        }
        return out;
    }
    static String load(Path dir,String path)throws IOException{
        Path p=resolve(dir,path);
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))throw new IOException("文件不存在");
        return Agent.read(Files.newInputStream(p),Workspace.limit(path));
    }
    static List<String> files(Path dir)throws IOException{
        List<String> out=new ArrayList<>();
        if(Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)){
            try(java.util.stream.Stream<Path> stream=Files.walk(dir)){
                stream.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))
                      .forEach(p->out.add(dir.relativize(p).toString()));
            }
        }
        Collections.sort(out);return out;
    }
    // Call under the process-wide workspace lock. Unchanged files are never opened for writing.
    void append(int base,Map<String,String> changes)throws IOException{
        if(base!=latest())throw new IOException("工作区已变化，请重新生成并审阅");
        Path stage=Files.createTempDirectory(store,"pending-");
        if(base!=0){
            Path previous=revision(base);
            for(String path:files(previous)){
                if(changes.containsKey(path))continue;
                Path dest=resolve(stage,path),src=resolve(previous,path);
                Files.createDirectories(dest.getParent());
                try{Files.createLink(dest,src);}
                catch(UnsupportedOperationException|IOException unsupported){Files.copy(src,dest);}
            }
        }
        for(Map.Entry<String,String> op:changes.entrySet()){
            if(op.getValue()==null)continue;
            Path p=resolve(stage,op.getKey());
            Files.createDirectories(p.getParent());
            Files.write(p,op.getValue().getBytes(StandardCharsets.UTF_8),StandardOpenOption.CREATE_NEW);
        }
        Files.move(stage,revision(base+1),StandardCopyOption.ATOMIC_MOVE);
    }
}
