package za.co.edgeswitch.sidebar;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Bounded breadth-first walk; provider aliases and cycles never recurse indefinitely. */
final class FileWalk {
    interface Check { void run(); }
    interface Reader { void children(String id, Visitor visitor); }
    interface Visitor { boolean visit(String id, String name, boolean directory); }
    interface Sink { void found(String id, String name, boolean directory, String parentPath); }
    private static final class Folder {
        final String id,path;
        Folder(String id,String path) { this.id=id;this.path=path; }
    }
    static boolean walk(String root,boolean deep,int itemLimit,int folderLimit,
                        Check check,Reader reader,Sink sink) {
        ArrayDeque<Folder> queue=new ArrayDeque<>();
        Set<String> seen=new HashSet<>();
        queue.add(new Folder(root,""));
        seen.add(root);
        int[] count={0};
        int[] queued={1};
        boolean[] limited={false};
        while(!queue.isEmpty() && count[0]<itemLimit) {
            check.run();
            Folder folder=queue.remove();
            reader.children(folder.id,(id,name,directory)->{
                check.run();
                if(count[0]>=itemLimit) { limited[0]=true;return false; }
                count[0]++;
                if(id==null||id.isEmpty()||!seen.add(id)) return true;
                sink.found(id,name,directory,folder.path);
                if(deep&&directory) {
                    if(queued[0]<folderLimit) {
                        // Keep breadcrumbs bounded as well as document counts.
                        String path=folder.path.isEmpty()?name:folder.path+" / "+name;
                        if(path.length()>512) path="…"+path.substring(path.length()-511);
                        queue.add(new Folder(id,path));
                        queued[0]++;
                    } else limited[0]=true;
                }
                return true;
            });
        }
        return limited[0]||!queue.isEmpty();
    }
}
