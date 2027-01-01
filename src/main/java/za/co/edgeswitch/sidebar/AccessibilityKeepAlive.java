package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.*;
import android.content.pm.*;
import android.database.ContentObserver;
import android.os.*;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Optional, per-service consent. A missing authorization is NEVER restored from a
 * preference. Only an observed target-only subtraction during a verified package
 * freeze can produce an in-memory, continuously observed restoration proof.
 */
final class AccessibilityKeepAlive {
    private static final String MASTER="master",PREFIX="s:",RESTART="restart:";
    private static final Object LOCK=new Object();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final AtomicBoolean RUNNING=new AtomicBoolean(), DIRTY=new AtomicBoolean();
    private static Context app; private static volatile ContentObserver observer; private static volatile boolean observerReady; private static BroadcastReceiver packages;
    private static AccessibilityManager manager; private static Object servicesListener;
    private static AccessibilityManager.AccessibilityStateChangeListener stateListener;
    private static long generation;
    private static final String PAUSED="Authorization absent or changed; resume in Android Settings";
    private static final Map<String,Freeze> freezing=new HashMap<>();
    private static final Map<String,Proof> proofs=new HashMap<>();
    // Prior connected, restart-opted service with unchanged native authorization during an actual freeze.
    private static final Map<String,Retained> retained=new HashMap<>();
    private static final Map<String,ScopedProof> scopedPending=new HashMap<>();
    private static final Set<String> restoring=new HashSet<>(),soleRestoring=new HashSet<>();
    private static final Map<String,String> transientStatus=new HashMap<>();
    // Local, per-selected-service last recovery only; no private content or history.
    private static final Map<String,RecoveryTrace> lastRecovery=new HashMap<>();
    private static final Map<String,String> lastRestart=new HashMap<>();
    private static final Map<String,Proof> pendingRestart=new HashMap<>();
    private static final Map<String,RestartTransaction> restartTransactions=new HashMap<>();
    private static final class RestartTransaction {
        final Proof proof; final String before,removed,after; boolean sawRemoval,reenableDispatched,invalidated;
        RestartTransaction(Proof p,String b,String r,String a){proof=p;before=b;removed=r;after=a;}
    }
    private static final long RESTART_WAIT=3000,RESTART_SETTLE=1200;
    // Local selected-package decisions only, independent of the general report.
    private static final Map<String,String> lastManualFreeze=new HashMap<>(),lastAutoFreeze=new HashMap<>(),lastFreezeObservation=new HashMap<>();
    static Set<String> selectedPackages(Context c){
        Set<String> out=new HashSet<>();
        if(enabled(c))for(String id:selected(c).keySet())out.add(AccessibilityKeepAlivePolicy.pkg(id));
        return out;
    }
    static void recordFreeze(Context c,String pkg,boolean manual,String reason){
        // Diagnostics are optional; never affect a freezer transaction.
        try{
            if(!enabled(c)||!selectedPackages(c).contains(pkg))return;
            synchronized(LOCK){
                Map<String,String> target=manual?lastManualFreeze:lastAutoFreeze;
                target.keySet().retainAll(selectedPackages(c));
                target.put(pkg,android.text.format.DateFormat.getTimeFormat(c).format(new Date())+" · "+reason);
            }
        }catch(RuntimeException unavailable){/* no effect on freezing */}
    }
    private static void observationFailed(Context c,String pkg){
        synchronized(LOCK){
            freezing.remove(pkg);proofs.remove(pkg);retained.remove(pkg);scopedPending.entrySet().removeIf(e->pkg.equals(e.getValue().freeze.pkg));
            noteObservation(c,pkg,"Observation failed; no recovery proof retained.");
            for(String id:selected(c).keySet())if(pkg.equals(AccessibilityKeepAlivePolicy.pkg(id)))
                transientStatus.put(id,"Freeze observation unavailable · No automatic authorization restoration");
        }
    }
    // Called only while LOCK is held. Keep just one reason per selected package.
    private static void noteObservation(Context c,String pkg,String reason){
        Set<String> targets=selectedPackages(c);
        lastFreezeObservation.keySet().retainAll(targets);
        if(targets.contains(pkg))lastFreezeObservation.put(pkg,reason);
    }
    private static final class RecoveryTrace {
        final Boolean beforeAuthorized,beforeConnected;
        Boolean afterAuthorized,afterConnected;
        String provider="Checking authorized provider";
        int result;
        RecoveryTrace(Boolean authorized,Boolean connected){beforeAuthorized=authorized;beforeConnected=connected;}
    }
    private static final long THAW_WINDOW=18000;
    private static final long RECHECK=650;
    private AccessibilityKeepAlive(){}
    static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("accessibility_keep_alive",0);}
    static boolean enabled(Context c){return prefs(c).getBoolean(MASTER,false);}
    static final class Choice {
        final String component,label,packageLabel,signer; final boolean frozen,usable,verified;
        Choice(String component,String label,String packageLabel,String signer,boolean frozen,boolean usable,boolean verified){
            this.component=component;this.label=label;this.packageLabel=packageLabel;this.signer=signer;this.frozen=frozen;this.usable=usable;this.verified=verified;
        }
    }
    static final class Selection {
        final String signer; final boolean armed;
        Selection(String s,boolean a){signer=s;armed=a;}
    }
    static LinkedHashMap<String,Selection> selected(Context c){
        LinkedHashMap<String,Selection> out=new LinkedHashMap<>();
        for(Map.Entry<String,?> item:prefs(c).getAll().entrySet()){
            if(out.size()>=AccessibilityKeepAlivePolicy.MAX_SERVICES)break;
            if(!item.getKey().startsWith(PREFIX)||!(item.getValue() instanceof String))continue;
            String key=AccessibilityKeepAlivePolicy.component(item.getKey().substring(PREFIX.length()));
            String[] val=((String)item.getValue()).split("\\|",-1);
            if(key!=null&&val.length==2&&val[0].matches("[0-9a-f]{64}")&&("0".equals(val[1])||"1".equals(val[1])))
                out.put(key,new Selection(val[0],"1".equals(val[1])));
        }
        return out;
    }
    private static boolean hasArmed(Context c){
        for(Selection s:selected(c).values())if(s.armed)return true;
        return false;
    }
    static String signer(Context c,String pkg){
        try{return AccessibilityIdentity.signer(c.getPackageManager().getPackageInfo(pkg,PackageManager.GET_SIGNING_CERTIFICATES|PackageManager.MATCH_DISABLED_COMPONENTS));}
        catch(Exception missing){return null;}
    }
    private static final int QUERY=PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS|PackageManager.MATCH_DIRECT_BOOT_AWARE|PackageManager.MATCH_DIRECT_BOOT_UNAWARE;
    static boolean eligible(String pkg,Context c){return pkg!=null&&!c.getPackageName().equals(pkg)&&!"android".equals(pkg)&&!EnableCommand.providerProtected(pkg);}
    private static String serviceKey(ServiceInfo si){
        if(si==null||si.applicationInfo==null||si.applicationInfo.uid/100000!=android.os.Process.myUid()/100000
                ||!Manifest.permission.BIND_ACCESSIBILITY_SERVICE.equals(si.permission))return null;
        return AccessibilityKeepAlivePolicy.component(new ComponentName(si.packageName,si.name).flattenToString());
    }
    private static void addService(Map<String,ServiceInfo> out,ServiceInfo si){
        String id=serviceKey(si);if(id!=null)out.putIfAbsent(id,si);
    }
    private static void queryDeclarations(PackageManager pm,String pkg,Map<String,ServiceInfo> out){
        try{
            Intent request=new Intent(AccessibilityService.SERVICE_INTERFACE);
            if(pkg!=null)request.setPackage(pkg);
            for(ResolveInfo ri:pm.queryIntentServices(request,QUERY))if(ri!=null)addService(out,ri.serviceInfo);
        }catch(RuntimeException ignored){}
    }
    private static void recognized(Context c,Map<String,ServiceInfo> out){
        AccessibilityManager m;
        try{m=c.getSystemService(AccessibilityManager.class);}catch(RuntimeException denied){return;}
        if(m==null)return;
        // Android's own currently installed and enabled services are independent
        // authority, including services whose manifest is not publicly exported.
        // Only same-user ServiceInfo carrying the required binding permission
        // enters the catalog; raw secure-setting strings are not declarations.
        try{for(AccessibilityServiceInfo info:m.getInstalledAccessibilityServiceList())
            if(info!=null&&info.getResolveInfo()!=null)addService(out,info.getResolveInfo().serviceInfo);
        }catch(RuntimeException ignored){}
        try{for(AccessibilityServiceInfo info:m.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK))
            if(info!=null&&info.getResolveInfo()!=null)addService(out,info.getResolveInfo().serviceInfo);
        }catch(RuntimeException ignored){}
    }
    static boolean declared(Context c,String component){
        try{
            String id=AccessibilityKeepAlivePolicy.component(component);
            if(id==null)return false;
            ComponentName name=ComponentName.unflattenFromString(id);
            if(name==null||!eligible(name.getPackageName(),c))return false;
            PackageManager pm=c.getPackageManager();
            // If a direct exact declaration is available it must agree with
            // Android's current permission and user; stale manager rows do not
            // overrule a different current ServiceInfo.
            try{ServiceInfo live=pm.getServiceInfo(name,QUERY);
                if(!id.equals(serviceKey(live)))return false;
            }catch(PackageManager.NameNotFoundException unavailable){}
            Map<String,ServiceInfo> known=new LinkedHashMap<>();
            // Query the exact package rather than treating the mere existence
            // of a permission-protected service as an accessibility declaration.
            queryDeclarations(pm,name.getPackageName(),known);
            if(!known.containsKey(id))recognized(c,known);
            return known.containsKey(id);
        }catch(RuntimeException missing){return false;}
    }
    private static String appLabel(PackageManager pm,ApplicationInfo info,String pkg){
        try{CharSequence label=info==null?null:info.loadLabel(pm);return label==null?pkg:label.toString();}
        catch(RuntimeException unavailable){return pkg;}
    }
    private static String serviceLabel(PackageManager pm,ServiceInfo si){
        try{CharSequence label=si.loadLabel(pm);if(label!=null)return label.toString();}
        catch(RuntimeException unavailable){}
        return si.name.substring(si.name.lastIndexOf('.')+1);
    }
    static List<Choice> catalogue(Context c){
        ArrayList<Choice> out=new ArrayList<>();
        PackageManager pm=c.getPackageManager();
        Map<String,String> signatures=new HashMap<>();
        Map<String,Boolean> frozen=new HashMap<>();
        Map<String,ServiceInfo> services=new LinkedHashMap<>();
        queryDeclarations(pm,null,services);
        recognized(c,services);
        Snapshot now=snapshot(c);
        if(now!=null){
            Set<String> requested=new HashSet<>();
            for(String id:now.names.keySet())if(!services.containsKey(id)){
                String pkg=AccessibilityKeepAlivePolicy.pkg(id);
                if(requested.add(pkg))queryDeclarations(pm,pkg,services);
            }
        }
        for(Map.Entry<String,ServiceInfo> item:services.entrySet())try{
            ServiceInfo si=item.getValue();String pkg=si.packageName;
            if(!signatures.containsKey(pkg))signatures.put(pkg,signer(c,pkg));
            if(!frozen.containsKey(pkg))frozen.put(pkg,SearchAction.frozen(c,pkg));
            String signature=signatures.get(pkg);
            out.add(new Choice(item.getKey(),serviceLabel(pm,si),appLabel(pm,si.applicationInfo,pkg),signature,
                    frozen.get(pkg),eligible(pkg,c)&&signature!=null,true));
        }catch(RuntimeException ignored){}
        // Show an otherwise unmatched Android authorization only as a diagnostic
        // for an installed same-user package. It is never selectable/restorable.
        if(now!=null)for(String id:now.names.keySet())if(!services.containsKey(id))try{
            String pkg=AccessibilityKeepAlivePolicy.pkg(id);
            ApplicationInfo info=pm.getApplicationInfo(pkg,QUERY);
            if(info.uid/100000!=android.os.Process.myUid()/100000)continue;
            ComponentName component=ComponentName.unflattenFromString(id);
            String name=component.getClassName();name=name.substring(name.lastIndexOf('.')+1);
            out.add(new Choice(id,name,appLabel(pm,info,pkg),null,SearchAction.frozen(c,pkg),false,false));
        }catch(Exception unavailable){}
        out.sort(Comparator.comparing((Choice x)->x.packageLabel.toLowerCase(Locale.ROOT))
                .thenComparing(x->AccessibilityKeepAlivePolicy.pkg(x.component))
                .thenComparing(x->x.label.toLowerCase(Locale.ROOT)).thenComparing(x->x.component));
        return out;
    }
    static final class Snapshot {
        final String raw;final boolean global;final Map<String,String> names;
        Snapshot(String raw,boolean global,Map<String,String> names){this.raw=raw;this.global=global;this.names=names;}
    }
    static Snapshot snapshot(Context c){
        try{
            String raw=Settings.Secure.getString(c.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if(raw==null)raw="";
            Map<String,String> names=AccessibilityKeepAlivePolicy.parse(raw);
            int global=Settings.Secure.getInt(c.getContentResolver(),Settings.Secure.ACCESSIBILITY_ENABLED,-1);
            return names==null||global<0?null:new Snapshot(raw,global==1,names);
        }catch(RuntimeException unavailable){return null;}
    }
    static Set<String> bound(Context c){
        Set<String> current=boundSnapshot(c);return current==null?Collections.emptySet():current;
    }
    static Set<String> boundSnapshot(Context c){
        try{
            AccessibilityManager m=c.getSystemService(AccessibilityManager.class);
            if(m==null)return null;
            List<AccessibilityServiceInfo> services=m.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
            if(services==null)return null;
            Set<String> out=new HashSet<>();
            for(AccessibilityServiceInfo info:services){
                String key=info==null||info.getResolveInfo()==null?null:serviceKey(info.getResolveInfo().serviceInfo);
                if(key!=null)out.add(key);
            }
            return out;
        }catch(RuntimeException unavailable){return null;}
    }
    static void master(Context c,boolean on){
        synchronized(LOCK){
            generation++;freezing.clear();proofs.clear();retained.clear();scopedPending.clear();transientStatus.clear();lastRecovery.clear();lastRestart.clear();pendingRestart.clear();restartTransactions.clear();lastManualFreeze.clear();lastAutoFreeze.clear();lastFreezeObservation.clear();
            prefs(c).edit().putBoolean(MASTER,on).commit();
        }
        start(c);if(on)schedule(c);
    }
    /** User explicitly chooses a declared service. An absent authorization stays watch-only. */
    static boolean select(Context c,Choice choice,boolean add){
        if(choice==null||!choice.usable)return false;
        synchronized(LOCK){
            generation++;proofs.remove(AccessibilityKeepAlivePolicy.pkg(choice.component));freezing.remove(AccessibilityKeepAlivePolicy.pkg(choice.component));retained.remove(AccessibilityKeepAlivePolicy.pkg(choice.component));
            transientStatus.remove(choice.component);lastRecovery.remove(choice.component);
            if(!add){prefs(c).edit().remove(PREFIX+choice.component).remove(RESTART+choice.component).commit();lastRestart.remove(choice.component);}
            else{
                String pkg=AccessibilityKeepAlivePolicy.pkg(choice.component);
                String fresh=signer(c,pkg);
                if(fresh==null||!fresh.equals(choice.signer)||!declared(c,choice.component)
                        ||!selected(c).containsKey(choice.component)&&selected(c).size()>=AccessibilityKeepAlivePolicy.MAX_SERVICES)return false;
                Snapshot now=snapshot(c);
                boolean arm=now!=null&&now.global&&now.names.containsKey(choice.component)&&!SearchAction.frozen(c,pkg);
                prefs(c).edit().putString(PREFIX+choice.component,fresh+"|"+(arm?"1":"0")).commit();
            }
        }
        start(c);schedule(c);return true;
    }
    static void forget(Context c,String id){
        String key=AccessibilityKeepAlivePolicy.component(id);if(key==null)return;
        synchronized(LOCK){generation++;proofs.remove(AccessibilityKeepAlivePolicy.pkg(key));freezing.remove(AccessibilityKeepAlivePolicy.pkg(key));retained.remove(AccessibilityKeepAlivePolicy.pkg(key));transientStatus.remove(key);lastRecovery.remove(key);prefs(c).edit().remove(PREFIX+key).remove(RESTART+key).commit();lastRestart.remove(key);}
        start(c);
    }
    static boolean restartOptIn(Context c,String id){
        Selection s=selected(c).get(id);
        return s!=null&&Objects.equals(s.signer,prefs(c).getString(RESTART+id,null));
    }
    static boolean setRestartOptIn(Context c,Choice choice,boolean on){
        synchronized(LOCK){
            if(choice==null)return false;
            Selection s=selected(c).get(choice.component);
            if(on&&(s==null||!s.armed||!Objects.equals(s.signer,choice.signer)))return false;
            generation++;
            android.content.SharedPreferences.Editor ed=prefs(c).edit();
            if(on)ed.putString(RESTART+choice.component,s.signer);else ed.remove(RESTART+choice.component);
            return ed.commit();
        }
    }
    static boolean resume(Context c,Choice choice){return resumeFailure(c,choice)==null;}
    // Explicit user action. Report actual native/identity failure, never claim
    // Resume succeeded merely because the selected checkbox still exists.
    static String resumeFailure(Context c,Choice choice){
        if(choice==null||!choice.usable)return "This service declaration is not currently verified.";
        synchronized(LOCK){
            Selection prior=selected(c).get(choice.component);
            if(prior==null)return "Select this exact service first.";
            String pkg=AccessibilityKeepAlivePolicy.pkg(choice.component);
            if(SearchAction.frozen(c,pkg))return "This app is frozen. Enable it normally before authorizing or resuming.";
            String fresh=signer(c,pkg);
            if(fresh==null)return "Android cannot verify the app's signing identity. Refresh services and try again.";
            if(!fresh.equals(prior.signer)||!fresh.equals(choice.signer))
                return "Signing identity changed. Forget the old selection and review the exact service again.";
            if(!declared(c,choice.component))return "Android no longer verifies this exact service declaration. Refresh services.";
            Snapshot now=snapshot(c);
            if(now==null)return "Android accessibility state unavailable. Refresh and try again.";
            if(!now.global||!now.names.containsKey(choice.component))
                return "Android has not authorized this service. Turn it on in Android Accessibility, return, and tap Resume.";
            if(!prefs(c).edit().putString(PREFIX+choice.component,fresh+"|1").commit())
                return "Could not save the arm state. Try Resume again.";
            generation++;proofs.remove(pkg);freezing.remove(pkg);retained.remove(pkg);
            transientStatus.remove(choice.component);lastRecovery.remove(choice.component);
            noteObservation(c,pkg,"Explicit Resume confirmed current prior Android authorization; ready for next freeze.");
        }
        start(c);schedule(c);return null;
    }
    static String status(Context c,Choice choice,Snapshot now,Set<String> bound){
        Selection s=selected(c).get(choice.component);
        if(!choice.verified)return "Android authorization entry · Service declaration not verified; check Android Accessibility settings";
        if(!choice.usable)return "Managed by Android or EdgeSwitch, or signing identity unavailable";
        if(s==null)return now!=null&&now.names.containsKey(choice.component)?"Authorized by Android · Not selected":"Not authorized · Not selected";
        if(!Objects.equals(s.signer,choice.signer))return "Signing identity changed · Select again only after checking";
        String detail,restart;
        synchronized(LOCK){detail=transientStatus.get(choice.component);restart=lastRestart.get(choice.component);}
        if(now==null)return "Android accessibility state unavailable · No automatic enable";
        if(!now.global){
            synchronized(LOCK){Proof verified=proofs.get(AccessibilityKeepAlivePolicy.pkg(choice.component));
                if(verified!=null&&!verified.global&&verified.missing.contains(choice.component)&&verified.expected.equals(now.raw))
                    return "Previous sole authorization revoked by EdgeSwitch after verified freeze · Eligible only for verified thaw";
            }
            return "Android Accessibility is off · No automatic enable";
        }
        if(choice.frozen){
            if(now.names.containsKey(choice.component))return "Frozen · Android authorization retained; no service start";
            return detail!=null?detail:"Frozen · No verified authorization-loss proof; no service start";
        }
        if(now.names.containsKey(choice.component)){
            if(!s.armed)return "Authorized by Android · NOT ARMED in EdgeSwitch · Tap Resume below, then Allow";
            if(bound==null)return "Authorized · Android connection status unavailable (no permission rewrite)";
            return bound.contains(choice.component)?"Authorized · Android reports connected":
                    "Authorized · Android has not connected the service"+(restart==null?"": " · "+restart);
        }
        if(!s.armed)return "Selected but NOT ARMED · Authorize this service in Android Accessibility, return, and tap Resume";
        return detail!=null?detail:PAUSED+" · No verified recovery proof";
    }
    /** Only selected service identities and local recovery state. Never copy
     * the complete Android authorization list, private screen text or credentials. */
    static String diagnostics(Context c){
        Snapshot now=snapshot(c);Set<String> live=boundSnapshot(c);
        String version="unknown";
        try{version=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception ignored){}
        StringBuilder text=new StringBuilder("EdgeSwitch ").append(version).append(" Accessibility Keep Alive diagnostics\n")
                .append("Android ").append(Build.VERSION.RELEASE).append(" / API ").append(Build.VERSION.SDK_INT).append("\n")
                .append("Master: ").append(enabled(c)).append(" · Android global: ").append(now==null?"unavailable":now.global).append("\n")
                .append("Configured freezer provider: ").append(AutoFreeze.provider(c))
                .append(" · Shizuku ready/authorized: ").append(ShizukuEnable.available()).append('/').append(ShizukuEnable.allowed())
                .append(" · root fallback setting: ").append(AutoFreeze.rootFallback(c)).append("\n")
                .append("Keep Alive never excludes a selected app from freezing. Existing independent freezer rules remain in effect.\n")
                .append("Independent Auto Freeze exceptions: foreground/live recents ")
                .append(AutoFreeze.prefs(c).getBoolean(AutoFreeze.KEEP_FOREGROUND,true))
                .append(" · notifications ").append(AutoFreeze.prefs(c).getBoolean(AutoFreeze.KEEP_NOTIFICATIONS,false))
                .append(" · Bluetooth rules ").append(AutoFreeze.prefs(c).getBoolean(AutoFreeze.KEEP_BLUETOOTH,true)).append("\n");
        Map<String,Selection> active=selected(c);
        synchronized(LOCK){
            text.append("Continuous observation registered: ").append(observerReady).append("\n");
            ArrayList<String> components=new ArrayList<>(active.keySet());Collections.sort(components);
            for(String id:components){
                Selection s=active.get(id);String pkg=AccessibilityKeepAlivePolicy.pkg(id);
                Freeze f=freezing.get(pkg);Proof p=proofs.get(pkg);
                text.append("\n").append(id).append("\n")
                    .append("Selected consent armed: ").append(s.armed)
                    .append(" · App frozen: ").append(SearchAction.frozen(c,pkg))
                    .append(" · Native authorization: ").append(now==null?"unavailable":now.names.containsKey(id))
                    .append(" · Android reports connected: ").append(live==null?"unavailable":live.contains(id)).append("\n")
                    .append("Recovery proof: ").append(restoring.contains(id)?"restoring":p!=null&&p.missing.contains(id)?"verified pending":
                            f!=null&&f.selected.contains(id)?"observing verified freeze":retained.containsKey(pkg)&&retained.get(pkg).ids.contains(id)?"retained authorization witnessed during actual freeze":"not present").append("\n");
                text.append("Auto Freeze selected: ").append(AutoFreeze.scheduled(c).contains(pkg))
                    .append(" · paused: ").append(FreezePause.active(c,pkg))
                    .append(" · Bluetooth protected: ").append(BluetoothRuleReceiver.protects(c,pkg)).append("\n")
                    .append("Last automatic freeze: ").append(lastAutoFreeze.getOrDefault(pkg,"No selected-app decision this process")).append("\n")
                    .append("Last manual freeze: ").append(lastManualFreeze.getOrDefault(pkg,"No selected-app operation this process")).append("\n")
                    .append("Last freeze recovery observation: ").append(lastFreezeObservation.getOrDefault(pkg,"No selected-app observation this process")).append("\n");
                if(!s.armed&&!SearchAction.frozen(c,pkg))
                    text.append("Consent is not armed: authorize this exact service in Android Accessibility, return, and tap Resume.\n");
                if(now!=null&&now.global&&now.names.containsKey(id)&&!SearchAction.frozen(c,pkg)&&live!=null&&!live.contains(id))
                    text.append("Service authorized but not connected; Android controls reconnection. Optional one-time restart requires verified thaw, prior opt-in and another connected service.\n");
                String detail=transientStatus.get(id);if(detail!=null)text.append("Last status: ").append(detail).append("\n");
                text.append("On-demand allowed: ").append(AccessibilityDemand.managed(c,id,s.signer))
                    .append(" · Revoke on actual freeze: ").append(AccessibilityDemand.suspendConfigured(c,id)).append("\n");
                text.append("Scoped on-demand restart: ").append(AccessibilityDemand.reconnectStatus(id)).append("\n");
                text.append("One restart after verified thaw: ").append(restartOptIn(c,id)).append(" · Last restart: ").append(lastRestart.getOrDefault(id,"No attempt this process")).append("\n");
                RecoveryTrace trace=lastRecovery.get(id);
                if(trace!=null){
                    text.append("Last recovery provider: ").append(trace.provider).append(" · Result: ")
                        .append(trace.result==0?"pending":trace.result==AccessibilityRestoreBridge.RESTORED?"authorization restored":failureReason(trace.result)).append("\n");
                    text.append("Before recovery: authorized ").append(trace.beforeAuthorized==null?"unavailable":trace.beforeAuthorized).append(", connected ").append(trace.beforeConnected==null?"unavailable":trace.beforeConnected).append("\n");
                    text.append("After / latest Android observation: authorized ").append(trace.afterAuthorized==null?"unavailable":trace.afterAuthorized)
                        .append(", connected ").append(trace.afterConnected==null?"unavailable":trace.afterConnected).append("\n");
                }
            }
        }
        text.append("\nNo private screen content, credentials or unrelated service authorizations are included.");
        return text.toString();
    }
    static void start(Context c){
        Context context=c.getApplicationContext();
        MAIN.post(()->startOnMain(context));
    }
    private static void startOnMain(Context context){
            boolean active=enabled(context)&&hasArmed(context);
            if(!active){stopObserver();return;}
            if(observerReady&&observer!=null)return;
            if(observer!=null)stopObserver();
            app=context;
            observer=new ContentObserver(MAIN){@Override public void onChange(boolean self){schedule(context);}};
            try{
                context.getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),false,observer);
                context.getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_ENABLED),false,observer);
                packages=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
                    if(i!=null&&i.getData()!=null){
                        String pkg=i.getData().getSchemeSpecificPart();
                        if(Intent.ACTION_PACKAGE_REMOVED.equals(i.getAction())&&!i.getBooleanExtra(Intent.EXTRA_REPLACING,false))removed(c,pkg);
                        packageChanged(c,pkg);
                    }
                }};
                IntentFilter pf=new IntentFilter();for(String action:new String[]{Intent.ACTION_PACKAGE_CHANGED,Intent.ACTION_PACKAGE_ADDED,Intent.ACTION_PACKAGE_REPLACED,Intent.ACTION_PACKAGE_REMOVED})pf.addAction(action);
                pf.addDataScheme("package");
                if(Build.VERSION.SDK_INT>=33)context.registerReceiver(packages,pf,Context.RECEIVER_NOT_EXPORTED);else context.registerReceiver(packages,pf);
                manager=context.getSystemService(AccessibilityManager.class);
                if(manager!=null){
                    stateListener=on->schedule(context);manager.addAccessibilityStateChangeListener(stateListener);
                    if(Build.VERSION.SDK_INT>=33)servicesListener=Api33.listen(manager,context);
                }
                observerReady=true; // published only after every native observation registration succeeded
                schedule(context);
            }catch(RuntimeException unavailable){stopObserver();synchronized(LOCK){proofs.clear();freezing.clear();retained.clear();}}
    }
    /** A cold quick-freezer/receiver may run before MainActivity or the
     * sidebar starts. Register the same optional observer before capturing
     * this new actual freeze's current native authorization; never infer a
     * prior freeze or authorize a missing service from preferences. */
    private static boolean prepareObserverForFreeze(Context c,String pkg){
        if(observerReady)return true;
        if(!enabled(c)||selected(c).entrySet().stream().noneMatch(e->e.getValue().armed&&pkg.equals(AccessibilityKeepAlivePolicy.pkg(e.getKey()))))return false;
        Context ctx=c.getApplicationContext();
        if(Looper.myLooper()==MAIN.getLooper()){startOnMain(ctx);return observerReady;}
        java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(1);
        MAIN.post(()->{try{startOnMain(ctx);}finally{ready.countDown();}});
        try{return ready.await(1500,java.util.concurrent.TimeUnit.MILLISECONDS)&&observerReady;}
        catch(InterruptedException interrupted){Thread.currentThread().interrupt();return false;}
    }
    private static void stopObserver(){
        observerReady=false;
        synchronized(LOCK){retained.clear();}
        if(app!=null&&observer!=null)try{app.getContentResolver().unregisterContentObserver(observer);}catch(RuntimeException ignored){}
        if(app!=null&&packages!=null)try{app.unregisterReceiver(packages);}catch(RuntimeException ignored){}
        if(manager!=null&&stateListener!=null)try{manager.removeAccessibilityStateChangeListener(stateListener);}catch(RuntimeException ignored){}
        if(Build.VERSION.SDK_INT>=33&&manager!=null&&servicesListener!=null)try{Api33.remove(manager,servicesListener);}catch(RuntimeException ignored){}
        observer=null;packages=null;manager=null;stateListener=null;servicesListener=null;app=null;
    }
    private static final class Api33{
        static Object listen(AccessibilityManager manager,Context c){
            AccessibilityManager.AccessibilityServicesStateChangeListener l=m->schedule(c);
            manager.addAccessibilityServicesStateChangeListener(c.getMainExecutor(),l);return l;
        }
        static void remove(AccessibilityManager manager,Object listener){manager.removeAccessibilityServicesStateChangeListener((AccessibilityManager.AccessibilityServicesStateChangeListener)listener);}
    }
    private static void removed(Context c,String pkg){
        if(!enabled(c)||pkg==null)return;
        synchronized(LOCK){
            freezing.remove(pkg);proofs.remove(pkg);retained.remove(pkg);pendingRestart.remove(pkg);scopedPending.entrySet().removeIf(e->pkg.equals(e.getValue().freeze.pkg));
            for(Map.Entry<String,Selection> e:selected(c).entrySet())if(pkg.equals(AccessibilityKeepAlivePolicy.pkg(e.getKey()))){
                lastRecovery.remove(e.getKey());pause(c,e.getKey(),e.getValue());
            }
        }
    }
    static void packageChanged(Context c,String pkg){
        if(!enabled(c))return;
        boolean relevant=false;
        for(String key:selected(c).keySet())if(pkg!=null&&pkg.equals(AccessibilityKeepAlivePolicy.pkg(key))){relevant=true;break;}
        if(relevant){synchronized(LOCK){if(SearchAction.frozen(c,pkg))pendingRestart.remove(pkg);}start(c);schedule(c);}
    }
    static void verify(Context c){if(enabled(c)){start(c);schedule(c);}}
    static void schedule(Context c){
        if(!enabled(c)||!hasArmed(c))return;
        Context context=c.getApplicationContext();DIRTY.set(true);
        if(!RUNNING.compareAndSet(false,true))return;
        new Thread(()->{
            try{while(DIRTY.getAndSet(false)){if(!enabled(context))break;verifyNow(context);}}
            finally{
                RUNNING.set(false);
                if(!enabled(context)||!hasArmed(context))start(context);
                else if(DIRTY.get())schedule(context);
            }
        },"EdgeSwitch accessibility verification").start();
    }
    static final class Freeze{
        final String pkg,raw;String lastRaw;final long generation;long deadline;final Set<String> selected,retainedEligible;final String signer;
        boolean verified,observedFrozen,recheckQueued,suspendQueued,soleSuspendInFlight,soleSuspendConfirmed;
        String scopedRaw;boolean scopedGlobal;
        Freeze(String pkg,String raw,long generation,Set<String> selected,String signer,Set<String> retainedEligible){
            this.pkg=pkg;this.raw=raw;this.lastRaw=raw;this.generation=generation;this.selected=selected;this.signer=signer;this.retainedEligible=retainedEligible;
            this.deadline=SystemClock.elapsedRealtime()+FreezeObservationGuard.TRANSACTION_WINDOW;
        }
    }
    static final class Proof{
        final String pkg,expected,signer;final Set<String> missing;final long generation;final Freeze source;final boolean global,retainedAuthorization;
        long thawDeadline;int attempts;boolean recheckQueued;
        Proof(Freeze f,String raw,Set<String> missing,boolean global){this(f,raw,missing,global,false);}
        Proof(Freeze f,String raw,Set<String> ids,boolean global,boolean retainedAuthorization){source=f;pkg=f.pkg;expected=raw;signer=f.signer;generation=f.generation;this.missing=ids;this.global=global;this.retainedAuthorization=retainedAuthorization;}
    }
    private static final class Retained{
        final Freeze source;final Set<String> ids;
        Retained(Freeze source,Set<String> ids){this.source=source;this.ids=new LinkedHashSet<>(ids);}
    }
    private static final class ScopedProof{
        final Freeze freeze;final String id,raw;final boolean global;
        ScopedProof(Freeze f,String id,Snapshot now){freeze=f;this.id=id;raw=now.raw;global=now.global;}
    }
    private static boolean scopedAllowed(Context c,ScopedProof token){
        synchronized(LOCK){
            Snapshot state=snapshot(c);
            return enabled(c)&&observerReady&&generation==token.freeze.generation&&scopedPending.get(token.id)==token
                    &&token.freeze.verified&&token.freeze.observedFrozen&&SystemClock.elapsedRealtime()<token.freeze.deadline&&state!=null&&state.global==token.global&&token.raw.equals(state.raw)
                    &&!state.names.containsKey(token.id)&&AccessibilityDemand.scopeOnly(c,token.id)
                    &&token.freeze.signer.equals(signer(c,token.freeze.pkg));
        }
    }
    private static void queueScopedProof(Context c,Freeze f,Snapshot now,Set<String> ids){
        if(ids.isEmpty()||Objects.equals(f.scopedRaw,now.raw)&&f.scopedGlobal==now.global)return;
        f.scopedRaw=now.raw;f.scopedGlobal=now.global;
        List<ScopedProof> pending=new ArrayList<>();
        for(String id:ids){ScopedProof token=new ScopedProof(f,id,now);scopedPending.put(id,token);pending.add(token);}
        Context ctx=c.getApplicationContext();
        new Thread(()->{
            synchronized(AccessibilityDemand.WRITES){
                for(ScopedProof token:pending){
                    boolean recorded=AccessibilityDemand.recordScopedFreezeStop(ctx,token.id,f.signer,token.raw,token.global,f.deadline,
                            ()->scopedAllowed(ctx,token));
                    synchronized(LOCK){
                        if(scopedPending.get(token.id)!=token)continue;
                        scopedPending.remove(token.id);
                        Selection selected=selected(ctx).get(token.id);
                        if(selected!=null&&generation==f.generation)pause(ctx,token.id,selected,recorded?
                                "Revoked on verified freeze · Await exact scoped rule or Enable now":
                                "Scoped restore proof not verified · Authorize in Android Settings");
                    }
                }
            }
            start(ctx);schedule(ctx);
        },"EdgeSwitch scoped freeze proof handoff").start();
    }
    /** Called only by actual EdgeSwitch freeze operations, before the backend mutates package state. */
    static Freeze beforeFreeze(Context c,String pkg,boolean freeze){
        return FreezeObservationGuard.capture(()->beforeFreezeChecked(c,pkg,freeze),()->observationFailed(c,pkg));
    }
    private static Freeze beforeFreezeChecked(Context c,String pkg,boolean freeze){
        if(!freeze||!enabled(c)||!eligible(pkg,c))return null;
        // Do not wait with LOCK held; registration and failure cleanup run
        // on the main thread. Only a selected, armed target may start it.
        prepareObserverForFreeze(c,pkg);
        synchronized(LOCK){
            Map<String,Selection> active=selected(c);
            if(active.keySet().stream().noneMatch(id->pkg.equals(AccessibilityKeepAlivePolicy.pkg(id))))return null;
            if(SearchAction.frozen(c,pkg)){noteObservation(c,pkg,"Already frozen; no new proof created.");return null;}
            pendingRestart.remove(pkg);retained.remove(pkg); // A new authorized freezer transaction cancels an older rebind.
            // An exact before-state and continuously registered observer are
            // mandatory. A previously selected checkbox is not authorization.
            if(!observerReady){noteObservation(c,pkg,"Observer not registered before freeze; no proof.");return null;}
            Snapshot now=snapshot(c);
            if(now==null||!now.global){noteObservation(c,pkg,"Android accessibility state unavailable/off before freeze; no proof.");return null;}
            if(active.entrySet().stream().noneMatch(e->pkg.equals(AccessibilityKeepAlivePolicy.pkg(e.getKey()))
                    &&e.getValue().armed&&now.names.containsKey(e.getKey()))){
                noteObservation(c,pkg,"No armed, natively authorized selected service before freeze; authorize and Resume.");return null;
            }
            Set<String> approved=new LinkedHashSet<>();String signer=signer(c,pkg);
            if(signer==null){noteObservation(c,pkg,"Signing identity unavailable before freeze; no proof.");return null;}
            for(Map.Entry<String,Selection> e:active.entrySet()){
                String id=e.getKey();Selection s=e.getValue();
                if(pkg.equals(AccessibilityKeepAlivePolicy.pkg(id))&&s.armed&&signer.equals(s.signer)
                        &&now.names.containsKey(id)&&declared(c,id))approved.add(id);
            }
            if(approved.isEmpty()){noteObservation(c,pkg,"Selected service declaration/identity not verified before freeze; no proof.");return null;}
            Set<String> restartCandidates=new LinkedHashSet<>();
            Set<String> connected=boundSnapshot(c);
            if(connected!=null)for(String id:approved)if(connected.contains(id)&&restartOptIn(c,id)
                    &&!AccessibilityDemand.suspendConfigured(c,id)&&!AccessibilityDemand.scopeOnly(c,id))restartCandidates.add(id);
            Freeze token=new Freeze(pkg,now.raw,generation,approved,signer,restartCandidates);freezing.put(pkg,token);
            noteObservation(c,pkg,"Prior authorization captured for "+approved.size()+" exact selected service(s); waiting for verified package freeze.");
            return token;
        }
    }
    private static void queueFreezeCheck(Context c,Freeze token){
        if(token.recheckQueued||SystemClock.elapsedRealtime()>=token.deadline)return;
        token.recheckQueued=true;
        Context context=c.getApplicationContext();
        MAIN.postDelayed(()->{
            synchronized(LOCK){
                token.recheckQueued=false;
                if(!enabled(context)||freezing.get(token.pkg)!=token||token.generation!=generation)return;
            }
            schedule(context);
        },RECHECK);
    }
    private static void queueProofCheck(Context c,Proof proof){
        if(proof.recheckQueued||SystemClock.elapsedRealtime()>=proof.thawDeadline)return;
        proof.recheckQueued=true;
        Context context=c.getApplicationContext();
        MAIN.postDelayed(()->{
            synchronized(LOCK){
                proof.recheckQueued=false;
                if(!enabled(context)||proofs.get(proof.pkg)!=proof||proof.generation!=generation)return;
            }
            schedule(context);
        },RECHECK);
    }
    /** The freeze observer remains alive until the bounded post-confirmation
     * window ends or the package thaws. Android may remove several services
     * on separate Settings notifications. Update only while truly frozen,
     * using monotonic target-only subtraction from the exact original AND
     * latest observed raw list. No collection or expansion after thaw. */
    private static Set<String> observedLoss(Freeze f,Snapshot now){
        if(now==null||f.soleSuspendConfirmed&&(now.global||!now.raw.isEmpty())||!f.soleSuspendConfirmed&&!now.global)return null;
        Set<String> missing=AccessibilityKeepAlivePolicy.accumulatedLoss(f.raw,f.lastRaw,now.raw,f.pkg,f.selected);
        if(missing!=null)f.lastRaw=now.raw;
        return missing;
    }
    private static void discardOwnProof(Freeze f){
        Proof p=proofs.get(f.pkg);
        if(p!=null&&p.source==f)proofs.remove(f.pkg);
    }
    private static void collectFrozenLoss(Context c,Freeze f,Snapshot now,Set<String> missing){
        if(!f.verified||!f.observedFrozen)return;
        // Native authorization can stay present while Android stops a disabled app.
        // Record a restart-only witness after the genuinely observed freeze; no permission write while frozen.
        if(missing.isEmpty()&&now.global&&AccessibilityKeepAlivePolicy.unchangedRetained(f.raw,now.raw,f.pkg,f.retainedEligible)){
            Retained prior=retained.get(f.pkg);
            if(prior==null||prior.source!=f){retained.put(f.pkg,new Retained(f,f.retainedEligible));
                noteObservation(c,f.pkg,"Verified frozen app retained exact authorization; eligible one-time reconnect after actual thaw.");}
            return;
        }
        Retained priorRetained=retained.get(f.pkg);if(priorRetained!=null&&priorRetained.source==f)retained.remove(f.pkg);
        if(missing.isEmpty())return;
        // A service with explicit scoped-only recovery must remain absent
        // during unrelated app launches. Transfer only the exact observed
        // freeze loss to the on-demand observer; keep ordinary services in
        // the existing proof independently.
        Set<String> deferred=new LinkedHashSet<>();
        for(String id:missing)if(AccessibilityDemand.scopeOnly(c,id))deferred.add(id);
        if(!deferred.isEmpty()){
            queueScopedProof(c,f,now,deferred);
            missing=new LinkedHashSet<>(missing);missing.removeAll(deferred);
            if(missing.isEmpty()){discardOwnProof(f);return;}
        }
        Proof prior=proofs.get(f.pkg);
        if(prior!=null&&prior.source==f&&prior.expected.equals(now.raw)&&prior.global==now.global&&prior.missing.equals(missing))return;
        // This is one continuously observed, verified package freeze. Never
        // carry an earlier thawing transaction into a new freeze.
        proofs.put(f.pkg,new Proof(f,now.raw,missing,now.global));
        noteObservation(c,f.pkg,"Verified package freeze and target-only prior authorization loss recorded: "+missing.size()+" of "+f.selected.size()+" selected prior service(s).");
        for(String id:missing)transientStatus.put(id,"Frozen · Verified authorization loss recorded");
    }
    private static void queueSuspend(Context c,Freeze f){
        if(f.suspendQueued||!f.verified||!f.observedFrozen)return;
        if(f.selected.stream().noneMatch(id->AccessibilityDemand.suspendOnFreeze(c,id)))return;
        f.suspendQueued=true;
        Context ctx=c.getApplicationContext();
        new Thread(()->{
            synchronized(AccessibilityDemand.WRITES){
                Snapshot before;Set<String> chosen=new LinkedHashSet<>();
                synchronized(LOCK){
                    before=snapshot(ctx);
                    if(!suspendAllowed(ctx,f,before))return;
                    for(String id:f.selected)if(before.names.containsKey(id)&&AccessibilityDemand.suspendOnFreeze(ctx,id))chosen.add(id);
                    if(chosen.isEmpty())return; // Android already revoked them.
                    // Only the exact sole prior authorization can yield a
                    // global-off recovery proof, and only after our own
                    // successful frozen-service stop, never a native global-off.
                    f.soleSuspendInFlight=before.names.size()==1&&chosen.size()==1;
                }
                int result=AccessibilityRestoreBridge.OUTCOME_UNVERIFIED;
                try{
                    result=AccessibilityDemand.change(ctx,f.pkg,f.signer,chosen.toArray(new String[0]),AccessibilityRestoreBridge.FROZEN_DISABLE,before,()->{
                        synchronized(LOCK){
                            Snapshot live=snapshot(ctx);
                            return suspendAllowed(ctx,f,live)&&before.raw.equals(live.raw)
                                    &&chosen.stream().allMatch(id->AccessibilityDemand.suspendOnFreeze(ctx,id));
                        }
                    });
                    if(result==AccessibilityRestoreBridge.RESTORED&&f.soleSuspendInFlight)Thread.sleep(400);
                }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
                finally{
                    synchronized(LOCK){
                        if(freezing.get(f.pkg)==f&&f.generation==generation){
                            Snapshot after=snapshot(ctx);
                            if(result==AccessibilityRestoreBridge.RESTORED&&f.soleSuspendInFlight
                                    &&after!=null&&!after.global&&after.raw.isEmpty()
                                    &&chosen.stream().allMatch(id->AccessibilityDemand.suspendOnFreeze(ctx,id))){
                                f.soleSuspendConfirmed=true;
                                Set<String> missing=observedLoss(f,after);
                                if(missing!=null&&missing.equals(chosen))collectFrozenLoss(ctx,f,after,missing);
                            }
                            if(result==AccessibilityRestoreBridge.RESTORED)
                                noteObservation(ctx,f.pkg,"Selected exact authorizations removed after confirmed freeze.");
                            else noteObservation(ctx,f.pkg,"Selected freeze revoke not verified (provider result "+result+"); no retry.");
                        }
                        f.soleSuspendInFlight=false;
                    }
                    schedule(ctx);
                }
            }
        },"EdgeSwitch verified freeze accessibility stop").start();
    }
    private static boolean suspendAllowed(Context c,Freeze f,Snapshot live){
        return enabled(c)&&observerReady&&freezing.get(f.pkg)==f&&f.generation==generation
                &&f.verified&&f.observedFrozen&&SystemClock.elapsedRealtime()<f.deadline
                &&live!=null&&live.global&&SearchAction.frozen(c,f.pkg)
                &&AccessibilityKeepAlivePolicy.accumulatedLoss(f.raw,f.lastRaw,live.raw,f.pkg,f.selected)!=null;
    }
    static void afterChange(Context c,String pkg,Freeze token,boolean freeze,boolean backendConfirmed){
        FreezeObservationGuard.complete(()->afterChangeChecked(c,pkg,token,freeze,backendConfirmed),()->observationFailed(c,pkg));
    }
    private static void afterChangeChecked(Context c,String pkg,Freeze token,boolean freeze,boolean backendConfirmed){
        if(!enabled(c))return;
        if(token!=null)synchronized(LOCK){
            if(freezing.get(pkg)==token){
                long confirmedUntil=FreezeObservationGuard.confirmedDeadline(token.deadline,SystemClock.elapsedRealtime(),backendConfirmed&&token.generation==generation);
                if(confirmedUntil>=0){
                    // Backend acceptance and actual package-disabled observation
                    // are separate. Slow ROM publication is not rejected at once.
                    token.verified=true;
                    // A slow but bounded actual provider transaction must not
                    // consume the separate post-confirmation observation window.
                    token.deadline=confirmedUntil;
                    noteObservation(c,pkg,"Freeze backend confirmed; observing target-only loss of "+token.selected.size()+" verified prior selected service(s).");
                    // Catch synchronous loss before an immediate legitimate thaw;
                    // asynchronous loss still has a bounded observation window.
                    token.observedFrozen=SearchAction.frozen(c,pkg);
                    Snapshot current=snapshot(c);
                    Set<String> missing=observedLoss(token,current);
                    if(missing==null){freezing.remove(pkg);discardOwnProof(token);noteObservation(c,pkg,"Authorization list changed outside the verified target freeze; proof discarded.");}
                    else{
                        if(token.observedFrozen){collectFrozenLoss(c,token,current,missing);queueSuspend(c,token);}
                        // Keep the observer even after the first selected loss:
                        // a second service may disappear on a later event.
                        queueFreezeCheck(c,token);
                    }
                }else{freezing.remove(pkg);discardOwnProof(token);noteObservation(c,pkg,"Freeze transaction was not confirmed within the valid observation window; no proof.");}
            }
        }
        packageChanged(c,pkg);
    }
    private static void pause(Context c,String component,Selection selection){
        pause(c,component,selection,PAUSED+" · No verified recovery proof");
    }
    private static void pause(Context c,String component,Selection selection,String reason){
        if(selection.armed){
            prefs(c).edit().putString(PREFIX+component,selection.signer+"|0").commit();
            transientStatus.put(component,reason);
        }else if(!transientStatus.containsKey(component))transientStatus.put(component,reason);
    }
    private static boolean selectionMatches(Map<String,Selection> active,Proof p){
        for(String id:p.missing){Selection s=active.get(id);if(s==null||!s.armed||!p.signer.equals(s.signer))return false;}
        return true;
    }
    static void verifyNow(Context c){
        if(!enabled(c))return;
        Proof attempt=null;
        synchronized(LOCK){
            if(!enabled(c))return;
            Map<String,Selection> active=selected(c);Snapshot now=snapshot(c);
            if(now==null){proofs.clear();freezing.clear();retained.clear();scopedPending.clear();restartTransactions.values().forEach(t->t.invalidated=true);return;}
            scopedPending.entrySet().removeIf(e->e.getValue().freeze.generation!=generation
                    ||e.getValue().global!=now.global||!e.getValue().raw.equals(now.raw)||now.names.containsKey(e.getKey()));
            for(RestartTransaction t:restartTransactions.values()){
                if(!now.global)t.invalidated=true;
                else if(t.removed.equals(now.raw))t.sawRemoval=true;
                else if(t.sawRemoval&&!t.reenableDispatched)t.invalidated=true;
                else if(!t.before.equals(now.raw)&&!t.after.equals(now.raw))t.invalidated=true;
            }
            if(!lastRecovery.isEmpty()){
                Set<String> live=boundSnapshot(c);
                for(Map.Entry<String,RecoveryTrace> e:lastRecovery.entrySet()){
                    RecoveryTrace trace=e.getValue();
                    trace.afterAuthorized=now.names.containsKey(e.getKey());
                    trace.afterConnected=live==null?null:live.contains(e.getKey());
                }
            }
            long time=SystemClock.elapsedRealtime();
            for(Iterator<Freeze> it=freezing.values().iterator();it.hasNext();){
                Freeze f=it.next();
                boolean frozen=SearchAction.frozen(c,f.pkg);
                // Preserve only the bounded, exact in-flight sole removal.
                // Its worker must independently confirm the write and the
                // immediate native global transition before a proof exists.
                if(f.generation==generation&&f.soleSuspendInFlight&&!now.global&&now.raw.isEmpty()&&time<f.deadline)continue;
                if(f.generation!=generation||f.soleSuspendConfirmed&&(now.global||!now.raw.isEmpty())||!f.soleSuspendConfirmed&&!now.global){
                    discardOwnProof(f);noteObservation(c,f.pkg,"Consent or global state changed; proof discarded.");it.remove();continue;
                }
                if(f.observedFrozen&&!frozen){
                    // End the collection at the first observed thaw. Existing
                    // exact proof may be restored, but NEVER extend it here.
                    if(proofs.get(f.pkg)==null&&!retained.containsKey(f.pkg))noteObservation(c,f.pkg,"App thawed with no observed selected authorization loss.");
                    it.remove();continue;
                }
                if(time>f.deadline){
                    // Preserve an already collected exact proof, but never
                    // collect any new authorization loss after the deadline.
                    if(proofs.get(f.pkg)==null&&!retained.containsKey(f.pkg))noteObservation(c,f.pkg,f.verified?"Freeze observation ended; no verified target-only authorization loss.":"Freeze backend confirmation expired; no proof.");
                    it.remove();continue;
                }
                Set<String> missing=observedLoss(f,now);
                if(missing==null){discardOwnProof(f);noteObservation(c,f.pkg,"Authorization list changed outside verified target freeze; proof discarded.");it.remove();continue;}
                if(f.verified&&frozen){
                    f.observedFrozen=true;
                    collectFrozenLoss(c,f,now,missing);queueSuspend(c,f);
                }
                if(f.verified)queueFreezeCheck(c,f);
            }
            for(Iterator<Retained> it=retained.values().iterator();it.hasNext();){
                Retained r=it.next();Freeze f=r.source;
                boolean valid=observerReady&&f.verified&&f.observedFrozen&&f.generation==generation
                        &&now.global&&AccessibilityKeepAlivePolicy.unchangedRetained(f.raw,now.raw,f.pkg,r.ids);
                if(valid)for(String id:r.ids){
                    Selection choice=active.get(id);
                    if(choice==null||!choice.armed||!f.signer.equals(choice.signer)||!restartOptIn(c,id)
                            ||AccessibilityDemand.suspendConfigured(c,id)||AccessibilityDemand.scopeOnly(c,id)){valid=false;break;}
                }
                if(!valid){it.remove();continue;}
                if(SearchAction.frozen(c,f.pkg))continue; // Event-driven only; no polling while frozen.
                it.remove();
                String liveSigner=signer(c,f.pkg);
                if(liveSigner!=null&&!f.signer.equals(liveSigner))continue;
                if(freezing.containsKey(f.pkg)||proofs.containsKey(f.pkg)||pendingRestart.containsKey(f.pkg))continue;
                // restartAllowed independently verifies the exact identity and declaration before any privileged Settings write.
                noteObservation(c,f.pkg,"Verified thaw retained prior authorization; checking actual service connection.");
                queueRestart(c,new Proof(f,now.raw,r.ids,true,true),now.raw);
            }
            for(Iterator<Proof> it=proofs.values().iterator();it.hasNext();){
                Proof p=it.next();
                if(now.names.keySet().containsAll(p.missing)){noteObservation(c,p.pkg,"Prior authorization already present; no write needed.");it.remove();for(String id:p.missing)transientStatus.remove(id);continue;}
                if(p.generation!=generation||p.global!=now.global||!p.expected.equals(now.raw)||!selectionMatches(active,p)
                        ||p.missing.stream().anyMatch(id->AccessibilityDemand.scopeOnly(c,id))
                        ||!p.global&&p.missing.stream().anyMatch(id->!AccessibilityDemand.suspendOnFreeze(c,id))){
                    noteObservation(c,p.pkg,"Verified proof no longer matches consent, global state or exact authorization list; no write.");it.remove();continue;
                }
                if(SearchAction.frozen(c,p.pkg)){
                    // A proof is for one observed freeze. If re-frozen after a
                    // thaw attempt, do not carry it across the new lifecycle.
                    if(p.thawDeadline>0)it.remove();
                    continue;
                }
                if(p.thawDeadline==0)p.thawDeadline=time+THAW_WINDOW;
                if(scopedPending.values().stream().anyMatch(token->token.freeze==p.source)){
                    queueProofCheck(c,p);continue;
                }
                String liveSigner=signer(c,p.pkg);
                if(liveSigner!=null&&!p.signer.equals(liveSigner)){
                    it.remove();for(String id:p.missing){Selection s=active.get(id);if(s!=null)pause(c,id,s,"Signing identity changed · No automatic restoration");}continue;
                }
                boolean ready=liveSigner!=null;
                if(ready)for(String id:p.missing)if(!declared(c,id)){ready=false;break;}
                if(time>=p.thawDeadline){
                    it.remove();for(String id:p.missing){Selection s=active.get(id);if(s!=null)pause(c,id,s,"Android service or provider did not become ready after thaw · Resume in Android Settings");}continue;
                }
                if(!ready){
                    for(String id:p.missing)transientStatus.put(id,"App enabled · Waiting for Android to recognize the selected service");
                    queueProofCheck(c,p);continue;
                }
                if(attempt==null){
                    it.remove();attempt=p;restoring.addAll(p.missing);if(!p.global)soleRestoring.addAll(p.missing);
                    for(String id:p.missing)transientStatus.put(id,"App enabled · Checking authorized provider and native accessibility policy");
                }else queueProofCheck(c,p);
            }
            for(Map.Entry<String,Selection> e:active.entrySet()){
                String id=e.getKey();Selection s=e.getValue();
                String pkg=AccessibilityKeepAlivePolicy.pkg(id);
                Freeze inFlight=freezing.get(pkg);Proof p=proofs.get(pkg);
                if(!now.global){
                    boolean exactSole=now.raw.isEmpty()&&(soleRestoring.contains(id)||scopedPending.containsKey(id)
                            ||inFlight!=null&&inFlight.soleSuspendInFlight&&inFlight.selected.contains(id)
                            ||p!=null&&!p.global&&p.missing.contains(id));
                    if(exactSole)continue;
                    pause(c,id,s,"Android Accessibility is off · No automatic restoration");continue;
                }
                if(now.names.containsKey(id)){
                    if(!SearchAction.frozen(c,pkg)){
                        String live=signer(c,pkg);
                        if(live!=null&&!s.signer.equals(live)){
                            pause(c,id,s,"Signing identity changed · Select again only after checking");continue;
                        }
                    }
                    if(s.armed)transientStatus.remove(id);continue;
                }
                // An exact in-flight or proved recovery must not be permanently
                // disarmed by a transient missing package/service declaration.
                // The proof loop and privileged bridge still recheck identity,
                // authorization and policy before any write.
                if(restoring.contains(id)||scopedPending.containsKey(id)||inFlight!=null&&inFlight.selected.contains(id)||p!=null&&p.missing.contains(id))continue;
                if(!SearchAction.frozen(c,pkg)&&(!Objects.equals(s.signer,signer(c,pkg))||!declared(c,id))){
                    pause(c,id,s,"Android service declaration or signing identity unavailable · Resume in Android Settings");continue;}
                pause(c,id,s);
            }
        }
        if(attempt!=null)restore(c,attempt);
    }
    private static boolean proofContinuouslyValid(Context c,Proof p){
        synchronized(LOCK){
            Snapshot now=snapshot(c);
            if(!enabled(c)||generation!=p.generation||now==null||p.global!=now.global||!p.expected.equals(now.raw)
                    ||SearchAction.frozen(c,p.pkg)||SystemClock.elapsedRealtime()>=p.thawDeadline
                    ||!selectionMatches(selected(c),p)||p.missing.stream().anyMatch(id->AccessibilityDemand.scopeOnly(c,id))||!p.global&&p.missing.stream().anyMatch(id->!AccessibilityDemand.suspendOnFreeze(c,id)))return false;
            String currentSigner=signer(c,p.pkg);
            return currentSigner==null||p.signer.equals(currentSigner);
        }
    }
    private static boolean stillAllowed(Context c,Proof p){
        synchronized(LOCK){
            if(!proofContinuouslyValid(c,p)||!p.signer.equals(signer(c,p.pkg)))return false;
            for(String id:p.missing)if(!declared(c,id))return false;
            return true;
        }
    }
    private static String failureReason(int outcome){
        switch(outcome){
            case AccessibilityRestoreBridge.PROVIDER_UNAVAILABLE:return "Authorized engine unavailable before restoration · Resume in Android Settings";
            case AccessibilityRestoreBridge.POLICY_RESTRICTED:return "Android restricted this accessibility service · Check Android Accessibility settings";
            case AccessibilityRestoreBridge.POLICY_UNAVAILABLE:return "Android native restriction policy could not be verified · No authorization changed";
            case AccessibilityRestoreBridge.TARGET_UNAVAILABLE:return "Android service declaration or signing identity not verified after thaw";
            case AccessibilityRestoreBridge.LOCAL_RECHECK_REQUIRED:return "Android service did not become ready before recovery expired · Resume in Android Settings";
            case AccessibilityRestoreBridge.STATE_CHANGED:return "Authorization or selected package changed during recovery · No retry";
            case AccessibilityRestoreBridge.OUTCOME_UNVERIFIED:return "Restoration could not be confirmed · Check Android Accessibility settings";
            default:return PAUSED;
        }
    }
    // User-directed disable must invalidate the selected service's recovery
    // proof BEFORE the exact service entry is removed.
    static boolean pendingForDemand(Context c,String id){
        synchronized(LOCK){
            String pkg=AccessibilityKeepAlivePolicy.pkg(id);
            Proof p=proofs.get(pkg);Freeze f=freezing.get(pkg);Retained r=retained.get(pkg);Proof restart=pendingRestart.get(pkg);
            return enabled(c)&&(restoring.contains(id)||scopedPending.containsKey(id)||(p!=null&&p.missing.contains(id))||(f!=null&&f.selected.contains(id))||(r!=null&&r.ids.contains(id))||(restart!=null&&restart.missing.contains(id)));
        }
    }
    static void pauseForDemand(Context c,String id){
        synchronized(LOCK){
            Selection prior=selected(c).get(id);String pkg=AccessibilityKeepAlivePolicy.pkg(id);
            generation++;proofs.remove(pkg);freezing.remove(pkg);retained.remove(pkg);pendingRestart.remove(pkg);scopedPending.remove(id);
            RestartTransaction restart=restartTransactions.get(id);if(restart!=null)restart.invalidated=true;
            if(prior!=null)pause(c,id,prior,"Paused by an explicit EdgeSwitch accessibility action");
        }
        start(c);
    }
    static void rearmAfterDemand(Context c,String id,String signer){
        synchronized(LOCK){
            Selection prior=selected(c).get(id);Snapshot now=snapshot(c);
            if(prior!=null&&signer.equals(prior.signer)&&now!=null&&now.names.containsKey(id)&&now.global){
                prefs(c).edit().putString(PREFIX+id,signer+"|1").commit();
                transientStatus.remove(id);
            }
        }
        start(c);schedule(c);
    }
    private static boolean rootAlreadyOptedIn(Context c){
        return AutoFreeze.prefs(c).getBoolean(AutoFreeze.ROOT_FALLBACK,false)
                ||Ui.prefs(c).getBoolean(AppLaunch.ROOT_OPT_IN,false);
    }
    private static String shizukuProvider(){
        String name=EmbeddedShizukuProvider.isEmbedded()?"Built-in Shizuku":"External Shizuku";
        try{return name+(rikka.shizuku.Shizuku.getUid()==0?" (root mode)":" (ADB mode)");}
        catch(RuntimeException unavailable){return name;}
    }
    private static void recordProvider(Proof p,String provider){
        synchronized(LOCK){if(p.generation!=generation)return;for(String id:p.missing){
            RecoveryTrace trace=lastRecovery.get(id);if(trace!=null)trace.provider=provider;
        }}
    }
    private static boolean restartAllowed(Context c,Proof p,String id,String expected,boolean removal){
        synchronized(LOCK){
            Selection s=selected(c).get(id);Snapshot now=snapshot(c);
            if(!enabled(c)||!observerReady||p.generation!=generation||pendingRestart.get(p.pkg)!=p||s==null||!s.armed||!s.signer.equals(p.signer)
                    ||!restartOptIn(c,id)||now==null||!now.global||!expected.equals(now.raw)
                    ||SearchAction.frozen(c,p.pkg)||!p.signer.equals(signer(c,p.pkg))||!declared(c,id)
                    ||freezing.containsKey(p.pkg)||proofs.containsKey(p.pkg)
                    ||p.retainedAuthorization&&(AccessibilityDemand.suspendConfigured(c,id)||AccessibilityDemand.scopeOnly(c,id)))return false;
            RestartTransaction transaction=restartTransactions.get(id);
            if(transaction!=null&&(transaction.proof!=p||transaction.invalidated))return false;
            return !removal||AccessibilityKeepAlivePolicy.restartRemoval(expected,id,boundSnapshot(c))!=null;
        }
    }
    private static void queueRestart(Context c,Proof p,String expected){
        List<String> ids=new ArrayList<>();for(String id:p.missing)if(restartOptIn(c,id))ids.add(id);
        if(ids.isEmpty())return;
        pendingRestart.put(p.pkg,p);
        for(String id:ids)lastRestart.put(id,"Waiting for Android connection after verified thaw");
        Context ctx=c.getApplicationContext();
        long expires=SystemClock.elapsedRealtime()+15000;
        MAIN.postDelayed(()->new Thread(()->{
            synchronized(AccessibilityDemand.WRITES){
                try{
                    String raw=expected;
                    for(String id:ids){
                        if(SystemClock.elapsedRealtime()>=expires)break;
                        String next=restartOnce(ctx,p,id,raw,expires);
                        if(next==null)break;raw=next;
                    }
                }finally{synchronized(LOCK){if(pendingRestart.get(p.pkg)==p)pendingRestart.remove(p.pkg);}}
            }
        },"EdgeSwitch one-time accessibility restart").start(),RESTART_WAIT);
    }
    private static int restartChange(Context c,Proof p,String id,String expected,boolean remove,long expires)throws InterruptedException{
        java.util.function.BooleanSupplier allowed=()->SystemClock.elapsedRealtime()<expires&&restartAllowed(c,p,id,expected,remove);
        if(!allowed.getAsBoolean())return AccessibilityRestoreBridge.STATE_CHANGED;
        java.util.function.BooleanSupplier dispatch=()->{
            synchronized(LOCK){
                if(!allowed.getAsBoolean())return false;
                RestartTransaction tx=restartTransactions.get(id);
                if(tx==null||tx.proof!=p||tx.invalidated)return false;
                if(!remove)tx.reenableDispatched=true;
                return true;
            }
        };
        String[] array={id};int outcome=AccessibilityRestoreBridge.PROVIDER_UNAVAILABLE;
        if(ShizukuEnable.allowed())try(ShizukuRecents session=new ShizukuRecents(c,"accessibility_restart")){
            outcome=session.accessibilityChangeDetailed(p.pkg,expected,p.signer,array,4500L,dispatch,remove);
        }
        if(AccessibilityRecoveryOutcome.rootFallback(outcome,rootAlreadyOptedIn(c))&&dispatch.getAsBoolean())
            outcome=AccessibilityRestoreBridge.rootChangeResult(c,p.pkg,expected,p.signer,array,remove);
        return outcome;
    }
    private static String restartOnce(Context c,Proof p,String id,String expected,long expires){
        String removed;
        synchronized(LOCK){
            if(!restartAllowed(c,p,id,expected,false)){
                if(p.generation==generation)lastRestart.put(id,"Skipped: consent, package or exact authorization state changed; no retry");
                return null;
            }
            Set<String> bound=boundSnapshot(c);
            if(bound!=null&&bound.contains(id)){lastRestart.put(id,"Already connected; no change");return expected;}
            removed=AccessibilityKeepAlivePolicy.restartRemoval(expected,id,bound);
            if(removed==null){lastRestart.put(id,"Skipped: connection unknown or no other authorized connected service; use Android Settings");return expected;}
            if(!restoring.add(id)){lastRestart.put(id,"Skipped: recovery already in progress");return null;}
            restartTransactions.put(id,new RestartTransaction(p,expected,removed,AccessibilityKeepAlivePolicy.append(removed,p.pkg,Collections.singleton(id))));
        }
        int result=AccessibilityRestoreBridge.OUTCOME_UNVERIFIED;
        String revised=AccessibilityKeepAlivePolicy.append(removed,p.pkg,Collections.singleton(id));
        try{
            result=restartChange(c,p,id,expected,true,expires);
            if(result!=AccessibilityRestoreBridge.RESTORED)return null;
            synchronized(LOCK){RestartTransaction tx=restartTransactions.get(id);if(tx!=null)tx.sawRemoval=true;}
            // Wait once for Android to process the native disable. No retry
            // loop, app launch, global write or process-kill operation.
            Thread.sleep(RESTART_SETTLE);
            result=restartChange(c,p,id,removed,false,expires);
            if(result!=AccessibilityRestoreBridge.RESTORED)return null;
            return revised;
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();return null;}
        catch(RuntimeException denied){return null;}
        finally{
            synchronized(LOCK){
                restoring.remove(id);restartTransactions.remove(id);
                if(p.generation==generation){
                    Snapshot now=snapshot(c);Selection chosen=selected(c).get(id);
                    if(result==AccessibilityRestoreBridge.RESTORED&&now!=null&&now.global&&revised.equals(now.raw)){
                        lastRestart.put(id,"One restart completed; waiting for Android connection");
                        MAIN.postDelayed(()->{synchronized(LOCK){if(p.generation==generation){
                            Set<String> actual=boundSnapshot(c);Snapshot after=snapshot(c);
                            lastRestart.put(id,after==null||!after.global||!after.names.containsKey(id)?"Authorization changed; no retry":actual==null?"Connection unavailable; no retry":actual.contains(id)?"Android reports connected after restart":"Still disconnected after one restart; use Android Settings");
                        }}},5000);
                    }else{
                        lastRestart.put(id,"Restart not confirmed; no retry. "+failureReason(result));
                        if(chosen!=null&&(now==null||!now.names.containsKey(id)))pause(c,id,chosen,"Restart interrupted or state changed; authorize and Resume manually");
                    }
                }
            }
            schedule(c);
        }
    }
    private static void restore(Context c,Proof p){
        synchronized(AccessibilityDemand.WRITES){restoreSerialized(c,p);}
    }
    private static void restoreSerialized(Context c,Proof p){
        int outcome=AccessibilityRestoreBridge.LOCAL_RECHECK_REQUIRED;
        try{
            if(!stillAllowed(c,p))return;
            p.attempts++;
            String[] additions=p.missing.toArray(new String[0]);
            Snapshot before=snapshot(c);Set<String> beforeConnected=boundSnapshot(c);
            synchronized(LOCK){if(p.generation==generation)for(String id:p.missing)
                lastRecovery.put(id,new RecoveryTrace(before==null?null:before.names.containsKey(id),
                        beforeConnected==null?null:beforeConnected.contains(id)));}
            // The user's explicit per-service consent and already granted engine
            // authorization permit a narrowly scoped restoration regardless of
            // which freezer backend enabled the package. Prefer built-in (or
            // active external) Shizuku over authorized root, with no new grant.
            outcome=AccessibilityRestoreBridge.PROVIDER_UNAVAILABLE;
            String provider=null;
            if(ShizukuEnable.allowed()){
                provider=shizukuProvider();recordProvider(p,provider);
                try(ShizukuRecents session=new ShizukuRecents(c,"accessibility_restore")){
                    long left=Math.max(1,p.thawDeadline-SystemClock.elapsedRealtime());
                    outcome=p.global?session.restoreAccessibilityDetailed(p.pkg,p.expected,p.signer,additions,
                            Math.min(left,p.attempts==1?6500L:10000L),()->stillAllowed(c,p)):
                            session.demandAccessibility(p.pkg,p.expected,p.signer,additions,AccessibilityRestoreBridge.DEMAND_ENABLE,false,
                                    Math.min(left,4500L),()->stillAllowed(c,p));
                }
            }
            if(AccessibilityRecoveryOutcome.rootFallback(outcome,rootAlreadyOptedIn(c))&&stillAllowed(c,p)){
                // Both outcomes prove no Settings write was attempted. Root
                // independently checks the same native policy and unchanged
                // list. Never fall back for restriction, uncertain mutation,
                // changed state or a deliberately disabled service component.
                recordProvider(p,provider==null?"Explicitly authorized root":provider+" → explicitly authorized root");
                outcome=p.global?AccessibilityRestoreBridge.rootResult(c,p.pkg,p.expected,p.signer,additions):
                        AccessibilityRestoreBridge.rootDemandResult(c,p.pkg,p.expected,p.signer,additions,AccessibilityRestoreBridge.DEMAND_ENABLE,false);
            }else if(provider==null)recordProvider(p,"No already-authorized engine available");
            if(outcome==AccessibilityRestoreBridge.RESTORED&&!p.global){
                // Android, not EdgeSwitch, owns the master indication. Wait
                // only for this explicit sole restoration's native state.
                long until=SystemClock.elapsedRealtime()+1800;
                while(SystemClock.elapsedRealtime()<until){Snapshot live=snapshot(c);if(live==null||live.global)break;Thread.sleep(100);}
            }
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();outcome=AccessibilityRestoreBridge.OUTCOME_UNVERIFIED;}
        catch(RuntimeException ignored){outcome=AccessibilityRestoreBridge.OUTCOME_UNVERIFIED;}
        finally{
            synchronized(LOCK){
                restoring.removeAll(p.missing);soleRestoring.removeAll(p.missing);Snapshot now=snapshot(c);Map<String,Selection> active=selected(c);
                Set<String> connected=boundSnapshot(c);
                if(p.generation==generation)for(String id:p.missing){
                    RecoveryTrace trace=lastRecovery.get(id);
                    if(trace!=null){trace.result=outcome;
                        trace.afterAuthorized=now==null?null:now.names.containsKey(id);
                        trace.afterConnected=connected==null?null:connected.contains(id);}
                }
                if(AccessibilityRecoveryOutcome.localRetry(outcome,p.attempts,proofContinuouslyValid(c,p),
                        p.thawDeadline-SystemClock.elapsedRealtime(),RECHECK)){
                    // No binder invocation occurred. One bounded retry of an
                    // unchanged proof, never after an uncertain privileged write.
                    proofs.put(p.pkg,p);
                    for(String id:p.missing)transientStatus.put(id,outcome==AccessibilityRestoreBridge.PROVIDER_UNAVAILABLE?
                            "App enabled · Waiting for the already-authorized engine":"App enabled · Rechecking Android service registration");
                    queueProofCheck(c,p);
                }else {
                    if(outcome==AccessibilityRestoreBridge.RESTORED&&now!=null&&now.global&&p.generation==generation&&Objects.equals(now.raw,AccessibilityKeepAlivePolicy.append(p.expected,p.pkg,p.missing))){
                        AccessibilityDemand.advanceKnownRestore(c,p.expected,p.global,now);
                        queueRestart(c,p,now.raw);
                    }
                    for(String id:p.missing){
                    Selection s=active.get(id);if(s==null||generation!=p.generation||!enabled(c))continue;
                    if(outcome==AccessibilityRestoreBridge.RESTORED&&now!=null&&now.global&&now.names.containsKey(id))
                        transientStatus.put(id,"Authorization restored after verified thaw · Android controls connection");
                    else if(now==null||!now.global||!now.names.containsKey(id))pause(c,id,s,failureReason(outcome));
                }}
            }
        }
    }
}
