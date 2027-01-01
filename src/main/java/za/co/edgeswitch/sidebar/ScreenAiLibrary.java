package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

/** Explicit local save only. Private no-backup storage; not part of launcher history. */
final class ScreenAiLibrary {
    private static final int MAX_ITEMS=150,MAX_BYTES=1_700_000;
    static final class Item {
        final String id,text,source;
        final long when;
        final boolean unread;
        Item(String id,String text,String source,long when,boolean unread){
            this.id=id;this.text=text;this.source=source;this.when=when;this.unread=unread;
        }
    }
    private final AtomicFile file;
    ScreenAiLibrary(Context c){file=new AtomicFile(new File(c.getNoBackupFilesDir(),"screen_ai_library.json"));}
    synchronized List<Item> list(){
        List<Item> items=new ArrayList<>();
        try{
            if(!file.getBaseFile().isFile()||file.getBaseFile().length()>MAX_BYTES)return items;
            byte[] bytes=file.readFully();
            if(bytes.length>MAX_BYTES)return items;
            JSONArray rows=new JSONArray(new String(bytes,StandardCharsets.UTF_8));
            for(int i=0;i<rows.length()&&i<MAX_ITEMS;i++){
                JSONObject row=rows.getJSONObject(i);
                String text=ScreenAiPrivacy.clean(row.optString("text",""));
                if(text.isEmpty()||ScreenAiPrivacy.sensitiveText(text))continue;
                items.add(new Item(row.getString("id"),text,row.optString("source",null),
                        row.optLong("when",0),row.optBoolean("unread",false)));
            }
        }catch(Exception unavailable){items.clear();}
        return items;
    }
    private boolean write(List<Item> items){
        if(items.size()>MAX_ITEMS)return false;
        FileOutputStream stream=null;
        try{
            JSONArray rows=new JSONArray();
            for(Item item:items){
                JSONObject row=new JSONObject().put("id",item.id).put("text",item.text).put("unread",item.unread);
                if(item.source!=null)row.put("source",item.source);
                if(item.when>0)row.put("when",item.when);
                rows.put(row);
            }
            byte[] bytes=rows.toString().getBytes(StandardCharsets.UTF_8);
            if(bytes.length>MAX_BYTES)return false;
            stream=file.startWrite();stream.write(bytes);file.finishWrite(stream);return true;
        }catch(Exception failed){if(stream!=null)file.failWrite(stream);return false;}
    }
    synchronized boolean save(String text,String source,boolean metadata,boolean unread){
        if(text==null||text.length()>ScreenAiPrivacy.MAX_TEXT)return false;
        text=ScreenAiPrivacy.clean(text);
        if(text.isEmpty()||ScreenAiPrivacy.sensitiveText(text))return false;
        List<Item> rows=list();
        if(rows.size()>=MAX_ITEMS)return false;
        String label=metadata?source:null;
        if(label!=null&&label.length()>100)label=label.substring(0,100);
        rows.add(0,new Item(UUID.randomUUID().toString(),text,label,metadata?System.currentTimeMillis():0,unread));
        return write(rows);
    }
    synchronized boolean mark(String id,boolean unread){
        List<Item> rows=list();
        for(int i=0;i<rows.size();i++){
            Item own=rows.get(i);
            if(own.id.equals(id)){
                rows.set(i,new Item(own.id,own.text,own.source,own.when,unread));return write(rows);
            }
        }
        return false;
    }
    synchronized boolean delete(String id){
        List<Item> rows=list();
        return rows.removeIf(item->item.id.equals(id))&&write(rows);
    }
    synchronized void clear(){file.delete();}
}
