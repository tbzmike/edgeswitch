package za.co.edgeswitch.sidebar;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/** Small pure policy helpers for explicit selection operations. */
final class FileBatchPolicy {
    private FileBatchPolicy(){}
    static boolean validName(String name){
        if(name==null||name.isEmpty()||name.equals(".")||name.equals("..")||name.contains("/")||name.contains("\\")||name.getBytes(StandardCharsets.UTF_8).length>255)return false;
        for(int i=0;i<name.length();i++)if(Character.isISOControl(name.charAt(i)))return false;
        return true;
    }
    static boolean writableId(String id,boolean allowRoot){
        if(id==null)return false;
        if(id.equals("/"))return allowRoot;
        return SharedPath.visible(id)&&!id.equalsIgnoreCase("Android")&&!id.equalsIgnoreCase("Android/media");
    }
    static String relative(Path root,Path file){
        if(root==null||file==null||!root.isAbsolute()||!file.isAbsolute()||!root.normalize().equals(root)||!file.normalize().equals(file)||!file.startsWith(root))return null;
        String id=root.equals(file)?"/":root.relativize(file).toString();
        return id.equals("/")||SharedPath.visible(id)?id:null;
    }
    static String commonMime(String current,String next){
        if(current==null)return next;
        if(current.equals(next))return current;
        String family=current.contains("/")?current.substring(0,current.indexOf('/')+1):"";
        return !family.isEmpty()&&next!=null&&next.startsWith(family)?family+"*":"*/*";
    }
}
