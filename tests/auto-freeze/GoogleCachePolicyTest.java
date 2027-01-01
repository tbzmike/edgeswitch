package za.co.edgeswitch.sidebar;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
public final class GoogleCachePolicyTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        Set<String> all=new HashSet<>(GoogleCachePolicy.TARGETS);
        Set<String> empty=Collections.emptySet();
        Map<String,Integer> noLive=Collections.emptyMap();
        check(all.equals(new HashSet<>(Arrays.asList("com.android.vending","com.google.android.gms","com.google.android.apps.walletnfcrel"))));
        check(GoogleCachePolicy.blocked(noLive,empty)==null);
        check(GoogleCachePolicy.blocked(null,empty)!=null);
        check(GoogleCachePolicy.blocked(noLive,null)!=null);
        for(String pkg:all){
            for(int state:new int[]{RecentTaskState.IN_MEMORY,RecentTaskState.FOREGROUND}){
                check(GoogleCachePolicy.blocked(Collections.singletonMap(pkg,state),empty)!=null);
            }
            check(GoogleCachePolicy.blocked(noLive,Collections.singleton(pkg))!=null);
            check(GoogleCachePolicy.command(pkg,10,false).equals("/system/bin/am force-stop --user 10 "+pkg));
            check(GoogleCachePolicy.command(pkg,10,true).equals("/system/bin/cmd package clear --user 10 --cache-only "+pkg));
        }
        check(!GoogleCachePolicy.cacheSupported("clear [--user USER_ID] PACKAGE"));
        check(!GoogleCachePolicy.cacheSupported(null));
        check(GoogleCachePolicy.cacheSupported("clear [--user USER_ID] [--cache-only] PACKAGE"));
        try{GoogleCachePolicy.command("za.co.edgeswitch.sidebar",0,true);throw new AssertionError();}
        catch(IllegalArgumentException expected){}
        try{GoogleCachePolicy.command(GoogleCachePolicy.STORE,-1,true);throw new AssertionError();}
        catch(IllegalArgumentException expected){}
        List<String> calls=new ArrayList<>();
        GoogleCachePolicy.Backend backend=(p,cache)->{calls.add(p+":"+cache);return true;};
        check(GoogleCachePolicy.execute(all,()->true,backend).startsWith("Completed: 3"));
        check(calls.size()==6);
        for(int i=0;i<3;i++){
            check(calls.get(i*2).equals(GoogleCachePolicy.TARGETS.get(i)+":false"));
            check(calls.get(i*2+1).equals(GoogleCachePolicy.TARGETS.get(i)+":true"));
        }
        calls.clear();
        check(GoogleCachePolicy.execute(all,()->false,backend).startsWith("Interrupted"));
        check(calls.isEmpty());
        AtomicInteger gate=new AtomicInteger();
        check(GoogleCachePolicy.execute(all,()->gate.getAndIncrement()==0,backend).startsWith("Interrupted after stopping"));
        check(calls.size()==1&&calls.get(0).endsWith(":false"));
        calls.clear();
        check(GoogleCachePolicy.execute(Collections.singleton(GoogleCachePolicy.STORE),()->true,backend).startsWith("Completed: 1"));
        check(calls.size()==2);
        calls.clear();
        check(GoogleCachePolicy.execute(all,()->true,(p,cache)->{calls.add(p+":"+cache);return !cache;}).startsWith("Could not confirm"));
        check(calls.size()==2);
        System.out.println("PASS: exact Google app targets, current user, live/unknown/exception guards, cache-only support and cancellation.");
    }
}
