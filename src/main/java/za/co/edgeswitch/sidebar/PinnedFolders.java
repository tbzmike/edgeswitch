package za.co.edgeswitch.sidebar;

import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;

import java.util.Map;
import java.util.UUID;

/** Ordered groups of existing catalog keys only. Never stores launch intents or app states. */
final class PinnedFolders {
    static final String PREF="pinned_folders_v1";
    static final int NAME_LIMIT=40, FOLDER_LIMIT=16, ITEM_LIMIT=40, MAX_BYTES=131072;
    static final class Folder {
        final String id;
        String title;
        final LinkedHashSet<String> keys=new LinkedHashSet<>();
        Folder(String id,String title){this.id=id;this.title=title;}
    }
    final Map<String,Folder> folders=new LinkedHashMap<>();
    boolean availableName(String name,String except){
        if(!validName(name)) return false;
        for(Folder folder:folders.values())
            if(!folder.id.equals(except)&&folder.title.equalsIgnoreCase(name)) return false;
        return true;
    }
    Folder add(String title){
        if(folders.size()>=FOLDER_LIMIT||!availableName(title,null))return null;
        Folder folder=new Folder(UUID.randomUUID().toString(),title);
        folders.put(folder.id,folder);
        return folder;
    }
    static boolean validName(String value){
        return line(value,NAME_LIMIT)&&value.equals(value.trim());
    }
    static boolean validKey(String value){return line(value,1024);}
    private static boolean line(String value,int max){
        if(value==null||value.isEmpty()||value.length()>max)return false;
        for(int i=0;i<value.length();i++)
            if(Character.isISOControl(value.charAt(i))||Character.getType(value.charAt(i))==Character.FORMAT)return false;
        return true;
    }
    private static String pack(String s){
        return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }
    private static String unpack(String s)throws java.nio.charset.CharacterCodingException{
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(Base64.getUrlDecoder().decode(s))).toString();
    }
    String encode(){
        List<String> lines=new ArrayList<>();
        for(Folder folder:folders.values()){
            StringBuilder row=new StringBuilder(folder.id).append(':').append(pack(folder.title));
            for(String key:folder.keys)row.append(':').append(pack(key));
            lines.add(row.toString());
        }
        return String.join("\n",lines);
    }
    static PinnedFolders decode(String data){
        if(data==null||data.length()>MAX_BYTES)return null;
        PinnedFolders groups=new PinnedFolders();
        if(data.isEmpty())return groups;
        try{
            for(String row:data.split("\n",-1)){
                if(groups.folders.size()>=FOLDER_LIMIT)return null;
                String[] v=row.split(":",-1);
                if(v.length<2||v.length>ITEM_LIMIT+2||!UUID.fromString(v[0]).toString().equals(v[0]))return null;
                String title=unpack(v[1]);
                if(groups.folders.containsKey(v[0])||!groups.availableName(title,null))return null;
                Folder folder=new Folder(v[0],title);
                for(int i=2;i<v.length;i++){
                    String key=unpack(v[i]);
                    if(!validKey(key)||!folder.keys.add(key))return null;
                }
                groups.folders.put(v[0],folder);
            }
        }catch(IllegalArgumentException|java.nio.charset.CharacterCodingException invalid){ return null; }
        return groups;
    }
}
