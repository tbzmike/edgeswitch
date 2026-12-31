package za.co.edgeswitch.sidebar;

import android.content.*;
import android.database.ContentObserver;
import android.os.*;
import android.provider.Settings;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Explicit per-service actions, not a general accessibility permission grant.
 * A missing authorization can only be restored from a continuously observed
 * EdgeSwitch-authored stop or the existing verified freeze recovery path.
 */
final class AccessibilityDemand {
    static final Object WRITES=new Object();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final String GRANT="grant:",SUSPEND="suspend:";
    private static final Map<String,Pause> pauses=new java.util.concurrent.ConcurrentHashMap<>();
    private static ContentObserver observer;
    private static BroadcastReceiver packages;
    private static Context app;
    private static boolean mutating;
    private static final java.util.concurrent.atomic.AtomicBoolean OBSERVING=new java.util.concurrent.atomic.AtomicBoolean();
    private AccessibilityDemand(){}
    private static final class Pause {
        final String signer,expected;
        final boolean global,sole;
        Pause(String signer,AccessibilityKeepAlive.Snapshot state,boolean sole){
            this.signer=signer;expected=state.raw;global=state.global;this.sole=sole;
        }
        boolean matches(AccessibilityKeepAlive.Snapshot current){
            return current!=null&&expected.equals(current.raw)&&global==current.global;
        }
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("accessibility_demand",0);}
    static boolean managed(Context c,String id,String signer){
        return id!=null&&signer!=null&&signer.equals(prefs(c).getString(GRANT+id,null));
    }
    static boolean suspendConfigured(Context c,String id){
        AccessibilityKeepAlive.Selection prior=AccessibilityKeepAlive.selected(c).get(id);
        return prior!=null&&managed(c,id,prior.signer)&&prior.signer.equals(prefs(c).getString(SUSPEND+id,null));
    }
    static boolean suspendOnFreeze(Context c,String id){
        AccessibilityKeepAlive.Selection prior=AccessibilityKeepAlive.selected(c).get(id);
        return prior!=null&&prior.armed&&suspendConfigured(c,id);
    }
    static boolean setSuspend(Context c,AccessibilityKeepAlive.Choice choice,boolean on){
        synchronized(WRITES){
            if(!on)return prefs(c).edit().remove(SUSPEND+choice.component).commit();
            AccessibilityKeepAlive.Selection prior=AccessibilityKeepAlive.selected(c).get(choice.component);
            AccessibilityKeepAlive.Snapshot nativeState=AccessibilityKeepAlive.snapshot(c);
            return prior!=null&&prior.armed&&managed(c,choice.component,choice.signer)&&choice.signer.equals(prior.signer)
                    &&nativeState!=null&&nativeState.global&&nativeState.names.containsKey(choice.component)
                    &&prefs(c).edit().putString(SUSPEND+choice.component,choice.signer).commit();
        }
    }
    static boolean enroll(Context c,AccessibilityKeepAlive.Choice choice){
        synchronized(WRITES){
            if(choice==null||!choice.usable||choice.frozen||choice.signer==null||!identity(c,choice.component,choice.signer))return false;
            AccessibilityKeepAlive.Snapshot live=AccessibilityKeepAlive.snapshot(c);
            // First authorization happens only in Android Settings.
            return live!=null&&live.global&&live.names.containsKey(choice.component)
                    &&prefs(c).edit().putString(GRANT+choice.component,choice.signer).commit();
        }
    }
    static void forget(Context c,String id){
        synchronized(WRITES){
            pauses.remove(id);prefs(c).edit().remove(GRANT+id).remove(SUSPEND+id).commit();
            stopIfIdle();
        }
    }
    static List<Rule> available(Context c){
        List<Rule> list=new ArrayList<>();
        for(Map.Entry<String,?> e:prefs(c).getAll().entrySet()){
            if(!e.getKey().startsWith(GRANT)||!(e.getValue() instanceof String))continue;
            String id=AccessibilityKeepAlivePolicy.component(e.getKey().substring(GRANT.length()));
            String signer=(String)e.getValue();
            if(id!=null&&signer.matches("[0-9a-f]{64}")&&list.size()<AccessibilityKeepAlivePolicy.MAX_SERVICES)
                list.add(new Rule(id,signer,true));
        }
        list.sort(Comparator.comparing(r->r.id));return list;
    }
    static final class Rule {
        final String id,signer;final boolean enable;
        Rule(String id,String signer,boolean enable){this.id=id;this.signer=signer;this.enable=enable;}
        String token(){return "@access "+(enable?"on":"off")+" "+id+" "+signer;}
        String label(){return (enable?"Enable accessibility: ":"Disable accessibility: ")+id;}
        static Rule parse(String line){
            String[] p=line.split(" ",-1);
            if(p.length!=4||!"@access".equals(p[0])||!("on".equals(p[1])||"off".equals(p[1]))
                    ||AccessibilityKeepAlivePolicy.component(p[2])==null||!p[3].matches("[0-9a-f]{64}"))return null;
            return new Rule(AccessibilityKeepAlivePolicy.component(p[2]),p[3],"on".equals(p[1]));
        }
    }
    private static boolean identity(Context c,String id,String signer){
        String pkg=AccessibilityKeepAlivePolicy.pkg(id);
        return pkg!=null&&AccessibilityKeepAlive.eligible(pkg,c)&&signer.equals(AccessibilityKeepAlive.signer(c,pkg))
                &&AccessibilityKeepAlive.declared(c,id);
    }
    private static boolean watch(Context c){
        if(observer!=null)return true;
        Context ctx=c.getApplicationContext();app=ctx;
        observer=new ContentObserver(MAIN){@Override public void onChange(boolean self){
            // No work in the callback except a bounded comparison of pending stops.
            // Avoid a native binder call on the panel/UI thread.
            if(OBSERVING.compareAndSet(false,true))new Thread(()->{
                synchronized(WRITES){OBSERVING.set(false);if(!mutating)invalidate(ctx);}
            },"EdgeSwitch selected stop observation").start();
        }};
        packages=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
            if(i==null||i.getData()==null)return;String pkg=i.getData().getSchemeSpecificPart();
            if(!Intent.ACTION_PACKAGE_REMOVED.equals(i.getAction())||i.getBooleanExtra(Intent.EXTRA_REPLACING,false))return;
            new Thread(()->{synchronized(WRITES){for(Iterator<String> keys=pauses.keySet().iterator();keys.hasNext();)
                if(pkg.equals(AccessibilityKeepAlivePolicy.pkg(keys.next())))keys.remove();stopIfIdle();}},"EdgeSwitch removed service").start();
        }};
        try{
            ctx.getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),false,observer);
            ctx.getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_ENABLED),false,observer);
            IntentFilter f=new IntentFilter(Intent.ACTION_PACKAGE_REMOVED);f.addDataScheme("package");
            if(Build.VERSION.SDK_INT>=33)ctx.registerReceiver(packages,f,Context.RECEIVER_NOT_EXPORTED);else ctx.registerReceiver(packages,f);
            return true;
        }catch(RuntimeException unavailable){stopObserver();return false;}
    }
    private static void invalidate(Context c){
        AccessibilityKeepAlive.Snapshot live=AccessibilityKeepAlive.snapshot(c);
        pauses.entrySet().removeIf(e->!e.getValue().matches(live)||live.names.containsKey(e.getKey()));
        stopIfIdle();
    }
    private static void stopIfIdle(){if(pauses.isEmpty()&&!mutating)stopObserver();}
    private static void stopObserver(){
        if(app!=null&&observer!=null)try{app.getContentResolver().unregisterContentObserver(observer);}catch(RuntimeException ignored){}
        if(app!=null&&packages!=null)try{app.unregisterReceiver(packages);}catch(RuntimeException ignored){}
        observer=null;packages=null;app=null;
    }
    private static boolean rootAllowed(Context c){
        return AutoFreeze.prefs(c).getBoolean(AutoFreeze.ROOT_FALLBACK,false)||Ui.prefs(c).getBoolean(AppLaunch.ROOT_OPT_IN,false);
    }
    static int change(Context c,String pkg,String signer,String[] ids,int mode,AccessibilityKeepAlive.Snapshot state,BooleanSupplier stillAllowed)throws InterruptedException{
        int result=AccessibilityRestoreBridge.PROVIDER_UNAVAILABLE;
        if(ShizukuEnable.allowed())try(ShizukuRecents session=new ShizukuRecents(c,"selected_accessibility_action")){
            result=session.demandAccessibility(pkg,state.raw,signer,ids,mode,state.global,4500L,stillAllowed);
        }
        if(AccessibilityRecoveryOutcome.rootFallback(result,rootAllowed(c))&&stillAllowed.getAsBoolean())
            result=AccessibilityRestoreBridge.rootDemandResult(c,pkg,state.raw,signer,ids,mode,state.global);
        return result;
    }
    static String status(Context c,String id,String signer,AccessibilityKeepAlive.Snapshot nativeState){
        if(!managed(c,id,signer))return "On-demand controls not allowed";
        Pause stop=pauses.get(id);
        return nativeState!=null&&nativeState.names.containsKey(id)?"On-demand allowed · Android authorized":
                    stop!=null&&stop.matches(nativeState)?"Stopped by EdgeSwitch · Can enable on demand":
                    "On-demand allowed · Native authorization absent; use Android Settings if not restored by verified thaw";
    }
    /** One bounded operation per visible action or saved rule; no background
     * auto-regrant on observer changes. Result is null only for verified success. */
    static String execute(Context c,Rule action,BooleanSupplier allowed){
        if(action==null||!managed(c,action.id,action.signer))return "Exact service has no on-demand consent.";
        String pkg=AccessibilityKeepAlivePolicy.pkg(action.id);
        // A real application thaw may have returned before Android's existing
        // Keep Alive proof was processed. Let that path finish first, outside WRITES.
        if(action.enable){
            AccessibilityKeepAlive.Snapshot initial=AccessibilityKeepAlive.snapshot(c);
            if(initial!=null&&!initial.names.containsKey(action.id)&&AccessibilityKeepAlive.pendingForDemand(c,action.id)){
                AccessibilityKeepAlive.verifyNow(c);
                long deadline=SystemClock.elapsedRealtime()+7200;
                while(allowed.getAsBoolean()&&AccessibilityKeepAlive.pendingForDemand(c,action.id)
                        &&SystemClock.elapsedRealtime()<deadline){
                    try{Thread.sleep(100);}catch(InterruptedException stop){Thread.currentThread().interrupt();return "Action interrupted.";}
                }
            }
        }
        synchronized(WRITES){
            if(!allowed.getAsBoolean())return "Action cancelled.";
            if(!managed(c,action.id,action.signer)||!identity(c,action.id,action.signer))return "Service identity not verified. Review Android authorization.";
            boolean frozen=SearchAction.frozen(c,pkg);
            if(action.enable&&frozen)return "App is frozen; enable it normally first. No service action changed it.";
            AccessibilityKeepAlive.Snapshot before=AccessibilityKeepAlive.snapshot(c);
            if(before==null)return "Android accessibility state unavailable.";
            if(action.enable&&before.names.containsKey(action.id))return connection(c,action.id,true,allowed);
            if(!action.enable&&!before.names.containsKey(action.id)){
                AccessibilityKeepAlive.pauseForDemand(c,action.id);
                return null; // Already absent; no new proof created.
            }
            Pause proof=pauses.get(action.id);
            if(action.enable&&(proof==null||!proof.signer.equals(action.signer)||!proof.matches(before)))
                return "No verified EdgeSwitch stop or thaw proof. Authorize the exact service in Android Settings.";
            if(!action.enable&&!before.global)return "Android Accessibility is off. No setting changed.";
            if(!watch(c))return "Cannot continuously verify service authorization. No setting changed.";
            boolean sole=!action.enable&&before.names.size()==1;
            String revised=action.enable?AccessibilityKeepAlivePolicy.append(before.raw,pkg,Collections.singleton(action.id)):
                    AccessibilityKeepAlivePolicy.removeExact(before.raw,pkg,Collections.singleton(action.id));
            if(revised==null){stopIfIdle();return "Authorization list changed.";}
            if(!action.enable)AccessibilityKeepAlive.pauseForDemand(c,action.id);
            mutating=true;
            try{
                int result=change(c,pkg,action.signer,new String[]{action.id},
                        action.enable?AccessibilityRestoreBridge.DEMAND_ENABLE:frozen?AccessibilityRestoreBridge.FROZEN_DISABLE:AccessibilityRestoreBridge.DEMAND_DISABLE,before,()->{
                            AccessibilityKeepAlive.Snapshot live=AccessibilityKeepAlive.snapshot(c);
                            return allowed.getAsBoolean()&&managed(c,action.id,action.signer)&&identity(c,action.id,action.signer)
                                    &&SearchAction.frozen(c,pkg)==frozen&&live!=null&&live.global==before.global&&live.raw.equals(before.raw);
                        });
                AccessibilityKeepAlive.Snapshot after=AccessibilityKeepAlive.snapshot(c);
                if(result!=AccessibilityRestoreBridge.RESTORED||after==null||!revised.equals(after.raw)){
                    pauses.clear();return "Accessibility action not confirmed (provider result "+result+"). No retry.";
                }
                // Carry other valid pending stops only across this exact,
                // locally verified transaction, never arbitrary native edits.
                Map<String,Pause> carried=new HashMap<>();
                for(Map.Entry<String,Pause> e:pauses.entrySet())if(!action.id.equals(e.getKey())&&e.getValue().matches(before))
                    carried.put(e.getKey(),new Pause(e.getValue().signer,after,after.raw.isEmpty()));
                pauses.clear();pauses.putAll(carried);
                String connected=connection(c,action.id,action.enable,allowed);
                if(sole)try{Thread.sleep(400);}catch(InterruptedException stop){Thread.currentThread().interrupt();pauses.clear();return "Interrupted.";}
                AccessibilityKeepAlive.Snapshot verified=AccessibilityKeepAlive.snapshot(c);
                if(verified==null||!revised.equals(verified.raw)){
                    pauses.clear();return "Authorization changed during verification; no re-enable proof.";
                }
                // The only permitted global-off proof is an immediate,
                // verified exact stop of the sole authorized service.
                if(!action.enable)pauses.put(action.id,new Pause(action.signer,verified,sole&&!verified.global));
                else if(verified.global)AccessibilityKeepAlive.rearmAfterDemand(c,action.id,action.signer);
                return connected;
            }catch(InterruptedException stopped){Thread.currentThread().interrupt();pauses.clear();return "Interrupted; check Android Accessibility settings.";}
            finally{mutating=false;stopIfIdle();}
        }
    }
    private static String connection(Context c,String id,boolean enabled,BooleanSupplier allowed){
        long until=SystemClock.elapsedRealtime()+2000;
        // Bounded verification after explicit mutation, not persistent polling.
        for(;;){
            AccessibilityKeepAlive.Snapshot nativeState=AccessibilityKeepAlive.snapshot(c);
            Set<String> live=AccessibilityKeepAlive.boundSnapshot(c);
            if(nativeState!=null&&nativeState.names.containsKey(id)==enabled&&(!enabled||nativeState.global)
                    &&live!=null&&live.contains(id)==enabled)return null;
            if(!allowed.getAsBoolean()||SystemClock.elapsedRealtime()>=until)
                return nativeState!=null&&nativeState.names.containsKey(id)==enabled?
                        "Authorization changed, but Android connection not yet verified.":"Requested authorization not verified.";
            try{Thread.sleep(100);}catch(InterruptedException cancel){Thread.currentThread().interrupt();return "Interrupted.";}
        }
    }
}
