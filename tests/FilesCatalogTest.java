package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static za.co.edgeswitch.sidebar.FilesCatalog.Kind;
import static za.co.edgeswitch.sidebar.FilesCatalog.Order;

public final class FilesCatalogTest {
    private static void eq(Object wanted,Object actual) {
        if(!wanted.equals(actual)) throw new AssertionError(wanted+" != "+actual);
    }

    private static FilesCatalog.Entry entry(String name,long size,long modified) {
        return new FilesCatalog.Entry(null,name,"text/plain","",size,modified,false);
    }

    public static void main(String[] args) {
        List<String> seen=new ArrayList<>();
        FileWalk.Reader reader=(id,visit)->{
            switch(id) {
                case "root":
                    if(visit.visit("folder","Projects",true))
                        visit.visit("photo","photo.jpg",false);
                    break;
                case "folder":
                    if(visit.visit("note","Readme.md",false))
                        visit.visit("root","Cycle",true);
                    break;
                default: throw new AssertionError(id);
            }
        };
        FileWalk.Sink sink=(id,name,dir,path)->seen.add(path+":"+name);
        eq(false,FileWalk.walk("root",true,99,500,()->{},reader,sink));
        eq(Arrays.asList(":Projects",":photo.jpg","Projects:Readme.md"),seen);
        seen.clear();
        eq(false,FileWalk.walk("root",false,99,1,()->{},reader,sink));
        eq(Arrays.asList(":Projects",":photo.jpg"),seen);
        seen.clear();
        eq(true,FileWalk.walk("root",true,99,1,()->{},reader,sink));
        eq(Arrays.asList(":Projects",":photo.jpg"),seen);
        seen.clear();
        eq(true,FileWalk.walk("root",true,1,500,()->{},reader,sink));
        eq(Arrays.asList(":Projects"),seen);
        final int[] checks={0};
        try {
            FileWalk.walk("root",true,99,500,()->{
                if(++checks[0]==3) throw new IllegalStateException("cancel");
            },reader,sink);
            throw new AssertionError("Cancellation was ignored");
        } catch(IllegalStateException expected) { eq("cancel",expected.getMessage()); }

        FilesCatalog.Entry unknown=entry("A", -1, -1), small=entry("b", 0, 30), large=entry("C", 6, 10);
        List<FilesCatalog.Entry> rows=new ArrayList<>(Arrays.asList(unknown,large,small));
        rows.sort(FilesCatalog.comparator(Order.SIZE,true));eq(Arrays.asList(small,large,unknown),rows);
        rows.sort(FilesCatalog.comparator(Order.SIZE,false));eq(Arrays.asList(large,small,unknown),rows);
        rows.sort(FilesCatalog.comparator(Order.MODIFIED,true));eq(Arrays.asList(large,small,unknown),rows);
        rows.sort(FilesCatalog.comparator(Order.MODIFIED,false));eq(Arrays.asList(small,large,unknown),rows);
        rows.sort(FilesCatalog.comparator(Order.NAME,false));eq(Arrays.asList(large,small,unknown),rows);
        eq(Kind.IMAGES,FilesCatalog.classify("x","image/webp",false));
        eq(Kind.VIDEOS,FilesCatalog.classify("x","video/mp4",false));
        eq(Kind.AUDIO,FilesCatalog.classify("x","audio/flac",false));
        eq(Kind.DOCUMENTS,FilesCatalog.classify("x","application/pdf",false));
        eq(Kind.DOCUMENTS,FilesCatalog.classify("notes.MD","application/octet-stream",false));
        eq(Kind.OTHER,FilesCatalog.classify("x","application/zip",false));
        eq(Kind.FOLDERS,FilesCatalog.classify("dir","unknown",true));
        eq("text/markdown",FilesCatalog.concreteMime("notes.MD",null));
        eq("text/plain",FilesCatalog.concreteMime("notes.txt"," Text/Plain; charset=UTF-8 "));
        // A large shallow directory is not a recursive search. It must
        // make visible small snapshots before consuming all 31,831 entries.
        List<FilesCatalog.Entry> largeRows=new ArrayList<>();
        List<List<FilesCatalog.Entry>> snapshots=new ArrayList<>();
        FilesCatalog.Pages pages=new FilesCatalog.Pages(snapshots::add);
        long start=System.nanoTime();
        boolean partial=FileWalk.walk("large",false,200000,500,()->{},
                (id,visit)->{for(int i=0;i<31831;i++)if(!visit.visit("id"+i,"file"+i,false))break;},
                (id,name,dir,path)->{largeRows.add(entry(name,0,1));pages.found(largeRows);});
        eq(false,partial);eq(31831,largeRows.size());
        if(snapshots.isEmpty()||snapshots.get(0).isEmpty()||snapshots.get(0).size()>32)
            throw new AssertionError("No early bounded page");
        if(snapshots.get(0).size()>=largeRows.size())throw new AssertionError("Page must be independent snapshot");
        System.out.println("Large directory host walk: 31,831 rows, first page "+snapshots.get(0).size()
                +", elapsed_ms="+((System.nanoTime()-start)/1_000_000));
        System.out.println("File catalog: read scope traversal, cycles, caps, cancellation, types, both sort directions and progressive large directory passed.");
    }
}
