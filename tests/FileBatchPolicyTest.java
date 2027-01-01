package za.co.edgeswitch.sidebar;

import java.nio.file.Paths;
import java.util.Arrays;

public final class FileBatchPolicyTest {
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    public static void main(String[] args){
        for(String value:Arrays.asList("Résumé.txt","alpha ZIP.zip","📁 Folder", "a.b.c"))check(FileBatchPolicy.validName(value),value);
        for(String value:Arrays.asList(null,"",".","..","../new","a/b","a\\b","a\n\n","a\0","a\t","x".repeat(256)))check(!FileBatchPolicy.validName(value),String.valueOf(value));
        check(!FileBatchPolicy.writableId("/",false)&&FileBatchPolicy.writableId("/",true),"root only as destination");
        for(String value:Arrays.asList("Android","Android/media","android/data/app","Android/obb/example","../x","x/../y","x//y"))check(!FileBatchPolicy.writableId(value,false),value);
        check(FileBatchPolicy.writableId("Android/media/app/visible.txt",false),"allowed public media");
        check(FileBatchPolicy.writableId("Download/test",false),"shared file");
        check(FileBatchPolicy.relative(Paths.get("/storage/emulated/0"),Paths.get("/storage/emulated/0/Download/file.txt")).equals("Download/file.txt"),"exact canonical descendant");
        check(FileBatchPolicy.relative(Paths.get("/storage/emulated/0"),Paths.get("/storage/emulated/01/misleading"))==null,"sibling not prefix");
        check(FileBatchPolicy.relative(Paths.get("/storage/emulated/0"),Paths.get("/storage/emulated/0/Download/../../secret"))==null,"dot path rejected");
        check(FileBatchPolicy.relative(Paths.get("/storage/emulated/0"),Paths.get("/storage/emulated/0/Android/data/app"))==null,"private descendant denied");
        check(FileBatchPolicy.commonMime(null,"text/plain").equals("text/plain"),"first");
        check(FileBatchPolicy.commonMime("text/plain","text/plain").equals("text/plain"),"same exact");
        check(FileBatchPolicy.commonMime("text/plain","text/markdown").equals("text/*"),"same family");
        check(FileBatchPolicy.commonMime("text/*","application/pdf").equals("*/*"),"mixed");
        ScopedFileSelection<Integer,String> selected=new ScopedFileSelection<>();
        selected.toggle(2,"second",31831);check(selected.count(31831)==1&&selected.contains(2)&&!selected.contains(3),"individual item");
        selected.retain(java.util.Collections.singleton(3));check(selected.count(10)==0,"removed progress row pruned");
        selected.toggleAll(31831);check(selected.count(31831)==31831&&selected.explicitValues().isEmpty()&&selected.contains(7),"31,831 lazy selection");
        selected.toggle(7,"seven",31831);check(selected.count(31831)==31830&&!selected.contains(7)&&selected.contains(8),"exclude a single item");
        selected.toggleAll(31831);check(selected.count(31831)==31831&&selected.contains(7),"select all after partial");
        selected.toggleAll(31831);check(selected.count(31831)==0&&!selected.contains(7),"deselect all");
        selected.toggleAll(31831);selected.clear();check(selected.count(3)==0&&!selected.contains(7),"new scope clears selection");
        System.out.println("PASS: 31,831 lazy selections, exclusion, scope reset and progress-row pruning.");
        System.out.println("PASS: batch names, path components, protected shared containers, exact descendant restriction and common attachment MIME.");
    }
}
