package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Runs only in response to the user's launch; callers own cancellation with their visible UI. */
final class EnableRuleRun {
    interface Result { void finished(int failures); }
    private final Context context;
    private final List<String> pending;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Result done;
    private final String gamesFor;
    private final long timeoutMs;
    private final boolean splitPair;
    private final Runnable timeout=this::expire;
    private boolean closed;
    private int index,failures;
    private ShizukuEnable shizuku;
    private Thread root,discovery;
    private volatile Process command;

    static List<String> needed(Context context,String pkg){
        List<String> found=new ArrayList<>();
        for(String helper:EnableRules.helpers(context,pkg))
            if(!EnableRules.enabled(context,helper))found.add(helper);
        return found;
    }

    EnableRuleRun(Context c,List<String> pending,Result done){
        this(c,pending,null,done);
    }
    EnableRuleRun(Context c,List<String> pending,String gamesFor,Result done){
        this(c,pending,gamesFor,false,done);
    }
    static EnableRuleRun forSplit(Context c,List<String> pending,Result done){
        return new EnableRuleRun(c,pending,null,true,done);
    }
    private EnableRuleRun(Context c,List<String> pending,String gamesFor,boolean splitPair,Result done){
        context=c.getApplicationContext();this.pending=new ArrayList<>(pending);this.gamesFor=gamesFor;this.done=done;
        this.timeoutMs=splitPair?150000L:gamesFor==null?30000L:90000L;
        this.splitPair=splitPair;
    }
    void start(){
        main.postDelayed(timeout,timeoutMs);
        if(splitPair){main.post(this::startSplit);return;}
        if(gamesFor==null){main.post(this::next);return;}
        discovery=new Thread(()->{
            List<String> found;
            boolean unavailable=false;
            try {found=EnableRules.disabledGames(context,gamesFor);}
            catch(RuntimeException denied){found=java.util.Collections.emptyList();unavailable=true;}
            final List<String> detected=found;
            final boolean failed=unavailable;
            if(Thread.currentThread().isInterrupted())return;
            main.post(()->{
                if(closed)return;
                discovery=null;
                if(failed)failures++;
                java.util.LinkedHashSet<String> union=new java.util.LinkedHashSet<>(pending);
                union.addAll(detected);
                pending.clear();
                pending.addAll(union);
                next();
            });
        },"EdgeSwitch detected games");
        discovery.start();
    }
    private void startSplit(){
        if(closed)return;
        pending.removeIf(pkg->EnableRules.enabled(context,pkg));
        if(!pending.isEmpty()&&shizukuAllowed()){
            // Restarting the same UserService immediately can lose its second connection.
            // Use one binding for the pair, then let next() retry only unresolved apps with root.
            shizuku=new ShizukuEnable(context,pending,ignored->{
                shizuku=null;
                if(!closed)next();
            });
            shizuku.start();
        } else next();
    }

    private boolean shizukuAllowed(){
        return Ui.prefs(context).getBoolean(ShizukuEnable.OPT_IN,false)&&ShizukuEnable.allowed();
    }

    private void next(){
        if(closed)return;
        if(index>=pending.size()){finish();return;}
        String pkg=pending.get(index);
        if(EnableRules.enabled(context,pkg)){resume(true);return;}
        if(!EnableRules.installed(context,pkg)){resume(false);return;}
        if(!splitPair&&shizukuAllowed()){
            shizuku=new ShizukuEnable(context,pkg,ignored->{
                shizuku=null;
                if(closed)return;
                if(EnableRules.enabled(context,pkg))resume(true);
                else tryRoot(pkg);
            });
            shizuku.start();
        } else tryRoot(pkg);
    }
    private void tryRoot(String pkg){
        if(!Ui.prefs(context).getBoolean(AppLaunch.ROOT_OPT_IN,false)){
            resume(false); return;
        }
        root=new Thread(()->{
            Process p=null;
            try{
                p=new ProcessBuilder(EnableCommand.forPackage(pkg,android.os.Process.myUid()))
                        .redirectErrorStream(true).start();
                command=p;
                p.waitFor(12,TimeUnit.SECONDS);
            } catch(InterruptedException stopped){Thread.currentThread().interrupt();return;}
            catch(java.io.IOException|RuntimeException ignored){}
            finally {
                if(p!=null) p.destroyForcibly();
                command=null;
            }
            main.post(()->{
                root=null;
                if(!closed)resume(EnableRules.enabled(context,pkg));
            });
        },"EdgeSwitch selected launch rule");
        root.start();
    }
    private void resume(boolean enabled){if(!enabled)failures++;index++;main.post(this::next);}
    private void expire(){if(!closed){failures+=pending.size()-index+(discovery!=null?1:0);finish();}}
    private void finish(){int result=failures;close();done.finished(result);}
    void close(){
        if(closed)return;
        closed=true;
        main.removeCallbacks(timeout);
        if(shizuku!=null){shizuku.close();shizuku=null;}
        if(root!=null){root.interrupt();root=null;}
        if(discovery!=null){discovery.interrupt();discovery=null;}
        Process p=command;
        if(p!=null)p.destroyForcibly();
    }
}
