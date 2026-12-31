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
    private static final String GRANT="grant:",SUSPEND="suspend:",SCOPE_ONLY="scope-only:";
    private static final Map<String,Pause> pauses=new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String,String> reconnectStatus=new java.util.concurrent.ConcurrentHashMap<>();
    private static ContentObserver observer;
    private static BroadcastReceiver packages;
    private static Context app;
    private static boolean mutating;
    private static final java.util.concurrent.atomic.AtomicBoolean OBSERVING=new java.util.concurrent.atomic.AtomicBoolean();
    private AccessibilityDemand(){}
    private static final class Pause {
        final String signer,expected;
        final boolean global,sole,deferred;final long freezeUntil;
        Pause(String signer,AccessibilityKeepAlive.Snapshot state,boolean sole){this(signer,state,sole,false,0);}
        Pause(String signer,AccessibilityKeepAlive.Snapshot state,boolean sole,boolean deferred,long freezeUntil){
            this.signer=signer;expected=state.raw;global=state.global;this.sole=sole;this.deferred=deferred;this.freezeUntil=freezeUntil;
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
            if(!on)return prefs(c).edit().remove(SUSPEND+choice.component).remove(SCOPE_ONLY+choice.component).commit();
            AccessibilityKeepAlive.Selection prior=AccessibilityKeepAlive.selected(c).get(choice.component);
            AccessibilityKeepAlive.Snapshot nativeState=AccessibilityKeepAlive.snapshot(c);
            return prior!=null&&prior.armed&&managed(c,choice.component,choice.signer)&&choice.signer.equals(prior.signer)
                    &&nativeState!=null&&nativeState.global&&nativeState.names.containsKey(choice.component)
                    &&prefs(c).edit().putString(SUSPEND+choice.component,choice.signer).commit();
        }
    }
    static boolean scopeOnly(Context c,String id){
        AccessibilityKeepAlive.Selection prior=AccessibilityKeepAlive.selected(c).get(id);
        return prior!=null&&suspendConfigured(c,id)&&prior.signer.equals(prefs(c).getString(SCOPE_ONLY+id,null));
    }
    static boolean setScopeOnly(Context c,AccessibilityKeepAlive.Choice choice,boolean on){
        synchronized(WRITES){
            if(!on)return prefs(c).edit().remove(SCOPE_ONLY+choice.component).commit();
            return suspendConfigured(c,choice.component)&&choice.signer!=null&&managed(c,choice.component,choice.signer)
                    &&prefs(c).edit().putString(SCOPE_ONLY+choice.component,choice.signer).commit();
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
            pauses.remove(id);reconnectStatus.remove(id);prefs(c).edit().remove(GRANT+id).remove(SUSPEND+id).remove(SCOPE_ONLY+id).commit();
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
        final String id,signer,scope,scopeSigner;final boolean enable;
        Rule(String id,String signer,boolean enable){this(id,signer,enable,null,null);}
        Rule(String id,String signer,boolean enable,String scope,String scopeSigner){this.id=id;this.signer=signer;this.enable=enable;this.scope=scope;this.scopeSigner=scopeSigner;}
        String token(){return "@access "+(enable?"on":"off")+" "+id+" "+signer+(scope==null?"":" "+scopeSigner+" "+AccessibilityRuleScope.encode(scope));}
        String label(){return (enable?"Enable accessibility: ":"Disable accessibility: ")+id+(scope==null?"":" · Only "+scope);}
        static Rule parse(String line){
            String[] p=line.split(" ",-1);
            if((p.length!=4&&p.length!=6)||!"@access".equals(p[0])||!("on".equals(p[1])||"off".equals(p[1]))
                    ||AccessibilityKeepAlivePolicy.component(p[2])==null||!p[3].matches("[0-9a-f]{64}"))return null;
            String route=p.length==6?AccessibilityRuleScope.decode(p[5]):null;
            if(p.length==6&&(route==null||!p[4].matches("[0-9a-f]{64}")))return null;
            return new Rule(AccessibilityKeepAlivePolicy.component(p[2]),p[3],"on".equals(p[1]),route,p.length==6?p[4]:null);
        }
    }
    static String route(ComponentName name,SearchAction action){
        if(action!=null){
            if(action.contact)return null;
            if(action.shortcutId()!=null)return AccessibilityRuleScope.shortcut(action.shortcutId());
            Intent intent=action.publicIntent();ComponentName exact=intent==null?null:intent.getComponent();
            return exact!=null&&action.packageName.equals(exact.getPackageName())?AccessibilityRuleScope.activity(exact.getClassName()):null;
        }
        return name==null?null:AccessibilityRuleScope.activity(name.getClassName());
    }
    static final class RouteChoice{
        final String route,label;
        RouteChoice(String route,String label){this.route=route;this.label=label;}
    }
    static List<RouteChoice> routes(Context c,String owner){
        LinkedHashMap<String,RouteChoice> choices=new LinkedHashMap<>();
        String label=SavedShortcuts.owner(c,owner,Collections.emptyMap());
        for(SearchAction action:ShortcutSearch.forApp(c,owner,label)){
            String exact=route(null,action);
            if(exact!=null&&owner.equals(action.packageName))choices.putIfAbsent(exact,new RouteChoice(exact,action.label+" ("+exact+")"));
        }
        for(SavedShortcuts.Item saved:SavedShortcuts.list(c)){
            if(!owner.equals(saved.pkg))continue;
            SearchAction action=SavedShortcuts.find(c,saved.key);if(action==null)continue;
            String exact=route(null,action);
            if(exact!=null)choices.putIfAbsent(exact,new RouteChoice(exact,action.label+" ("+exact+")"));
        }
        android.content.pm.PackageManager pm=c.getPackageManager();
        Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(owner);
        for(android.content.pm.ResolveInfo item:pm.queryIntentActivities(launcher,AppLaunch.MATCH_INACTIVE)){
            android.content.pm.ActivityInfo info=item.activityInfo;
            if(info==null||!info.exported||!owner.equals(info.packageName)||info.permission!=null&&c.checkSelfPermission(info.permission)!=android.content.pm.PackageManager.PERMISSION_GRANTED)continue;
            String exact=AccessibilityRuleScope.activity(info.name);
            if(exact!=null)choices.putIfAbsent(exact,new RouteChoice(exact,"Activity: "+info.name));
        }
        // Exact exported, permission-accessible components also support
        // actual deep-link/file chooser handoffs. No arbitrary hidden
        // component launch is created by this picker.
        try{
            android.content.pm.PackageInfo info=pm.getPackageInfo(owner,android.content.pm.PackageManager.GET_ACTIVITIES|AppLaunch.MATCH_INACTIVE);
            if(info.activities!=null)for(android.content.pm.ActivityInfo activity:info.activities){
                if(activity==null||!activity.exported||!owner.equals(activity.packageName)
                        ||activity.permission!=null&&c.checkSelfPermission(activity.permission)!=android.content.pm.PackageManager.PERMISSION_GRANTED
                        ||!AppLaunch.isLauncherComponentEnabled(pm,activity))continue;
                String exact=AccessibilityRuleScope.activity(activity.name);
                if(exact!=null)choices.putIfAbsent(exact,new RouteChoice(exact,"Activity: "+activity.name));
            }
        }catch(android.content.pm.PackageManager.NameNotFoundException|RuntimeException unavailable){}
        List<RouteChoice> out=new ArrayList<>(choices.values());out.sort(Comparator.comparing(x->x.label.toLowerCase(Locale.ROOT)));
        return out;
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
    // The existing Keep Alive freeze transaction has observed an exact
    // selected loss while the package was genuinely frozen. Hand off
    // continuously to the demand observer before disarming Keep Alive.
    static boolean recordScopedFreezeStop(Context c,String id,String signer,String expected,boolean global,long freezeUntil,BooleanSupplier allowed){
        synchronized(WRITES){
            AccessibilityKeepAlive.Snapshot live=AccessibilityKeepAlive.snapshot(c);
            if(!allowed.getAsBoolean()||!managed(c,id,signer)||!scopeOnly(c,id)||!identity(c,id,signer)
                    ||live==null||live.global!=global||!expected.equals(live.raw)||live.names.containsKey(id)||!watch(c))return false;
            if(!allowed.getAsBoolean()){stopIfIdle();return false;}
            pauses.put(id,new Pause(signer,live,!global&&live.raw.isEmpty(),true,freezeUntil));
            return true;
        }
    }
    // Only across a locally verified exact append by another normal Keep
    // Alive service, never across arbitrary native authorization changes.
    static void advanceKnownRestore(Context c,String expected,boolean oldGlobal,AccessibilityKeepAlive.Snapshot after){
        synchronized(WRITES){
            if(after==null)return;
            for(Map.Entry<String,Pause> entry:pauses.entrySet()){
                Pause p=entry.getValue();
                if(p.global==oldGlobal&&p.expected.equals(expected)&&!after.names.containsKey(entry.getKey()))
                    pauses.put(entry.getKey(),new Pause(p.signer,after,false,p.deferred,p.freezeUntil));
            }
        }
    }
    private static void invalidate(Context c){
        AccessibilityKeepAlive.Snapshot live=AccessibilityKeepAlive.snapshot(c);
        for(Map.Entry<String,Pause> entry:pauses.entrySet()){
            String id=entry.getKey();Pause proof=entry.getValue();
            if(live==null||live.names.containsKey(id)||proof.deferred&&(!scopeOnly(c,id)||!AccessibilityKeepAlive.enabled(c))){
                pauses.remove(id,proof);continue;
            }
            if(proof.matches(live))continue;
            // A ROM may subtract several services of the *same* genuinely
            // frozen package on separate notifications. Continue the exact
            // observed proof only within its original bounded transaction;
            // no additions, unrelated removals or global toggles are accepted.
            String pkg=AccessibilityKeepAlivePolicy.pkg(id);
            if(proof.deferred&&live.global==proof.global&&SystemClock.elapsedRealtime()<proof.freezeUntil
                    &&SearchAction.frozen(c,pkg)
                    &&AccessibilityKeepAlivePolicy.loss(proof.expected,live.raw,pkg,Collections.singleton(id))!=null){
                pauses.replace(id,proof,new Pause(proof.signer,live,proof.sole,true,proof.freezeUntil));
            }else pauses.remove(id,proof);
        }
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
    static String reconnectStatus(String id){return reconnectStatus.getOrDefault(id,"No scoped restart attempted this process");}
    static String status(Context c,String id,String signer,AccessibilityKeepAlive.Snapshot nativeState){
        if(!managed(c,id,signer))return "On-demand controls not allowed";
        Pause stop=pauses.get(id);
        return nativeState!=null&&nativeState.names.containsKey(id)?"On-demand allowed · Android authorized":
                    stop!=null&&stop.matches(nativeState)&&(!stop.deferred||scopeOnly(c,id)&&AccessibilityKeepAlive.enabled(c))?(stop.deferred?"Revoked on verified freeze · Waiting for exact rule or explicit Enable now":"Stopped by EdgeSwitch · Can enable on demand"):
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
            if(SearchAction.frozen(c,pkg))return "App is frozen; enable it normally first. No service action changed it.";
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
            if(action.enable&&before.names.containsKey(action.id)){if(before.global)AccessibilityKeepAlive.rearmAfterDemand(c,action.id,action.signer);return connection(c,action.id,true,allowed);}
            if(!action.enable&&!before.names.containsKey(action.id)){
                AccessibilityKeepAlive.pauseForDemand(c,action.id);
                return null; // Already absent; no new proof created.
            }
            Pause proof=pauses.get(action.id);
            if(action.enable&&(proof==null||!proof.signer.equals(action.signer)||!proof.matches(before)||proof.deferred&&(!scopeOnly(c,action.id)||!AccessibilityKeepAlive.enabled(c))))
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
                    carried.put(e.getKey(),new Pause(e.getValue().signer,after,after.raw.isEmpty(),e.getValue().deferred,e.getValue().freezeUntil));
                pauses.clear();pauses.putAll(carried);
                String connected=connection(c,action.id,action.enable,allowed);
                if(action.enable&&connected!=null&&proof!=null&&proof.deferred){
                    // A genuine freeze may leave Android's crashed-service
                    // suppression even after the exact native authorization
                    // was restored. The original per-service verified-thaw
                    // restart consent covers this one deferred thaw action.
                    connected=restartScopedOnce(c,action,revised,connected,allowed);
                }
                if(sole)try{Thread.sleep(400);}catch(InterruptedException stop){Thread.currentThread().interrupt();pauses.clear();return "Interrupted.";}
                AccessibilityKeepAlive.Snapshot verified=AccessibilityKeepAlive.snapshot(c);
                if(verified==null||!revised.equals(verified.raw)){
                    pauses.clear();return connected==null?"Authorization changed during verification; no re-enable proof.":connected;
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
    private static boolean restartContext(Context c,Rule action,String raw,BooleanSupplier allowed){
        if(!allowed.getAsBoolean()||!managed(c,action.id,action.signer)
                ||!scopeOnly(c,action.id)||!AccessibilityKeepAlive.enabled(c)
                ||!AccessibilityKeepAlive.restartOptIn(c,action.id)||!identity(c,action.id,action.signer)
                ||SearchAction.frozen(c,AccessibilityKeepAlivePolicy.pkg(action.id)))return false;
        AccessibilityKeepAlive.Snapshot current=AccessibilityKeepAlive.snapshot(c);
        return current!=null&&current.global&&raw.equals(current.raw);
    }
    private static int restartBridge(Context c,Rule action,String raw,boolean remove,BooleanSupplier allowed)throws InterruptedException{
        if(!allowed.getAsBoolean())return AccessibilityRestoreBridge.STATE_CHANGED;
        String pkg=AccessibilityKeepAlivePolicy.pkg(action.id);String[] ids={action.id};
        int outcome=AccessibilityRestoreBridge.PROVIDER_UNAVAILABLE;
        if(ShizukuEnable.allowed())try(ShizukuRecents session=new ShizukuRecents(c,"selected_scoped_accessibility_restart")){
            // Reuse the existing verified-thaw restart bridge: removal must
            // see the selected service disconnected and another authorized
            // service actually connected on the privileged side, too.
            outcome=session.accessibilityChangeDetailed(pkg,raw,action.signer,ids,4500L,allowed,remove);
        }
        if(AccessibilityRecoveryOutcome.rootFallback(outcome,rootAllowed(c))&&allowed.getAsBoolean())
            outcome=AccessibilityRestoreBridge.rootChangeResult(c,pkg,raw,action.signer,ids,remove);
        return outcome;
    }
    private static String restartScopedOnce(Context c,Rule action,String restored,String previous,BooleanSupplier allowed)throws InterruptedException{
        if(!restartContext(c,action,restored,allowed)){
            reconnectStatus.put(action.id,"Not restarted: exact scoped thaw restart consent or state unavailable");
            return previous+" Enable the optional verified-thaw restart or use Android Settings.";
        }
        Set<String> connected=AccessibilityKeepAlive.boundSnapshot(c);
        if(connected!=null&&connected.contains(action.id))return null;
        String removed=AccessibilityKeepAlivePolicy.restartRemoval(restored,action.id,connected);
        if(removed==null){
            reconnectStatus.put(action.id,"Not restarted: no other authorized connected service, or connection unknown");
            return previous+" No safe one-time restart is available.";
        }
        // Observe the exact two native authorization states during this one
        // bounded transaction. If another actor edits the global setting or
        // any unrelated entry, or adds the service before our own re-add,
        // invalidate the operation; never retry a possible user change.
        final java.util.concurrent.atomic.AtomicInteger phase=new java.util.concurrent.atomic.AtomicInteger(0);
        final java.util.concurrent.atomic.AtomicBoolean invalid=new java.util.concurrent.atomic.AtomicBoolean();
        HandlerThread watcher=new HandlerThread("EdgeSwitch scoped restart witness");watcher.start();
        ContentObserver witness=new ContentObserver(new Handler(watcher.getLooper())){
            @Override public void onChange(boolean self){
                AccessibilityKeepAlive.Snapshot live=AccessibilityKeepAlive.snapshot(c);
                int step=phase.get();
                if(live==null||!live.global||step==1&&!removed.equals(live.raw)
                        ||step!=1&&!restored.equals(live.raw)&&!removed.equals(live.raw))invalid.set(true);
            }
        };
        try{
            try{
                c.getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),false,witness);
                c.getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_ENABLED),false,witness);
            }catch(RuntimeException denied){reconnectStatus.put(action.id,"Not restarted: authorization changes cannot be observed");return previous;}
            reconnectStatus.put(action.id,"One exact restart after verified scoped thaw");
            int outcome=restartBridge(c,action,restored,true,()->!invalid.get()&&restartContext(c,action,restored,allowed));
            if(outcome!=AccessibilityRestoreBridge.RESTORED){reconnectStatus.put(action.id,"Exact remove not verified; no retry");return previous;}
            phase.set(1);
            if(!restartContext(c,action,removed,allowed)||invalid.get()){
                reconnectStatus.put(action.id,"State changed after exact remove; no retry");
                return "Scoped restart interrupted. Review this service in Android Settings.";
            }
            // Match the established, native-tested verified-thaw restart settle interval.
            Thread.sleep(1200L);
            // The exact removed state must remain unchanged, with another
            // service still connected, before the one permitted re-add.
            Set<String> other=AccessibilityKeepAlive.boundSnapshot(c);
            Map<String,String> nativeNames=AccessibilityKeepAlivePolicy.parse(removed);
            if(invalid.get()||other==null||nativeNames==null||other.stream().noneMatch(nativeNames::containsKey)
                    ||!restartContext(c,action,removed,allowed)){
                reconnectStatus.put(action.id,"State or another service changed before re-add; no retry");
                return "Scoped restart not confirmed. Review Android Accessibility settings.";
            }
            phase.set(2);
            outcome=restartBridge(c,action,removed,false,()->!invalid.get()&&restartContext(c,action,removed,allowed));
            if(outcome!=AccessibilityRestoreBridge.RESTORED||invalid.get()||!restartContext(c,action,restored,allowed)){
                reconnectStatus.put(action.id,"Exact re-add not confirmed; no retry");
                return "Scoped restart not confirmed. Review Android Accessibility settings.";
            }
            String result=connection(c,action.id,true,allowed);
            reconnectStatus.put(action.id,result==null?"Android reports connected after one verified scoped restart":"Still disconnected after one verified scoped restart; no retry");
            return result;
        }finally{
            try{c.getContentResolver().unregisterContentObserver(witness);}catch(RuntimeException ignored){}
            watcher.quitSafely();
        }
    }
    private static String connection(Context c,String id,boolean enabled,BooleanSupplier allowed){
        long until=SystemClock.elapsedRealtime()+5000;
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
