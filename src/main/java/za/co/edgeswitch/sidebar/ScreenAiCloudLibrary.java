package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Only explicit local saves of templates, cards, user context, and reviewed chats. No credentials or automatic persistence.
 * Separate private no-backup files, bounded and atomic. */
final class ScreenAiCloudLibrary {
    static final int TEMPLATE_MAX=60,CARD_MAX=200,IMPORT_MAX=160000;
    static final List<String> ICONS=Arrays.asList("✦","✎","★","✓","?","↔","▤","●");
    static final class Template{
        final String id,name,icon,prompt;
        Template(String id,String name,String icon,String prompt){
            this.id=id;this.name=name;this.icon=icon;this.prompt=prompt;
        }
    }
    private final AtomicFile templates,cards,vault,chats;
    ScreenAiCloudLibrary(Context c){this(c.getNoBackupFilesDir());}
    // A separate directory allows fixtures to verify actual atomic storage
    // without reading or mutating the user's production library.
    ScreenAiCloudLibrary(File directory){
        templates=new AtomicFile(new File(directory,"screen_ai_prompts.json"));
        cards=new AtomicFile(new File(directory,"screen_ai_flashcards.json"));
        vault=new AtomicFile(new File(directory,"screen_ai_info_vault.json"));
        chats=new AtomicFile(new File(directory,"screen_ai_saved_chats.json"));
    }
    private static JSONArray read(AtomicFile file,int limit)throws Exception{
        if(!file.getBaseFile().exists())return new JSONArray();
        if(file.getBaseFile().length()>limit)throw new JSONException("Library too large");
        byte[] bytes=file.readFully();
        if(bytes.length>limit)throw new JSONException("Library too large");
        return new JSONArray(new String(bytes,StandardCharsets.UTF_8));
    }
    private static boolean write(AtomicFile file,JSONArray rows,int limit){
        FileOutputStream stream=null;
        try{
            byte[] bytes=rows.toString().getBytes(StandardCharsets.UTF_8);
            if(bytes.length>limit)return false;
            stream=file.startWrite();stream.write(bytes);file.finishWrite(stream);return true;
        }catch(Exception denied){if(stream!=null)file.failWrite(stream);return false;}
    }
    static boolean validTemplate(String name,String icon,String prompt){
        return ScreenAiCloudPolicy.output(name,96)&&ScreenAiCloudPolicy.safe(name)&&ICONS.contains(icon)
                &&ScreenAiCloudPolicy.output(prompt,ScreenAiCloudPolicy.PROMPT)&&ScreenAiCloudPolicy.safe(prompt);
    }
    synchronized List<Template> templates(){
        try{return readTemplates();}catch(Exception unavailable){return new ArrayList<>();}
    }
    private List<Template> readTemplates()throws Exception{
        JSONArray rows=read(templates,IMPORT_MAX);
        if(rows.length()>TEMPLATE_MAX)throw new JSONException("Too many prompts");
        List<Template> list=new ArrayList<>();
        java.util.Set<String> ids=new java.util.HashSet<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            String id=ScreenAiCloudProtocol.string(row,"id"),name=ScreenAiCloudProtocol.string(row,"name"),
                    icon=ScreenAiCloudProtocol.string(row,"icon"),prompt=ScreenAiCloudProtocol.string(row,"prompt");
            if(!ScreenAiCloudProtocol.keys(row,"id","name","icon","prompt")||!ScreenAiCloudPolicy.uuid(id)
                    ||!ids.add(id)||!validTemplate(name,icon,prompt))throw new JSONException("Invalid prompt");
            list.add(new Template(id,name,icon,prompt));
        }
        return list;
    }
    private boolean saveTemplates(List<Template> list)throws Exception{
        if(list.size()>TEMPLATE_MAX)return false;
        JSONArray rows=new JSONArray();
        for(Template t:list){
            if(!validTemplate(t.name,t.icon,t.prompt))return false;
            rows.put(new JSONObject().put("id",t.id).put("name",t.name).put("icon",t.icon).put("prompt",t.prompt));
        }
        return write(templates,rows,IMPORT_MAX);
    }
    synchronized boolean editTemplate(String id,String name,String icon,String prompt){
        if(!validTemplate(name,icon,prompt))return false;
        try{
            List<Template> rows=readTemplates();
            if(id==null){
                rows.add(new Template(UUID.randomUUID().toString(),name,icon,prompt));return saveTemplates(rows);
            }
            for(int i=0;i<rows.size();i++)if(rows.get(i).id.equals(id)){
                rows.set(i,new Template(id,name,icon,prompt));return saveTemplates(rows);
            }
        }catch(Exception ignored){}
        return false;
    }
    synchronized boolean moveTemplate(String id,int by){
        if(by!=1&&by!=-1)return false;
        try{
            List<Template> rows=readTemplates();
            for(int i=0;i<rows.size();i++)if(rows.get(i).id.equals(id)){
                int target=i+by;if(target<0||target>=rows.size())return false;
                java.util.Collections.swap(rows,i,target);return saveTemplates(rows);
            }
        }catch(Exception ignored){}
        return false;
    }
    synchronized boolean deleteTemplate(String id){
        try{List<Template> rows=readTemplates();return rows.removeIf(t->t.id.equals(id))&&saveTemplates(rows);}
        catch(Exception unavailable){return false;}
    }
    synchronized String exportTemplates(){
        try{
            JSONArray rows=new JSONArray();
            for(Template t:readTemplates())rows.put(new JSONObject().put("name",t.name).put("icon",t.icon).put("prompt",t.prompt));
            String result=new JSONObject().put("version",1).put("templates",rows).toString(2);
            return ScreenAiCloudPolicy.bytes(result)<=IMPORT_MAX?result:null;
        }catch(Exception unavailable){return null;}
    }
    /** Validate the entire import before replacement. Never fetch templates from URLs. */
    synchronized boolean importTemplates(String text){
        if(!ScreenAiCloudPolicy.string(text,IMPORT_MAX))return false;
        try{
            JSONObject b=new JSONObject(text);
            if(!ScreenAiCloudProtocol.keys(b,"version","templates")||ScreenAiCloudProtocol.integer(b,"version",1,1)!=1)return false;
            JSONArray rows=b.getJSONArray("templates");
            if(rows.length()>TEMPLATE_MAX)return false;
            List<Template> next=new ArrayList<>();
            for(int i=0;i<rows.length();i++){
                JSONObject t=rows.getJSONObject(i);
                String name=ScreenAiCloudProtocol.string(t,"name"),icon=ScreenAiCloudProtocol.string(t,"icon"),
                        prompt=ScreenAiCloudProtocol.string(t,"prompt");
                if(!ScreenAiCloudProtocol.keys(t,"name","icon","prompt")||!validTemplate(name,icon,prompt))return false;
                next.add(new Template(UUID.randomUUID().toString(),name,icon,prompt));
            }
            return saveTemplates(next);
        }catch(Exception malformed){return false;}
    }
    static boolean safeCard(ScreenAiCloudProtocol.Pair p){
        return p!=null&&ScreenAiCloudPolicy.output(p.first,1024)&&ScreenAiCloudPolicy.output(p.second,1024)
                &&ScreenAiCloudPolicy.safe(p.first)&&ScreenAiCloudPolicy.safe(p.second);
    }
    private List<ScreenAiCloudProtocol.Pair> readCards()throws Exception{
        JSONArray rows=read(cards,750000);
        if(rows.length()>CARD_MAX)throw new JSONException("Too many flashcards");
        List<ScreenAiCloudProtocol.Pair> list=new ArrayList<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            if(!ScreenAiCloudProtocol.keys(row,"front","back"))throw new JSONException("Invalid card");
            ScreenAiCloudProtocol.Pair p=new ScreenAiCloudProtocol.Pair(
                    ScreenAiCloudProtocol.string(row,"front"),ScreenAiCloudProtocol.string(row,"back"));
            if(!safeCard(p))throw new JSONException("Invalid card");
            list.add(p);
        }
        return list;
    }
    synchronized List<ScreenAiCloudProtocol.Pair> cards(){
        try{return readCards();}catch(Exception unavailable){return new ArrayList<>();}
    }
    private boolean writeCards(List<ScreenAiCloudProtocol.Pair> list)throws Exception{
        if(list.size()>CARD_MAX)return false;
        JSONArray rows=new JSONArray();
        for(ScreenAiCloudProtocol.Pair p:list){
            if(!safeCard(p))return false;
            rows.put(new JSONObject().put("front",p.first).put("back",p.second));
        }
        return write(cards,rows,750000);
    }
    synchronized boolean saveCards(List<ScreenAiCloudProtocol.Pair> newCards){
        if(newCards.isEmpty()||newCards.size()>20)return false;
        try{
            List<ScreenAiCloudProtocol.Pair> rows=readCards();
            for(ScreenAiCloudProtocol.Pair p:newCards){
                if(!safeCard(p))return false;
                if(rows.stream().noneMatch(x->x.first.equals(p.first)&&x.second.equals(p.second)))rows.add(p);
            }
            return writeCards(rows);
        }catch(Exception unavailable){return false;}
    }
    synchronized boolean deleteCard(ScreenAiCloudProtocol.Pair card){
        try{List<ScreenAiCloudProtocol.Pair> rows=readCards();
            return rows.removeIf(p->p.first.equals(card.first)&&p.second.equals(card.second))&&writeCards(rows);
        }catch(Exception unavailable){return false;}
    }
    static final class VaultEntry{
        final String id,label,value;
        VaultEntry(String id,String label,String value){this.id=id;this.label=label;this.value=value;}
    }
    static boolean validVault(String label,String value){
        return ScreenAiCloudPolicy.output(label,96)&&ScreenAiCloudPolicy.output(value,1024)
                &&ScreenAiCloudPolicy.safe(label)&&ScreenAiCloudPolicy.safe(value);
    }
    private List<VaultEntry> readVault()throws Exception{
        JSONArray rows=read(vault,60000);
        if(rows.length()>30)throw new JSONException("Too many vault items");
        List<VaultEntry> out=new ArrayList<>();java.util.Set<String> ids=new java.util.HashSet<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            String id=ScreenAiCloudProtocol.string(row,"id"),label=ScreenAiCloudProtocol.string(row,"label"),value=ScreenAiCloudProtocol.string(row,"value");
            if(!ScreenAiCloudProtocol.keys(row,"id","label","value")||!ScreenAiCloudPolicy.uuid(id)
                    ||!ids.add(id)||!validVault(label,value))throw new JSONException("Invalid vault item");
            out.add(new VaultEntry(id,label,value));
        }
        return out;
    }
    synchronized List<VaultEntry> vault(){try{return readVault();}catch(Exception unavailable){return new ArrayList<>();}}
    private boolean writeVault(List<VaultEntry> items)throws Exception{
        if(items.size()>30)return false;
        JSONArray rows=new JSONArray();
        for(VaultEntry entry:items){
            if(!validVault(entry.label,entry.value))return false;
            rows.put(new JSONObject().put("id",entry.id).put("label",entry.label).put("value",entry.value));
        }
        return write(vault,rows,60000);
    }
    synchronized boolean editVault(String id,String label,String value){
        if(!validVault(label,value))return false;
        try{
            List<VaultEntry> items=readVault();
            if(id==null){items.add(new VaultEntry(UUID.randomUUID().toString(),label,value));return writeVault(items);}
            for(int i=0;i<items.size();i++)if(items.get(i).id.equals(id)){
                items.set(i,new VaultEntry(id,label,value));return writeVault(items);
            }
        }catch(Exception unavailable){}
        return false;
    }
    synchronized boolean deleteVault(String id){
        try{List<VaultEntry> items=readVault();return items.removeIf(v->v.id.equals(id))&&writeVault(items);}
        catch(Exception unavailable){return false;}
    }
    static final class SavedChat{
        final String id,title;final long when;final List<ScreenAiCloudPolicy.Turn> turns;
        SavedChat(String id,String title,long when,List<ScreenAiCloudPolicy.Turn> turns){
            this.id=id;this.title=title;this.when=when;this.turns=new ArrayList<>(turns);
        }
    }
    private static boolean validChat(String title,List<ScreenAiCloudPolicy.Turn> turns){
        if(!ScreenAiCloudPolicy.output(title,96)||!ScreenAiCloudPolicy.safe(title)||turns.isEmpty()||turns.size()>6)return false;
        for(ScreenAiCloudPolicy.Turn turn:turns){
            if(turn==null||!("user".equals(turn.role)||"assistant".equals(turn.role))
                    ||!ScreenAiCloudPolicy.output(turn.text,ScreenAiCloudPolicy.HISTORY)||!ScreenAiCloudPolicy.safe(turn.text))return false;
        }
        return true;
    }
    private List<SavedChat> readChats()throws Exception{
        JSONArray rows=read(chats,900000);
        if(rows.length()>30)throw new JSONException("Too many conversations");
        List<SavedChat> items=new ArrayList<>();java.util.Set<String> ids=new java.util.HashSet<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            String id=ScreenAiCloudProtocol.string(row,"id"),title=ScreenAiCloudProtocol.string(row,"title");
            long when=row.getLong("when");JSONArray turns=row.getJSONArray("turns");
            if(!ScreenAiCloudProtocol.keys(row,"id","title","when","turns")||!ScreenAiCloudPolicy.uuid(id)||!ids.add(id)||when<0||turns.length()>6)
                throw new JSONException("Invalid conversation");
            List<ScreenAiCloudPolicy.Turn> list=new ArrayList<>();
            for(int j=0;j<turns.length();j++){
                JSONObject turn=turns.getJSONObject(j);
                if(!ScreenAiCloudProtocol.keys(turn,"role","text"))throw new JSONException("Invalid turn");
                list.add(new ScreenAiCloudPolicy.Turn(ScreenAiCloudProtocol.string(turn,"role"),ScreenAiCloudProtocol.string(turn,"text")));
            }
            if(!validChat(title,list))throw new JSONException("Invalid conversation");
            items.add(new SavedChat(id,title,when,list));
        }
        return items;
    }
    synchronized List<SavedChat> chats(){try{return readChats();}catch(Exception unavailable){return new ArrayList<>();}}
    private boolean writeChats(List<SavedChat> items)throws Exception{
        if(items.size()>30)return false;
        JSONArray rows=new JSONArray();
        for(SavedChat chat:items){
            if(!validChat(chat.title,chat.turns))return false;
            JSONArray turns=new JSONArray();
            for(ScreenAiCloudPolicy.Turn turn:chat.turns)turns.put(new JSONObject().put("role",turn.role).put("text",turn.text));
            rows.put(new JSONObject().put("id",chat.id).put("title",chat.title).put("when",chat.when).put("turns",turns));
        }
        return write(chats,rows,900000);
    }
    synchronized boolean saveChat(String id,String title,List<ScreenAiCloudPolicy.Turn> turns){
        if(!validChat(title,turns))return false;
        try{
            List<SavedChat> rows=readChats();
            if(id==null){rows.add(0,new SavedChat(UUID.randomUUID().toString(),title,System.currentTimeMillis(),turns));return writeChats(rows);}
            for(int i=0;i<rows.size();i++)if(rows.get(i).id.equals(id)){
                rows.set(i,new SavedChat(id,title,System.currentTimeMillis(),turns));return writeChats(rows);
            }
        }catch(Exception unavailable){}
        return false;
    }
    synchronized boolean deleteChat(String id){
        try{List<SavedChat> rows=readChats();return rows.removeIf(chat->chat.id.equals(id))&&writeChats(rows);}
        catch(Exception unavailable){return false;}
    }
    synchronized void clearChats(){chats.delete();}
    synchronized void clearVault(){vault.delete();}
    synchronized void clearCards(){cards.delete();}
    synchronized void clearTemplates(){templates.delete();}
    /** Local partial reveal; no model-generated claim. */
    static String hint(String answer){
        if(answer==null||answer.isEmpty())return "";
        int length=answer.codePointCount(0,answer.length());
        int visible=length<=2?0:Math.min(24,Math.max(1,length/3));
        return answer.substring(0,answer.offsetByCodePoints(0,visible))+"…";
    }
}
