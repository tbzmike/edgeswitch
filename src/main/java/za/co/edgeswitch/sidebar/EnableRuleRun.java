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
    private final boolean explicitSelected;
    private final Runnable timeout=this::expire;
    private volatile boolean closed;
    private int index,failures;
    private EnableRuleReport report;
    private boolean started,retryHandoffBind,observedRule;
    private final java.util.Set<String> shizukuAttempted=new java.util.HashSet<>();
    private ShizukuEnable shizuku;
    private Thread root,discovery,accessibilityThread;
    private List<AccessibilityDemand.Rule> accessibility=java.util.Collections.emptyList();
    private boolean accessStarted;
    private String actionOwner,actionRule;
    private volatile Process command;

    static List<String> needed(Context context,String pkg){
        List<String> found=new ArrayList<>();
        for(String helper:EnableRules.helpers(context,pkg))
            if(!EnableRules.enabled(context,helper))found.add(helper);
        return found;
    }

    static EnableRuleRun forLaunch(Context c,String pkg,Result result){
        return forLaunch(c,pkg,null,result);
    }
    static EnableRuleRun forLaunch(Context c,String pkg,String route,Result result){
        return forRule(c,pkg,route,EnableRuleReport.LAUNCH,result);
    }
    static EnableRuleRun forRule(Context c,String pkg,String source,Result result){
        return forRule(c,pkg,null,source,result);
    }
    static EnableRuleRun forRule(Context c,String pkg,String route,String source,Result result){
        if(!EnableRules.valid(c,pkg))return null;
        String rule=EnableRules.prefs(c).getString(pkg,"");
        if(rule.isEmpty())return null; // ordinary launcher tap: no helper parsing or queries
        List<String> configured=EnableRules.helpers(c,pkg);
        boolean games=EnableRules.allGames(c,pkg);
        List<AccessibilityDemand.Rule> actions=new ArrayList<>();
        String ownerSigner=null;
        for(AccessibilityDemand.Rule action:EnableRules.accessibility(c,pkg)){
            if(action.scope!=null&&route!=null&&ownerSigner==null)ownerSigner=AccessibilityKeepAlive.signer(c,pkg);
            if(AccessibilityRuleScope.match(action.scope,route,action.scopeSigner,ownerSigner)
                    &&(!action.enable||!AccessibilityDemand.scopeOnly(c,action.id)||action.scope!=null))actions.add(action);
        }
        if(configured.isEmpty()&&!games&&actions.isEmpty())return null;
        List<String> helpers=new ArrayList<>();
        EnableRuleReport report=new EnableRuleReport(pkg,rule,source);
        boolean observed=EnableRuleReport.DETECTION.equals(source);
        for(String helper:configured){
            EnableRules.HelperState state=EnableRules.state(c,helper);
            if(state==EnableRules.HelperState.ENABLED)continue;
            if(observed&&state==EnableRules.HelperState.ABSENT){report.skipped(helper);continue;}
            helpers.add(helper);
        }
        // A deliberate launch already targets this frozen app. Enable it
        // normally before its own explicitly configured service action. A
        // manual rule test or passive detection must never thaw solely for accessibility.
        if((EnableRuleReport.LAUNCH.equals(source)||EnableRuleReport.HANDOFF.equals(source))
                &&!EnableRules.enabled(c,pkg)&&actions.stream().anyMatch(a->a.enable&&pkg.equals(AccessibilityKeepAlivePolicy.pkg(a.id))))
            helpers.add(pkg);
        if(helpers.isEmpty()&&!games&&actions.isEmpty()){
            report.save(c,false);
            return null;
        }
        EnableRuleRun run=new EnableRuleRun(c,helpers,games?pkg:null,result);
        run.report=report;
        run.accessibility=actions;run.actionOwner=pkg;run.actionRule=rule;
        run.observedRule=observed;
        run.retryHandoffBind=EnableRuleReport.HANDOFF.equals(source);
        return run;
    }

    static void showBlocked(Context c){
        android.util.Log.i("EdgeSwitchRules","Launch blocked because an enable rule could not be completed");
        android.widget.Toast.makeText(c,"App not opened: a configured helper or accessibility action could not be verified. Open Enable rules for details.",
                android.widget.Toast.LENGTH_LONG).show();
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
    /** Deliberate two-app selection is distinct from an automatic helper rule.
     * Only the two clicked packages may be enabled; reuse existing authorization
     * without silently changing the general automatic-enable preference. */
    static EnableRuleRun forExplicitSplit(Context c,List<String> pending,Result done){
        if(pending==null||pending.isEmpty()||pending.size()>2)throw new IllegalArgumentException("Invalid selected pair");
        for(String pkg:pending)if(!RecentDismissPolicy.validPackage(pkg)||c.getPackageName().equals(pkg))
            throw new IllegalArgumentException("Invalid selected package");
        EnableRuleRun run=new EnableRuleRun(c,new ArrayList<>(new java.util.LinkedHashSet<>(pending)),null,true,true,done);
        run.retryHandoffBind=true;
        return run;
    }
    private EnableRuleRun(Context c,List<String> pending,String gamesFor,boolean splitPair,Result done){
        this(c,pending,gamesFor,splitPair,false,done);
    }
    private EnableRuleRun(Context c,List<String> pending,String gamesFor,boolean splitPair,boolean explicitSelected,Result done){
        context=c.getApplicationContext();this.pending=new ArrayList<>(pending);this.gamesFor=gamesFor;this.done=done;
        this.explicitSelected=explicitSelected;
        this.timeoutMs=splitPair?150000L:gamesFor==null?75000L:120000L;
    }
    void start(){
        started=true;
        main.postDelayed(timeout,timeoutMs);
        if(gamesFor==null){main.post(this::startBatch);return;}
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
                if(failed)recordFailure(null,EnableRuleReport.GAMES_FAILED,1);
                java.util.LinkedHashSet<String> union=new java.util.LinkedHashSet<>(pending);
                union.addAll(detected);
                pending.clear();
                pending.addAll(union);
                startBatch();
            });
        },"EdgeSwitch detected games");
        discovery.start();
    }
    private void startBatch(){
        if(closed)return;
        pending.removeIf(pkg->EnableRules.enabled(context,pkg));
        List<String> batch=new ArrayList<>();
        if(shizukuAllowed())for(String pkg:pending)
            if(!DhizukuFreezer.owns(context,pkg)&&EnableRules.installed(context,pkg))batch.add(pkg);
        if(batch.isEmpty()){next();return;}
        // Keep one UserService binding for the complete batch. Rebinding immediately
        // could lose the second connection, including when enabling detected games.
        if(report!=null)shizukuAttempted.addAll(batch);
        runShizukuBatch(batch,retryHandoffBind);
    }

    private void runShizukuBatch(List<String> batch,boolean canRetry){
        shizuku=new ShizukuEnable(context,batch,ignored->{
            shizuku=null;
            if(closed)return;
            // A handoff can bind just after the destination thaw unbound the same
            // Shizuku service. Old disconnect callbacks can race the new result.
            // Let the package state settle and retry once, only for these helpers.
            if(retryHandoffBind&&batch.stream().anyMatch(pkg->!EnableRules.enabled(context,pkg))){
                main.postDelayed(()->{
                    if(closed)return;
                    List<String> stillDisabled=new ArrayList<>();
                    for(String pkg:batch)
                        if(!EnableRules.enabled(context,pkg)&&EnableRules.installed(context,pkg))stillDisabled.add(pkg);
                    if(canRetry&&!stillDisabled.isEmpty()&&shizukuAllowed())
                        runShizukuBatch(stillDisabled,false);
                    else next();
                },1700);
                return;
            }
            next();
        });
        shizuku.start();
    }

    private boolean shizukuAllowed(){
        return explicitSelected?ShizukuEnable.allowed():ShizukuEnable.automaticAllowed(context);
    }

    private void next(){
        if(closed)return;
        if(index>=pending.size()){runAccessActions();return;}
        String pkg=pending.get(index);
        if(EnableRules.enabled(context,pkg)){resume(true,null);return;}
        if(DhizukuFreezer.owns(context,pkg)){
            root=new Thread(()->{
                DhizukuFreezer.change(context,pkg,pkg,false,()->!closed);
                main.post(()->{
                    root=null;
                    if(!closed)resume(EnableRules.enabled(context,pkg),EnableRuleReport.DHIZUKU_FAILED);
                });
            },"EdgeSwitch rule defrost");
            root.start();
            return;
        }
        if(!EnableRules.installed(context,pkg)){
            if(observedRule&&EnableRules.state(context,pkg)==EnableRules.HelperState.ABSENT){
                report.skipped(pkg);
                index++;
                main.post(this::next);
            }else resume(false,EnableRuleReport.NOT_FOUND);
            return;
        }
        tryRoot(pkg);
    }
    private void tryRoot(String pkg){
        if(!Ui.prefs(context).getBoolean(AppLaunch.ROOT_OPT_IN,false)
                &&!(explicitSelected&&AutoFreeze.rootFallback(context))){
            String cause=report==null?null:shizukuAttempted.contains(pkg)?EnableRuleReport.SHIZUKU_FAILED
                    :!ShizukuEnable.automaticOptIn(context)?EnableRuleReport.NO_ACCESS
                    :!ShizukuEnable.available()?EnableRuleReport.UNAVAILABLE
                    :EnableRuleReport.PERMISSION;
            resume(false,cause); return;
        }
        root=new Thread(()->{
            Process p=null;
            try{
                p=new ProcessBuilder(EnableCommand.forPackage(pkg,android.os.Process.myUid()))
                        .redirectErrorStream(true).start();
                command=p;
                if(p.waitFor(30,TimeUnit.SECONDS)&&p.exitValue()==0){
                    // A ROM may publish the new package state shortly after cmd exits.
                    long until=android.os.SystemClock.elapsedRealtime()+2000L;
                    while(!closed&&!EnableRules.enabled(context,pkg)
                            &&android.os.SystemClock.elapsedRealtime()<until)Thread.sleep(80);
                }
            } catch(InterruptedException stopped){Thread.currentThread().interrupt();return;}
            catch(java.io.IOException|RuntimeException ignored){}
            finally {
                if(p!=null) p.destroyForcibly();
                command=null;
            }
            main.post(()->{
                root=null;
                if(!closed)resume(EnableRules.enabled(context,pkg),EnableRuleReport.ROOT_FAILED);
            });
        },"EdgeSwitch selected launch rule");
        root.start();
    }
    private void recordFailure(String pkg,String reason,int count){
        failures+=count;
        if(report!=null)report.failed(pkg,reason,count);
    }
    private void resume(boolean enabled,String reason){
        String pkg=pending.get(index);
        if(!enabled)recordFailure(pkg,reason,1);
        else {
            AutoFreeze.rememberChanged(context,pkg);
            if(report!=null)report.verified();
        }
        index++;
        main.post(this::next);
    }
    private void runAccessActions(){
        if(accessibility.isEmpty()||failures>0){finish();return;}
        if(accessStarted)return;accessStarted=true;
        accessibilityThread=new Thread(()->{
            List<String> errors=new ArrayList<>();int successes=0;
            for(AccessibilityDemand.Rule action:accessibility){
                if(closed||Thread.currentThread().isInterrupted())return;
                if(observedRule&&EnableRules.state(context,AccessibilityKeepAlivePolicy.pkg(action.id))==EnableRules.HelperState.ABSENT)continue;
                String failure=AccessibilityDemand.execute(context,action,()->!closed&&!Thread.currentThread().isInterrupted()
                        &&actionRule.equals(EnableRules.prefs(context).getString(actionOwner,""))
                        &&(action.scope==null||action.scopeSigner.equals(AccessibilityKeepAlive.signer(context,actionOwner)))
                        &&(!action.enable||!AccessibilityDemand.scopeOnly(context,action.id)||action.scope!=null));
                if(failure!=null)errors.add(action.label()+": "+failure);else successes++;
            }
            final int passed=successes;
            main.post(()->{
                accessibilityThread=null;if(closed)return;
                for(String error:errors)recordFailure(null,error,1);
                if(report!=null)for(int i=0;i<passed;i++)report.accessibilityVerified();
                finish();
            });
        },"EdgeSwitch authorized accessibility rule");
        accessibilityThread.start();
    }
    private void expire(){
        if(!closed){
            recordFailure(null,EnableRuleReport.TIMEOUT,Math.max(1,pending.size()-index+(discovery!=null?1:0)));
            finish();
        }
    }
    private void finish(){
        if(report!=null)report.save(context,false);
        stop();
        done.finished(failures);
    }
    void close(){
        if(!closed&&started&&report!=null)report.save(context,true);
        stop();
    }
    private void stop(){
        if(closed)return;
        closed=true;
        main.removeCallbacks(timeout);
        if(shizuku!=null){shizuku.close();shizuku=null;}
        if(root!=null){root.interrupt();root=null;}
        if(discovery!=null){discovery.interrupt();discovery=null;}
        if(accessibilityThread!=null){accessibilityThread.interrupt();accessibilityThread=null;}
        Process p=command;
        if(p!=null)p.destroyForcibly();
    }
}
