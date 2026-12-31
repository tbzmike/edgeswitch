package za.co.edgeswitch.sidebar;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import org.json.JSONException;
import org.json.JSONObject;

/** On-device history for one manual Freeze All, never for screen-off Auto Freeze. */
final class FreezeBatchUndo {
    private static final String RECORDS="records", REPORT="report", SYSTEM="report_has_system", BATCH="batch";
    private static final AtomicBoolean ACTIVE=new AtomicBoolean();
    private FreezeBatchUndo(){}

    static boolean acquire(){return ACTIVE.compareAndSet(false,true);}
    static void release(){ACTIVE.set(false);}
    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("freeze_batch_undo",Context.MODE_PRIVATE);
    }
    static boolean hasRecord(Context c){return read(c).length()>0;}
    static boolean reportHasSystem(Context c){return prefs(c).getBoolean(SYSTEM,false);}
    static String report(Context c){return prefs(c).getString(REPORT,"No Freeze All report yet.");}
    private static synchronized boolean clearForBatch(Context c){
        return prefs(c).edit().remove(RECORDS).putString(BATCH,UUID.randomUUID().toString()).commit();
    }
    private static String batch(Context c){return prefs(c).getString(BATCH,"legacy");}
    private static synchronized JSONObject read(Context c){
        try{return new JSONObject(prefs(c).getString(RECORDS,"{}"));}
        catch(JSONException|RuntimeException invalid){return new JSONObject();}
    }
    private static void put(JSONObject o,String key,Object value){
        try{o.put(key,value);}
        catch(JSONException invalid){throw new IllegalArgumentException(invalid);}
    }
    private static boolean write(Context c,JSONObject o){return prefs(c).edit().putString(RECORDS,o.toString()).commit();}

    static synchronized void noteChanged(Context c,String pkg){
        JSONObject rows=read(c),row=rows.optJSONObject(pkg);
        if(row==null||row.optBoolean("changed"))return;
        put(row,"changed",true);
        write(c,rows);
    }
    static synchronized void observePackageChange(Context c,String pkg){
        JSONObject row=read(c).optJSONObject(pkg);
        if(row!=null&&!row.optBoolean("changed")&&!matches(c,pkg,row))noteChanged(c,pkg);
    }
    private static synchronized boolean record(Context c,String pkg,String label,Snapshot before,Snapshot after){
        JSONObject row=new JSONObject();
        put(row,"label",label);put(row,"system",before.system);put(row,"first",before.first);put(row,"uid",before.uid);
        put(row,"updated",before.updated);put(row,"hidden",after.hidden);put(row,"state",after.setting);
        JSONObject rows=read(c);put(rows,pkg,row);return write(c,rows);
    }
    private static synchronized void consume(Context c,String pkg){
        JSONObject rows=read(c);
        if(rows.remove(pkg)!=null)write(c,rows);
    }
    private static final class Snapshot{
        final long first,updated;
        final int setting,uid;
        final boolean system,hidden,disabled;
        Snapshot(long first,long updated,int setting,int uid,boolean system,boolean hidden,boolean disabled){
            this.first=first;this.updated=updated;this.setting=setting;this.uid=uid;this.system=system;
            this.hidden=hidden;this.disabled=disabled;
        }
        boolean frozen(){return disabled||hidden;}
    }
    private static Snapshot state(Context c,String pkg){
        boolean hidden=DhizukuFreezer.owns(c,pkg);
        try{
            PackageManager pm=c.getPackageManager();
            // Android can include a policy-hidden app in the inactive inventory. Never
            // substitute journal data for live identity if this lookup is unavailable.
            int flags=AppLaunch.MATCH_INACTIVE|(hidden?PackageManager.MATCH_UNINSTALLED_PACKAGES:0);
            PackageInfo pi=pm.getPackageInfo(pkg,flags);
            ApplicationInfo info=pi.applicationInfo;
            if(info!=null&&(info.flags&ApplicationInfo.FLAG_INSTALLED)!=0)
                return new Snapshot(pi.firstInstallTime,pi.lastUpdateTime,pm.getApplicationEnabledSetting(pkg),
                        info.uid,AutoFreeze.system(info),hidden,AppLaunch.isDisabled(pm,info));
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){/* Hidden packages may be invisible. */}
        return null;
    }
    private static boolean matches(Context c,String pkg,JSONObject row){return skipReason(c,pkg,row)==null;}
    private static String skipReason(Context c,String pkg,JSONObject row){
        if(row.optBoolean("changed"))return "A later change to this app was recorded.";
        long first=row.optLong("first",-1),updated=row.optLong("updated",-1);
        int setting=row.optInt("state",-1),uid=row.optInt("uid",-1);
        if(first<0||updated<0||setting<0||uid<0)return "The original package identity was not recorded.";
        Snapshot now=state(c,pkg);
        if(now==null)return "The app is missing or Android cannot verify its identity.";
        if(now.first!=first||now.updated!=updated||now.uid!=uid||now.system!=row.optBoolean("system"))
            return "The app was updated, reinstalled, or its identity changed.";
        if(!now.frozen())return "The app is already enabled.";
        if(now.hidden!=row.optBoolean("hidden")||now.setting!=setting)
            return "The app's frozen state changed after the batch.";
        return null;
    }

    static final class Candidate {
        final String pkg,display,skip;
        final boolean system;
        Candidate(String pkg,JSONObject row,String skip){
            this.pkg=pkg;this.display=row.optString("label",pkg)+" ("+pkg+")";this.skip=skip;
            this.system=row.optBoolean("system");
        }
    }
    static final class Review {
        final String batch;
        final List<Candidate> rows;
        final boolean system;
        final int eligible;
        Review(String batch,List<Candidate> rows){
            this.batch=batch;this.rows=Collections.unmodifiableList(new ArrayList<>(rows));
            int count=0; boolean hasSystem=false;
            for(Candidate row:rows){if(row.skip==null)count++;hasSystem|=row.system;}
            eligible=count;system=hasSystem;
        }
        String summary(){
            StringBuilder restore=new StringBuilder("Will try to re-enable ("+eligible+"):");
            StringBuilder skip=new StringBuilder("Will skip ("+(rows.size()-eligible)+"):");
            for(Candidate row:rows){
                if(row.skip==null)restore.append('\n').append(row.display);
                else skip.append('\n').append(row.display).append(": ").append(row.skip);
            }
            if(eligible==0)restore.append("\nNone");
            if(rows.size()==eligible)skip.append("\nNone");
            return restore+"\n\n"+skip+"\n\nEdgeSwitch rechecks every app before changing it. Your selections stay the same.";
        }
    }
    static Review review(Context c){
        final String batchId;
        final JSONObject rows;
        synchronized(FreezeBatchUndo.class){batchId=batch(c);rows=read(c);}
        List<Candidate> items=new ArrayList<>();
        for(java.util.Iterator<String> i=rows.keys();i.hasNext();){
            String pkg=i.next();
            JSONObject row=rows.optJSONObject(pkg);
            if(row!=null)items.add(new Candidate(pkg,row,skipReason(c,pkg,row)));
        }
        items.sort(java.util.Comparator.comparing((Candidate row)->row.display,String.CASE_INSENSITIVE_ORDER)
                .thenComparing(row->row.pkg));
        return new Review(batchId,items);
    }
    static boolean current(Context c,Review review){return review.batch.equals(batch(c));}

    private static boolean valid(BooleanSupplier authorized,long deadline){
        return !Thread.currentThread().isInterrupted()&&SystemClock.elapsedRealtime()<deadline&&authorized.getAsBoolean();
    }
    private static boolean interactiveUnlocked(Context c){
        KeyguardManager lock=c.getSystemService(KeyguardManager.class);
        return ManualData.interactive(c)&&lock!=null&&!lock.isDeviceLocked();
    }
    private static boolean ready(Context c,ShizukuRecents access) throws InterruptedException{
        if(AutoFreeze.provider(c)==AutoFreeze.Provider.SHIZUKU)
            return (access!=null&&access.connected(35_000))||AutoFreeze.rootFallback(c);
        return AutoFreeze.available(c);
    }

    static final class Result {
        int frozen,already,restored,changedLater,failed,skipped;
        final StringBuilder details=new StringBuilder();
        boolean system;
        void reason(String display,String reason){
            details.append('\n').append(display).append(": ").append(reason);
        }
        String freezeSummary(){
            return "Frozen: "+frozen+"\nAlready frozen: "+already+"\nCould not freeze: "+failed
                    +"\nNot attempted: "+skipped+(details.length()==0?"":"\n"+details);
        }
        String undoSummary(){
            return "Restored: "+restored+"\nSkipped because the app changed: "+changedLater
                    +"\nCould not restore: "+failed+"\nNot attempted: "+skipped
                    +(details.length()==0?"":"\n"+details);
        }
    }

    /** Call only after normal UI or quick-action authorization and the shared batch gate. */
    static Result freeze(Context c,LinkedHashMap<String,String> targets,ShizukuRecents access,
                         BooleanSupplier authorized,boolean combined,
                         java.util.function.IntConsumer progress){
        return freeze(c,targets,access,authorized,combined,true,progress);
    }
    /** The quick user-app shortcut may run without a device credential only
     * when the owner turned entry locking off. Even in a mixed batch, system
     * apps retain their separate authenticated boundary. */
    static Result freeze(Context c,LinkedHashMap<String,String> targets,ShizukuRecents access,
                         BooleanSupplier authorized,boolean combined,boolean systemAuthorized,
                         java.util.function.IntConsumer progress){
        Result result=new Result();
        long deadline=SystemClock.elapsedRealtime()+AutoFreezePolicy.manualBudgetMs(targets.size());
        boolean started=false;
        try{
            boolean ready=ready(c,access);
            for(Map.Entry<String,String> target:targets.entrySet()){
                String pkg=target.getKey(),name=target.getValue();
                Snapshot before=state(c,pkg);
                result.system|=before!=null&&before.system;
                String reason=null;
                if(!ready){result.failed++;reason="Freeze provider unavailable. Check Auto Freeze settings.";}
                else if(!valid(authorized,deadline)||!interactiveUnlocked(c)){
                    result.skipped++;reason="The batch stopped or its authorization expired.";
                }else{
                    if(!started&&!clearForBatch(c)){
                        result.skipped++;
                        result.reason(name+" ("+pkg+")","Undo history could not be prepared. The batch was stopped.");
                        break;
                    }
                    started=true;
                    if(before==null&&DhizukuFreezer.owns(c,pkg))result.already++;
                    else if(before==null){result.skipped++;reason="App no longer installed or visible.";}
                    else if(!AutoFreeze.isSelected(c,pkg,before.system)){
                        result.skipped++;reason="No longer checked.";
                    }else if(before.frozen())result.already++;
                    else if(EnableCommand.providerProtected(pkg)){result.skipped++;reason="Protected privilege provider.";}
                    else if(before.system&&(!systemAuthorized||!FreezerSystemTargets.canChange(c,pkg,true))){
                        result.skipped++;reason="Protected system app or phone authorization unavailable.";
                    }else{
                        boolean changed=AutoFreeze.freezeSelected(c,pkg,before.system,access,
                                ()->valid(authorized,deadline)&&interactiveUnlocked(c),combined);
                        Snapshot after=state(c,pkg);
                        if(changed&&after!=null&&after.frozen()&&before.first==after.first
                                &&before.updated==after.updated&&before.uid==after.uid&&before.system==after.system){
                            result.frozen++;
                            if(!record(c,pkg,name,before,after))reason="Frozen, but Undo history could not be saved.";
                        }else if(changed&&after==null&&DhizukuFreezer.owns(c,pkg)){
                            // A provider-confirmed hide can remove identity from PackageManager.
                            // Make no Undo promise without an independent identity check.
                            result.frozen++;reason="Frozen, but Android hid its identity. Defrost this app manually.";
                        }else{
                            result.failed++;
                            reason="Android or the freeze provider did not confirm the change.";
                        }
                    }
                }
                if(reason!=null)result.reason(name+" ("+pkg+")",reason);
                progress.accept(result.frozen+result.already+result.failed+result.skipped);
            }
        }catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
        catch(RuntimeException unavailable){result.reason("Batch","Stopped because the freezer could not continue.");}
        result.skipped+=Math.max(0,targets.size()-result.frozen-result.already-result.failed-result.skipped);
        prefs(c).edit().putBoolean(SYSTEM,result.system).putString(REPORT,result.freezeSummary()).commit();
        return result;
    }

    static Result restore(Context c,Review review,BooleanSupplier authorized,boolean systemAuthorized){
        Result result=new Result();
        if(!current(c,review)){
            result.skipped=review.rows.size();
            result.reason("Undo","A new batch replaced this review. Open Undo Freeze All again.");
            return result;
        }
        BooleanSupplier enabled=()->FreezeControls.undoEnabled(c)&&current(c,review)&&authorized.getAsBoolean();
        long deadline=SystemClock.elapsedRealtime()+AutoFreezePolicy.manualBudgetMs(review.rows.size());
        try(ShizukuRecents access=ShizukuRecents.forFreezer(c,"undo-freeze")){
            Boolean ready=null;
            for(Candidate picked:review.rows){
                String pkg=picked.pkg,name=picked.display;
                if(!valid(enabled,deadline)||!interactiveUnlocked(c)){
                    result.skipped++;result.reason(name,"Undo was turned off, the batch changed, or authorization expired.");continue;
                }
                if(picked.system&&(!systemAuthorized||!FreezerSystemTargets.unlocked(c))){
                    result.skipped++;result.reason(name,"Unlock the phone to restore system apps.");continue;
                }
                if(picked.skip!=null){
                    result.changedLater++;result.reason(name,picked.skip);
                    // An excluded app must not become eligible in this already-reviewed operation.
                    continue;
                }
                JSONObject row=read(c).optJSONObject(pkg);
                String reason=row==null?"No longer part of this batch.":skipReason(c,pkg,row);
                if(reason!=null){
                    result.changedLater++;result.reason(name,reason);
                    continue;
                }
                if(row.optBoolean("hidden")?!DhizukuFreezer.ready(c):
                        !(ready==null?(ready=ready(c,access)):ready)){
                    result.failed++;result.reason(name,"The freeze provider is unavailable.");continue;
                }
                boolean restored=AutoFreeze.manual(c,pkg,false,picked.system,access,
                        ()->valid(enabled,deadline)&&interactiveUnlocked(c)
                                &&(!picked.system||FreezerSystemTargets.unlocked(c))
                                &&stillRecorded(c,pkg));
                Snapshot after=state(c,pkg);
                if(restored&&after!=null&&!after.frozen()){
                    result.restored++;consume(c,pkg);
                }else{
                    result.failed++;result.reason(name,"Android or the freeze provider did not confirm restoration.");
                }
            }
        }catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
        catch(RuntimeException unavailable){result.reason("Undo","Stopped because the freezer could not continue.");}
        result.skipped+=Math.max(0,review.rows.size()-result.restored-result.changedLater-result.failed-result.skipped);
        return result;
    }
    private static boolean stillRecorded(Context c,String pkg){
        JSONObject current=read(c).optJSONObject(pkg);
        return current!=null&&matches(c,pkg,current);
    }
}
