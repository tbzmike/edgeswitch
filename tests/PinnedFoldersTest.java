package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.Arrays;

public final class PinnedFoldersTest {
    public static void main(String[] args){
        PinnedFolders folders=PinnedFolders.decode("");
        ok(folders!=null&&folders.folders.isEmpty(),"empty default");
        PinnedFolders.Folder work=folders.add("Work: Pretoria");
        PinnedFolders.Folder drive=folders.add("Driving");
        ok(work!=null&&drive!=null,"create two");
        ok(folders.add("work: pretoria")==null&&folders.add("two\nrows")==null,"reject unsafe and duplicate names");
        work.keys.add("com.example.camera/com.example.camera.Launch");
        work.keys.add("shortcut:com.example:home");
        drive.keys.add("com.example.camera/com.example.camera.Launch");
        String encoded=folders.encode();
        PinnedFolders copy=PinnedFolders.decode(encoded);
        ok(copy!=null&&copy.encode().equals(encoded),"round trip");
        ok(new ArrayList<>(copy.folders.keySet()).equals(Arrays.asList(work.id,drive.id)),"stable folder order");
        ok(copy.folders.get(work.id).keys.size()==2&&copy.folders.get(drive.id).keys.size()==1,"independent membership");
        ok(PinnedFolders.decode(encoded+"\n")==null,"reject trailing record");
        ok(PinnedFolders.decode("../../../:"+encoded)==null,"reject invalid id");
        ok(PinnedFolders.decode(encoded+"\n"+encoded)==null,"reject repeated records");
        ok(PinnedFolders.decode(encoded+":eAo")==null,"reject newline in a key");
        System.out.println("Pinned folders ordering, isolation, and backup validation passed.");
    }
    private static void ok(boolean b,String what){if(!b)throw new AssertionError(what);}
}
