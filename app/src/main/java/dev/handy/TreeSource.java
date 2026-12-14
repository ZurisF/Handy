package dev.handy;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.util.*;

/** SAF adapter. A document id is always scoped to the system-issued tree. */
final class TreeSource implements ExternalFiles.Source {
    private final ContentResolver resolver;
    final Uri tree;
    TreeSource(ContentResolver resolver,Uri tree){this.resolver=resolver;this.tree=tree;}
    private static final String[] COLUMNS={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE};
    private IOException unavailable(){return new IOException("目录或文档不可用，请检查授权、文件位置和网络");}
    private void check()throws IOException{
        for(UriPermission p:resolver.getPersistedUriPermissions())
            if(p.isReadPermission()&&tree.equals(p.getUri()))return;
        throw unavailable();
    }
    private Uri document(String id){
        return DocumentsContract.buildDocumentUriUsingTree(tree,id);
    }
    public List<ExternalFiles.Entry> children(String parent)throws IOException{
        try{
            check();
            String id=parent==null?DocumentsContract.getTreeDocumentId(tree):parent;
            Uri uri=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
            List<ExternalFiles.Entry> out=new ArrayList<>();
            try(Cursor cursor=resolver.query(uri,COLUMNS,null,null,null)){
                if(cursor==null)throw unavailable();
                int scanned=0;
                while(cursor.moveToNext()){
                    if(++scanned>2000)throw new IOException("目录过大，请选择子目录");
                    String child=cursor.getString(0),name=cursor.getString(1);
                    boolean folder=Document.MIME_TYPE_DIR.equals(cursor.getString(2));
                    if(child!=null&&ExternalFiles.visible(name,folder))out.add(new ExternalFiles.Entry(child,name,folder));
                    if(out.size()>80)break;
                }
                if(cursor.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING))throw new IOException("目录仍在加载，请稍后重试");
            }
            out.sort(Comparator.comparing(e->e.name));return out;
        }catch(RuntimeException e){throw unavailable();}
    }
    public String read(String id)throws IOException{
        try{
            check();
            InputStream stream=resolver.openInputStream(document(id));
            if(stream==null)throw unavailable();
            String text=Agent.read(stream,24000);
            if(text.contains("\u0000")||text.contains("\ufffd"))throw new IOException("需要 UTF-8 文本");
            return text;
        }catch(Exception e){throw new IOException("读取失败，请检查授权并选择 24000 字符以内的 UTF-8 文件");}
    }
}
