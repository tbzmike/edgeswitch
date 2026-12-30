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
    private static final String MASTER="master",PREFIX="s:";
    private static final Object LOCK=new Object();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final AtomicBoolean RUNNING=new AtomicBoolean(), DIRTY=new AtomicBoolean();
    private static Context app; private static volatile ContentObserver observer; private static BroadcastReceiver packages;
    private static AccessibilityManager manager; private static Object servicesListener;
    private static AccessibilityManager.AccessibilityStateChangeListener stateListener;
    private static long generation;
    private static final String PAUSED="Authorization absent or changed; resume in Android Settings";
    private static final Map<String,Freeze> freezing=new HashMap<>();
    private static final Map<String,Proof> proofs=new HashMap<>();
    private static final Set<String> restoring=new HashSet<>();
    private static final Map<String,String> transientStatus=new HashMap<>();
    private static final long SETTLE=1800;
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
        try{
            AccessibilityManager m=c.getSystemService(AccessibilityManager.class);
            if(m==null)return Collections.emptySet();
            Set<String> out=new HashSet<>();
            for(AccessibilityServiceInfo info:m.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)){
                String key=info==null||info.getResolveInfo()==null?null:serviceKey(info.getResolveInfo().serviceInfo);
                if(key!=null)out.add(key);
            }
            return out;
        }catch(RuntimeException unavailable){return Collections.emptySet();}
    }
    static void master(Context c,boolean on){
        synchronized(LOCK){
            generation++;freezing.clear();proofs.clear();transientStatus.clear();
            prefs(c).edit().putBoolean(MASTER,on).commit();
        }
        start(c);if(on)schedule(c);
    }
    /** User explicitly chooses a declared service. An absent authorization stays watch-only. */
    static boolean select(Context c,Choice choice,boolean add){
        if(choice==null||!choice.usable)return false;
        synchronized(LOCK){
            generation++;proofs.remove(AccessibilityKeepAlivePolicy.pkg(choice.component));freezing.remove(AccessibilityKeepAlivePolicy.pkg(choice.component));
            transientStatus.remove(choice.component);
            if(!add){prefs(c).edit().remove(PREFIX+choice.component).commit();}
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
        synchronized(LOCK){generation++;proofs.remove(AccessibilityKeepAlivePolicy.pkg(key));freezing.remove(AccessibilityKeepAlivePolicy.pkg(key));transientStatus.remove(key);prefs(c).edit().remove(PREFIX+key).commit();}
        start(c);
    }
    static boolean resume(Context c,Choice choice){
        if(choice==null||!choice.usable||!selected(c).containsKey(choice.component))return false;
        Snapshot now=snapshot(c);
        if(now==null||!now.global||!now.names.containsKey(choice.component)||SearchAction.frozen(c,AccessibilityKeepAlivePolicy.pkg(choice.component)))return false;
        return select(c,choice,true);
    }
    static String status(Context c,Choice choice,Snapshot now,Set<String> bound){
        Selection s=selected(c).get(choice.component);
        if(!choice.verified)return "Android authorization entry · Service declaration not verified; check Android Accessibility settings";
        if(!choice.usable)return "Managed by Android or EdgeSwitch, or signing identity unavailable";
        if(s==null)return now!=null&&now.names.containsKey(choice.component)?"Authorized by Android · Not selected":"Not authorized · Not selected";
        if(!Objects.equals(s.signer,choice.signer))return "Signing identity changed · Select again only after checking";
        synchronized(LOCK){String detail=transientStatus.get(choice.component);if(detail!=null)return detail;}
        if(choice.frozen)return "Frozen · No service start";
        if(now==null||!now.global)return "Accessibility off / unavailable · No automatic enable";
        if(!now.names.containsKey(choice.component))return PAUSED;
        if(!s.armed)return "Authorized · Tap Resume to give EdgeSwitch consent";
        return bound.contains(choice.component)?"Authorized · Connected":"Authorized · Waiting for Android to connect";
    }
    static void start(Context c){
        Context context=c.getApplicationContext();
        MAIN.post(()->{
            boolean active=enabled(context)&&!selected(context).isEmpty();
            if(!active){stopObserver();return;}
            if(observer!=null)return;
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
                schedule(context);
            }catch(RuntimeException unavailable){stopObserver();synchronized(LOCK){proofs.clear();freezing.clear();}}
        });
    }
    private static void stopObserver(){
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
            freezing.remove(pkg);proofs.remove(pkg);
            for(Map.Entry<String,Selection> e:selected(c).entrySet())if(pkg.equals(AccessibilityKeepAlivePolicy.pkg(e.getKey())))
                pause(c,e.getKey(),e.getValue());
        }
    }
    static void packageChanged(Context c,String pkg){
        if(!enabled(c))return;
        boolean relevant=false;
        for(String key:selected(c).keySet())if(pkg!=null&&pkg.equals(AccessibilityKeepAlivePolicy.pkg(key))){relevant=true;break;}
        if(relevant){start(c);schedule(c);}
    }
    static void verify(Context c){if(enabled(c)){start(c);schedule(c);}}
    static void schedule(Context c){
        if(!enabled(c)||selected(c).isEmpty())return;
        Context context=c.getApplicationContext();DIRTY.set(true);
        if(!RUNNING.compareAndSet(false,true))return;
        new Thread(()->{
            try{while(DIRTY.getAndSet(false)){if(!enabled(context))break;verifyNow(context);}}
            finally{RUNNING.set(false);if(DIRTY.get()&&enabled(context))schedule(context);}
        },"EdgeSwitch accessibility verification").start();
    }
    static final class Freeze{
        final String pkg,raw;final long generation,deadline;final Set<String> selected;final String signer;
        boolean verified;
        Freeze(String pkg,String raw,long generation,Set<String> selected,String signer){
            this.pkg=pkg;this.raw=raw;this.generation=generation;this.selected=selected;this.signer=signer;
            this.deadline=SystemClock.elapsedRealtime()+4000;
        }
    }
    static final class Proof{
        final String pkg,expected,signer;final Set<String> missing;final long generation;
        Proof(Freeze f,String raw,Set<String> missing){pkg=f.pkg;expected=raw;signer=f.signer;generation=f.generation;this.missing=missing;}
    }
    /** Called only by actual EdgeSwitch freeze operations, before the backend mutates package state. */
    static Freeze beforeFreeze(Context c,String pkg,boolean freeze){
        if(!freeze||!enabled(c)||!eligible(pkg,c)||SearchAction.frozen(c,pkg))return null;
        synchronized(LOCK){
            // No continuously observed state means no automatic recovery proof.
            if(observer==null)return null;
            Snapshot now=snapshot(c);if(now==null||!now.global)return null;
            Set<String> approved=new LinkedHashSet<>();String signer=signer(c,pkg);
            if(signer==null)return null;
            for(Map.Entry<String,Selection> e:selected(c).entrySet()){
                String id=e.getKey();Selection s=e.getValue();
                if(pkg.equals(AccessibilityKeepAlivePolicy.pkg(id))&&s.armed&&signer.equals(s.signer)
                        &&now.names.containsKey(id)&&declared(c,id))approved.add(id);
            }
            if(approved.isEmpty())return null;
            Freeze token=new Freeze(pkg,now.raw,generation,approved,signer);freezing.put(pkg,token);return token;
        }
    }
    static void afterChange(Context c,String pkg,Freeze token,boolean freeze,boolean backendConfirmed){
        if(!enabled(c))return;
        if(token!=null)synchronized(LOCK){
            if(freezing.get(pkg)==token){
                if(backendConfirmed&&SearchAction.frozen(c,pkg)&&token.generation==generation){
                    token.verified=true;
                    Snapshot now=snapshot(c);
                    Set<String> missing=now!=null&&now.global&&SystemClock.elapsedRealtime()<=token.deadline
                            ?AccessibilityKeepAlivePolicy.loss(token.raw,now.raw,pkg,token.selected):null;
                    if(missing==null)freezing.remove(pkg);
                    else if(!missing.isEmpty()){
                        proofs.put(pkg,new Proof(token,now.raw,missing));
                        for(String id:missing)transientStatus.put(id,"Frozen · Verified authorization loss recorded");
                        freezing.remove(pkg);
                    }
                }else freezing.remove(pkg);
            }
        }
        packageChanged(c,pkg);
        if(token!=null)MAIN.postDelayed(()->schedule(c.getApplicationContext()),SETTLE);
    }
    private static void pause(Context c,String component,Selection selection){
        if(selection.armed)prefs(c).edit().putString(PREFIX+component,selection.signer+"|0").commit();
        transientStatus.put(component,PAUSED);
    }
    static void verifyNow(Context c){
        if(!enabled(c))return;
        Proof attempt=null;
        synchronized(LOCK){
            if(!enabled(c))return;
            Map<String,Selection> active=selected(c);Snapshot now=snapshot(c);
            if(now==null){proofs.clear();freezing.clear();return;}
            long time=SystemClock.elapsedRealtime();
            for(Iterator<Freeze> it=freezing.values().iterator();it.hasNext();){
                Freeze f=it.next();
                if(f.generation!=generation||!now.global||time>f.deadline||f.verified&&!SearchAction.frozen(c,f.pkg)){it.remove();continue;}
                Set<String> missing=AccessibilityKeepAlivePolicy.loss(f.raw,now.raw,f.pkg,f.selected);
                if(missing==null){it.remove();continue;}
                if(f.verified&&!missing.isEmpty()){
                    proofs.put(f.pkg,new Proof(f,now.raw,missing));
                    for(String id:missing)transientStatus.put(id,"Frozen · Verified authorization loss recorded");
                    it.remove();
                }
            }
            for(Iterator<Proof> it=proofs.values().iterator();it.hasNext();){
                Proof p=it.next();
                if(now.names.keySet().containsAll(p.missing)){it.remove();for(String id:p.missing)transientStatus.remove(id);continue;}
                if(p.generation!=generation||!now.global||!p.expected.equals(now.raw)||
                        !SearchAction.frozen(c,p.pkg)&&!Objects.equals(p.signer,signer(c,p.pkg))){
                    it.remove();continue;
                }
                if(!SearchAction.frozen(c,p.pkg)&&attempt==null){
                    boolean valid=true;
                    for(String id:p.missing){Selection s=active.get(id);if(s==null||!s.armed||!p.signer.equals(s.signer)||!declared(c,id)){valid=false;break;}}
                    it.remove();
                    if(valid){attempt=p;restoring.addAll(p.missing);}
                }
            }
            for(Map.Entry<String,Selection> e:active.entrySet()){
                String id=e.getKey();Selection s=e.getValue();
                String pkg=AccessibilityKeepAlivePolicy.pkg(id);
                if(!now.global){pause(c,id,s);continue;}
                Freeze inFlight=freezing.get(pkg);Proof p=proofs.get(pkg);
                if(!SearchAction.frozen(c,pkg)&&(!Objects.equals(s.signer,signer(c,pkg))||!declared(c,id))){pause(c,id,s);continue;}
                if(now.names.containsKey(id)){if(s.armed)transientStatus.remove(id);continue;}
                if(restoring.contains(id)||inFlight!=null&&inFlight.selected.contains(id)||p!=null&&p.missing.contains(id))continue;
                pause(c,id,s);
            }
        }
        if(attempt!=null)restore(c,attempt);
    }
    private static boolean stillAllowed(Context c,Proof p){
        synchronized(LOCK){
            Snapshot now=snapshot(c);
            if(!enabled(c)||generation!=p.generation||now==null||!now.global||!p.expected.equals(now.raw)||SearchAction.frozen(c,p.pkg))return false;
            Map<String,Selection> active=selected(c);
            for(String id:p.missing){Selection s=active.get(id);if(s==null||!s.armed||!p.signer.equals(s.signer))return false;}
            return true;
        }
    }
    private static void restore(Context c,Proof p){
        boolean ok=false;
        try{
            synchronized(LOCK){
                Snapshot now=snapshot(c);
                if(!enabled(c)||generation!=p.generation||now==null||!now.global||!p.expected.equals(now.raw)||SearchAction.frozen(c,p.pkg))return;
                Map<String,Selection> active=selected(c);
                for(String id:p.missing){Selection s=active.get(id);if(s==null||!s.armed||!p.signer.equals(s.signer))return;}
            }
            String[] additions=p.missing.toArray(new String[0]);
            // Use only an already authorized configured provider. Never request a grant here.
            if(AutoFreeze.provider(c)!=AutoFreeze.Provider.ROOT&&ShizukuEnable.allowed()
                    &&(AutoFreeze.provider(c)==AutoFreeze.Provider.SHIZUKU||ShizukuEnable.automaticOptIn(c))){
                try(ShizukuRecents session=new ShizukuRecents(c,"accessibility_restore")){
                    ok=session.restoreAccessibility(p.pkg,p.expected,p.signer,additions,3000,()->stillAllowed(c,p));
                }
            }else if((AutoFreeze.provider(c)==AutoFreeze.Provider.ROOT&&AutoFreeze.prefs(c).getBoolean(AutoFreeze.ROOT_FALLBACK,false))
                    ||Ui.prefs(c).getBoolean(AppLaunch.ROOT_OPT_IN,false)){
                if(stillAllowed(c,p))ok=AccessibilityRestoreBridge.root(c,p.pkg,p.expected,p.signer,additions);
            }
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
        catch(RuntimeException ignored){}
        finally{
            synchronized(LOCK){
                restoring.removeAll(p.missing);Snapshot now=snapshot(c);Map<String,Selection> active=selected(c);
                for(String id:p.missing){
                    Selection s=active.get(id);if(s==null)continue;
                    if(generation!=p.generation||!enabled(c))continue;
                    if(ok&&now!=null&&now.global&&now.names.containsKey(id))transientStatus.put(id,"Authorization restored after verified thaw · Android will connect");
                    else if(now==null||!now.names.containsKey(id))pause(c,id,s);
                }
            }
        }
    }
}
