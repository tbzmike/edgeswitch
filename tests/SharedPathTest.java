package za.co.edgeswitch.sidebar;
public class SharedPathTest {
    public static void main(String[] args){
        for(String path:new String[]{"Download","Documents/sub/note.md","Android/media/com.whatsapp/Media","DCIM/Android/data","space name/é.png"})
            if(!SharedPath.visible(path))throw new AssertionError(path);
        for(String path:new String[]{"","/Download","Download/","Download//a","../a","Download/../../data","Android/data/com.foo","ANDROID/obb/com.foo","Android/other","Android/media/../data","a\u0000b"})
            if(SharedPath.visible(path))throw new AssertionError(path);
        System.out.println("Shared storage paths: traversal, malformed and private paths excluded.");
    }
}
