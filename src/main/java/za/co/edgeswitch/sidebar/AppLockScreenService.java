package za.co.edgeswitch.sidebar;

import android.accessibilityservice.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.*;

/**
 * Separate opt-in reader. Only selected foreground packages are listened to; only a named
 * header view is queried (no tree traversal, selection-body extraction, screen shots or logs).
 * Enrollment is time-limited and the user must press Mark while the intended screen is visible.
 */
public final class AppLockScreenService extends AccessibilityService {
    private static AppLockScreenService connected;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private static final long MARK_WINDOW_MS=120000;
    private String pkg,cls,armedPackage,armedClass,armedId;
    private long armedUntil;
    private LinearLayout overlay;
    private SharedPreferences prefs;
    private boolean scanPending;
    private final Runnable scan=()->{scanPending=false;scanCurrent();};
    private final Runnable expire=this::cancelEnrollment;
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(p,k)->{
        if(k==null||AppLockConfig.ENABLED.equals(k)||AppLockConfig.ADVANCED.equals(k)
                ||AppLockScreenRules.ENABLED.equals(k)||AppLockScreenRules.RULES.equals(k))configure();
    };
    static boolean ready(Context c){
        AccessibilityManager m=c.getSystemService(AccessibilityManager.class);
        if(m==null||connected==null)return false;
        ComponentName name=new ComponentName(c,AppLockScreenService.class);
        for(AccessibilityServiceInfo a:m.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)){
            if(a.getResolveInfo()!=null&&a.getResolveInfo().serviceInfo!=null){
                android.content.pm.ServiceInfo s=a.getResolveInfo().serviceInfo;
                if(name.equals(new ComponentName(s.packageName,s.name)))return true;
            }
        }
        return false;
    }
    static String enrollmentPackage(){return connected==null?null:connected.armedPackage;}
    static boolean arm(Context c,String target,String activity,String resource){
        AppLockScreenService s=connected;
        if(s==null||!ready(c)||!AppLockService.ready(c)||!AppLockConfig.enabled(c)||!AppLockScreenRules.enabled(c)
                ||(resource!=null&&!resource.isEmpty()&&!AppLockScreenRules.validId(target,resource))||!AppLockConfig.declared(c,target,activity)
                ||!AppLockConfig.eligible(c,target,AppLockConfig.excluded(c)))return false;
        s.cancelEnrollment();
        s.armedPackage=target;s.armedClass=activity;s.armedId=resource==null?"":resource;
        s.armedUntil=SystemClock.elapsedRealtime()+MARK_WINDOW_MS;
        s.handler.postDelayed(s.expire,MARK_WINDOW_MS);
        s.configure();AppLockService.screenConfigurationChanged();
        return true;
    }
    static void foreground(String packageName,String activityClass){
        AppLockScreenService s=connected;if(s==null)return;
        s.pkg=packageName;s.cls=activityClass;
        if(s.armedPackage!=null&&s.armedPackage.equals(packageName)&&s.armedClass.equals(activityClass)
                &&SystemClock.elapsedRealtime()<=s.armedUntil)s.showMark();
        else s.removeMark();
        s.scheduleScan();
    }
    static void screenOff(){
        AppLockScreenService s=connected;if(s!=null){s.cancelEnrollment();s.pkg=null;s.cls=null;s.handler.removeCallbacks(s.scan);s.scanPending=false;}
    }
    @Override protected void onServiceConnected(){
        super.onServiceConnected();connected=this;prefs=AppLockConfig.prefs(this);prefs.registerOnSharedPreferenceChangeListener(changes);
        configure();AppLockService.screenConfigurationChanged();
    }
    private void configure(){
        AccessibilityServiceInfo info=getServiceInfo();if(info==null)return;
        Set<String> watched=new HashSet<>();
        if(AppLockConfig.enabled(this)&&AppLockScreenRules.enabled(this)){
            for(String key:AppLockScreenRules.rules(this)){
                AppLockScreenRules.Rule r=AppLockScreenRules.parse(key);if(r!=null)watched.add(r.pkg);
            }
            if(armedPackage!=null)watched.add(armedPackage);
        }else{armedPackage=null;armedClass=null;armedId=null;removeMark();handler.removeCallbacks(expire);handler.removeCallbacks(scan);scanPending=false;}
        // API 30 may retain previously configured package names. Disable event
        // delivery when unused; callbacks and scans still require the exact currently
        // opted-in package and independently confirmed activity.
        info.eventTypes=watched.isEmpty()?0:(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED|AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        info.flags|=AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        info.notificationTimeout=150;
        info.packageNames=watched.isEmpty()?new String[]{getPackageName()}:watched.toArray(new String[0]);
        setServiceInfo(info);
        scheduleScan();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(e==null||e.getPackageName()==null||pkg==null||!pkg.contentEquals(e.getPackageName()))return;
        // Bound content events by exact selected package and metadata-confirmed Activity.
        scheduleScan();
    }
    private void scheduleScan(){
        if(pkg==null||cls==null||!AppLockConfig.enabled(this)||!AppLockScreenRules.enabled(this)||!AppLockService.needsHeaderScan(pkg,cls)){
            handler.removeCallbacks(scan);scanPending=false;return;
        }
        boolean relevant=false;
        for(String key:AppLockScreenRules.rules(this)){
            AppLockScreenRules.Rule r=AppLockScreenRules.parse(key);
            if(r!=null&&r.pkg.equals(pkg)&&r.cls.equals(cls)){relevant=true;break;}
        }
        if(relevant&&!scanPending){scanPending=true;handler.postDelayed(scan,100);}
        else if(!relevant){handler.removeCallbacks(scan);scanPending=false;}
    }
    private void scanCurrent(){
        if(pkg==null||cls==null||!AppLockConfig.enabled(this)||!AppLockScreenRules.enabled(this)
            ||!AppLockService.needsHeaderScan(pkg,cls)||!ManualData.interactive(this)||AppLockConfig.locked(this))return;
        String observedPackage=pkg,observedClass=cls;
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(root==null)return;
        try{
            if(root.getPackageName()==null||!observedPackage.contentEquals(root.getPackageName()))return;
            String selected=null;Map<String,CharSequence> exact=new HashMap<>();int inspected=0;
            for(String key:AppLockScreenRules.rules(this)){
                AppLockScreenRules.Rule r=AppLockScreenRules.parse(key);
                if(r==null||!r.pkg.equals(observedPackage)||!r.cls.equals(observedClass))continue;
                if(!exact.containsKey(r.id)){
                    if(inspected>=8)continue;inspected++;exact.put(r.id,readExact(root,r.id));
                }
                CharSequence header=exact.get(r.id);
                if(header!=null&&AppLockScreenRules.matches(r,header)){
                    if(selected!=null&&!selected.equals(key)){selected=null;break;}selected=key;
                }
            }
            AppLockService.headerChanged(observedPackage,observedClass,selected);
        }finally{root.recycle();}
    }
    @SuppressWarnings("deprecation") private CharSequence readExact(AccessibilityNodeInfo root,String id){
        List<AccessibilityNodeInfo> nodes;
        try{nodes=root.findAccessibilityNodeInfosByViewId(id);}catch(RuntimeException unavailable){return null;}
        if(nodes==null)return null;
        AccessibilityNodeInfo unique=null;int visible=0;
        try{
            // Reject duplicates, invisible views, editable fields or unusual content.
            for(AccessibilityNodeInfo n:nodes){
                if(n==null||!n.isVisibleToUser()||n.isEditable()||n.isPassword()||!id.equals(n.getViewIdResourceName()))continue;
                visible++;unique=n;
            }
            if(visible!=1||unique==null)return null;
            CharSequence text=unique.getText();
            return text!=null&&text.length()>0&&text.length()<=160?text.toString():null;
        }finally{for(AccessibilityNodeInfo n:nodes)if(n!=null)n.recycle();}
    }
    private void showMark(){
        if(overlay!=null||armedPackage==null)return;
        Ui.Palette c=new Ui.Palette(this,true);
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(Ui.dp(this,6),Ui.dp(this,6),Ui.dp(this,6),Ui.dp(this,6));row.setBackground(Ui.bordered(this,c.bg,16,c.outline));
        TextView mark=Ui.action(this,"Mark screen header",true,c);mark.setOnClickListener(v->mark());
        TextView cancel=Ui.action(this,"Cancel",false,c);cancel.setOnClickListener(v->cancelEnrollment());
        row.addView(mark);row.addView(cancel);
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;lp.y=Ui.dp(this,48);
        try{getSystemService(WindowManager.class).addView(row,lp);overlay=row;}
        catch(RuntimeException ignored){cancelEnrollment();}
    }
    private void removeMark(){
        if(overlay!=null){try{getSystemService(WindowManager.class).removeView(overlay);}catch(RuntimeException ignored){}overlay=null;}
    }
    private boolean armedFor(String p,String a){
        return armedPackage!=null&&p.equals(armedPackage)&&a.equals(armedClass)&&p.equals(pkg)&&a.equals(cls)
            &&SystemClock.elapsedRealtime()<=armedUntil&&ManualData.interactive(this)&&!AppLockConfig.locked(this);
    }
    private void mark(){
        if(armedPackage==null||!armedFor(armedPackage,armedClass)){cancelEnrollment();return;}
        final String p=armedPackage,a=armedClass,id=armedId;removeMark();
        if(!id.isEmpty()){saveHeader(p,a,id);return;}
        // Explicitly armed and tapped: bounded metadata-only lookup. No node text is read here.
        handler.postDelayed(()->{
            if(!armedFor(p,a)){cancelEnrollment();return;}
            AccessibilityNodeInfo root=getRootInActiveWindow();Set<String> candidates=Collections.emptySet();
            if(root!=null)try{
                if(root.getPackageName()!=null&&p.contentEquals(root.getPackageName()))candidates=visibleHeaderIds(root,p);
            }finally{root.recycle();}
            if(candidates.isEmpty()){
                cancelEnrollment();Toast.makeText(this,"No supported visible header ID found. No rule saved.",Toast.LENGTH_LONG).show();
            }else if(candidates.size()==1)saveHeader(p,a,candidates.iterator().next());
            else showChoices(p,a,candidates);
        },150);
    }
    @SuppressWarnings("deprecation") private Set<String> visibleHeaderIds(AccessibilityNodeInfo root,String target){
        // Read only resource ID and structural/visibility metadata, never candidate text.
        // The selected candidate alone is later resolved by readExact.
        TreeSet<String> ids=new TreeSet<>();ArrayDeque<AccessibilityNodeInfo> queue=new ArrayDeque<>();
        queue.add(root);int walked=0;
        try{
            while(!queue.isEmpty()&&walked++<160){
                AccessibilityNodeInfo node=queue.removeFirst();
                try{
                    if(node.getPackageName()!=null&&target.contentEquals(node.getPackageName())&&node.isVisibleToUser()
                        &&!node.isEditable()&&!node.isPassword()){
                        String id=node.getViewIdResourceName();
                        if(AppLockScreenRules.validId(target,id))ids.add(id);
                    }
                    for(int i=0;i<node.getChildCount()&&queue.size()+walked<160;i++){
                        AccessibilityNodeInfo child=node.getChild(i);if(child!=null)queue.add(child);
                    }
                }catch(RuntimeException ignored){}finally{if(node!=root)node.recycle();}
                if(ids.size()>=8)break;
            }
        }finally{while(!queue.isEmpty()){AccessibilityNodeInfo node=queue.removeFirst();if(node!=root)node.recycle();}}
        return ids;
    }
    private void showChoices(String p,String a,Set<String> ids){
        if(!armedFor(p,a))return;
        Ui.Palette c=new Ui.Palette(this,true);LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,8);box.setPadding(pad,pad,pad,pad);box.setBackground(Ui.bordered(this,c.bg,16,c.outline));
        box.addView(Ui.label(this,"Select a visible header by ID",14,c.text));
        for(String id:ids){
            String name=id.substring(id.lastIndexOf('/')+1).replace('_',' ');
            TextView v=Ui.action(this,name,false,c);v.setContentDescription("Use header ID "+id);
            v.setOnClickListener(w->{removeMark();saveHeader(p,a,id);});box.addView(v);
        }
        TextView stop=Ui.action(this,"Cancel",false,c);stop.setOnClickListener(v->cancelEnrollment());box.addView(stop);
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.CENTER;
        try{getSystemService(WindowManager.class).addView(box,lp);overlay=box;}catch(RuntimeException unavailable){cancelEnrollment();}
    }
    private void saveHeader(String p,String a,String id){
        handler.postDelayed(()->{
            if(!armedFor(p,a)){cancelEnrollment();return;}
            AccessibilityNodeInfo root=getRootInActiveWindow();String saved=null;
            if(root!=null)try{
                if(root.getPackageName()!=null&&p.contentEquals(root.getPackageName())){
                    CharSequence header=readExact(root,id);
                    if(header!=null)saved=AppLockScreenRules.create(p,a,id,header);
                }
            }finally{root.recycle();}
            cancelEnrollment();
            boolean success=saved!=null&&AppLockScreenRules.add(this,saved);
            Toast.makeText(this,success?"Header lock saved. Re-enter the screen to test it.":"Could not identify exactly one visible header with that ID; no rule saved.",Toast.LENGTH_LONG).show();
        },150);
    }
    private void cancelEnrollment(){
        boolean existed=armedPackage!=null;
        armedPackage=null;armedClass=null;armedId=null;handler.removeCallbacks(expire);removeMark();
        if(existed){configure();AppLockService.screenConfigurationChanged();}
    }
    @Override public void onInterrupt(){cancelEnrollment();handler.removeCallbacks(scan);scanPending=false;}
    @Override public boolean onUnbind(Intent intent){release();return super.onUnbind(intent);}
    @Override public void onDestroy(){release();super.onDestroy();}
    private void release(){
        if(connected==this)connected=null;
        handler.removeCallbacksAndMessages(null);armedPackage=null;armedClass=null;armedId=null;removeMark();
        if(prefs!=null){prefs.unregisterOnSharedPreferenceChangeListener(changes);prefs=null;}
        AppLockService.screenConfigurationChanged();
    }
}
