package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.os.IBinder;
import android.os.Process;
import android.os.SystemClock;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;

/** One explicit user-selected pair through Android's native WindowManager Shell, if present. */
final class PlatformSplitPair {
    static final int UNAVAILABLE=0, OPEN=1, FAILED=2, POPUP_RETURNED=3, TARGET_NOT_RESIZABLE=4;
    private static final int MAX=100;
    private PlatformSplitPair(){}

    static final class PairResult {
        final int result;
        final String detail;
        PairResult(int result,String detail){this.result=result;this.detail=detail==null?"":detail;}
    }
    private static PairResult pair(int result,String phase,Row first,Row second){
        return new PairResult(result,phase+"\nFirst task: "+describe(first)+"\nSecond task: "+describe(second));
    }
    private static String describe(Row r){
        return r==null?"not identified":r.id+" / "+(r.base==null?"unknown":r.base.flattenToShortString())
                +" / top "+(r.top==null?"unknown":r.top.flattenToShortString())+" / mode "+r.mode
                +" / focused "+r.focused+" / visible "+r.visible+" / Android resizable flag "+r.resizable;
    }
    static int open(Context context,ComponentName first,ComponentName second,int user) {
        return openDetailed(context,first,second,user).result;
    }
    static PairResult openDetailed(Context context,ComponentName first,ComponentName second,int user) {
        if(!eligibleUser(user)||!valid(first,second))return pair(UNAVAILABLE,"Authorized Android task access unavailable",null,null);
        Selected a=Selected.read(context,first), b=Selected.read(context,second);
        if(a==null||b==null)return pair(UNAVAILABLE,"A selected launcher is no longer enabled or resolvable",null,null);
        Tasks atm=null;Row original=null,one=null,two=null;boolean opened=false,attempted=false;
        String stage="Read Android tasks";
        try{
            atm=new Tasks();
            boolean systemUi=exportsSplit(run(2400,"/system/bin/dumpsys","activity","service","SystemUIService","WMShell","help"));
            if(!systemUi&&!exportsSplit(run(1400,"/system/bin/cmd","window","shell","help")))
                return pair(UNAVAILABLE,"Android has not exposed the native split command",null,null);
            List<Row> before=atm.read(user,true);
            if(before==null)return pair(UNAVAILABLE,"Android task list unavailable",null,null);
            if(activeSplit(before)){
                PairResult existing=visiblePair(before,a,b);
                return existing!=null?existing:pair(UNAVAILABLE,"Another split is already open; close it before requesting a different pair",null,null);
            }
            original=focused(before);
            // If the user picked the app already in front, preserve that exact
            // page. Otherwise dispatch the explicitly selected launcher, not an
            // arbitrary activity or guessed fallback component.
            if(original!=null&&original.mode==1&&a.owns(original))one=original;
            else{
                attempted=true;stage="Launch first selected app";
                if(!launch(first))return pair(FAILED,stage+" was refused",one,two);
                stage="Identify first app's actual focused task";
                one=waitSelected(atm,user,a,6500);
                if(one==null)return pair(FAILED,stage+" timed out",one,two);
            }
            // A launcher can legitimately redirect to another task in its own
            // package. The actual unique focused task after accepted launch,
            // user/display and package/UID identify the selected ordinary app.
            // A manifest/TaskInfo resizable flag alone is not a ROM's policy:
            // let the native split controller decide, never force the setting.
            attempted=true;stage="Launch second selected app";
            if(!launch(second))return pair(FAILED,stage+" was refused",one,two);
            stage="Identify second app's actual focused task";
            two=waitSelected(atm,user,b,6500);
            if(two==null||one.id==two.id)return pair(FAILED,stage+" timed out or was ambiguous",one,two);
            stage="Wait for both actual tasks and second app focus";
            long settleDeadline=SystemClock.elapsedRealtime()+4200;
            int stable=0;
            while(SystemClock.elapsedRealtime()<settleDeadline&&!Thread.currentThread().isInterrupted()){
                List<Row> current=atm.read(user);
                if(current==null||activeSplit(current))return pair(FAILED,stage+" changed unexpectedly",one,two);
                Row firstNow=sameTask(current,one,a),secondNow=sameTask(current,two,b);
                if(secondNow==null){
                    Row redirected=focused(current);
                    if(b.owns(redirected)&&redirected.mode==1&&redirected.id!=one.id){
                        two=redirected;stable=0;secondNow=redirected;
                    }
                }
                if(firstNow!=null&&secondNow!=null&&firstNow.mode==1&&secondNow.mode==1
                        &&secondNow.focused&&secondNow.visible){
                    one=firstNow;two=secondNow;
                    if(++stable>=2)break;
                }else stable=0;
                Thread.sleep(90);
            }
            if(stable<2)return pair(FAILED,stage+" timed out",one,two);
            stage="Ask Android native split controller";
            String id=Integer.toString(one.id);
            String result=systemUi
                    ?run(3200,"/system/bin/dumpsys","activity","service","SystemUIService","WMShell",
                         "splitscreen","moveToSideStage",id,"0")
                    :run(3000,"/system/bin/cmd","window","shell","splitscreen","moveToSideStage",id,"0");
            if(result==null||result.contains("Error:")||result.contains("Invalid command"))
                return pair(FAILED,stage+" did not accept the request",one,two);
            stage="Verify selected task IDs and visible non-overlapping panes";
            long deadline=SystemClock.elapsedRealtime()+5000;
            while(SystemClock.elapsedRealtime()<deadline&&!Thread.currentThread().isInterrupted()){
                List<Row> tasks=atm.read(user);
                Row x=sameTask(tasks,one,a), y=sameTask(tasks,two,b);
                if(x!=null&&y!=null&&paired(x,y)){
                    opened=true;return pair(OPEN,"Android native split verified",x,y);
                }
                Thread.sleep(100);
            }
            return pair(FAILED,stage+" timed out; Android did not confirm this pair",one,two);
        }catch(InterruptedException canceled){Thread.currentThread().interrupt();return pair(FAILED,stage+" interrupted",one,two);}
        catch(Exception unavailable){return pair(FAILED,stage+" unavailable ("+unavailable.getClass().getSimpleName()+")",one,two);}
        finally{if(attempted&&!opened)recoverSelected(atm,user,original,a,b);}
    }

    /** Read-only verification of a launcher bridge request. No task movement or relaunch. */
    static PairResult verifyVisiblePair(Context context,ComponentName first,ComponentName second,int user){
        if(!eligibleUser(user)||!valid(first,second))return pair(UNAVAILABLE,"Task verification unavailable",null,null);
        Selected a=Selected.read(context,first),b=Selected.read(context,second);
        if(a==null||b==null)return pair(FAILED,"Selected launcher changed",null,null);
        try{
            Tasks atm=new Tasks();long until=SystemClock.elapsedRealtime()+5500;
            while(SystemClock.elapsedRealtime()<until&&!Thread.currentThread().isInterrupted()){
                PairResult found=visiblePair(atm.read(user),a,b);
                if(found!=null)return found;
                Thread.sleep(100);
            }
        }catch(InterruptedException canceled){Thread.currentThread().interrupt();}
        catch(Exception unavailable){}
        return pair(FAILED,"Launcher bridge acknowledged; Android did not confirm both selected panes",null,null);
    }
    private static PairResult visiblePair(List<Row> rows,Selected a,Selected b){
        if(rows==null)return null;
        Row one=null,two=null;
        for(Row r:rows)if(r.visible&&split(r.mode)){
            if(a.owns(r)){if(one!=null)return null;one=r;}
            if(b.owns(r)){if(two!=null)return null;two=r;}
        }
        return one!=null&&two!=null&&paired(one,two)?pair(OPEN,"Both selected Android split panes verified",one,two):null;
    }
    private static boolean paired(Row a,Row b){
        return a.id!=b.id&&split(a.mode)&&split(b.mode)&&a.visible&&b.visible
                &&!a.bounds.isEmpty()&&!b.bounds.isEmpty()&&!android.graphics.Rect.intersects(a.bounds,b.bounds);
    }
    private static final class Selected {
        final ComponentName launcher;
        final int uid;
        Selected(ComponentName launcher,int uid){this.launcher=launcher;this.uid=uid;}
        static Selected read(Context context,ComponentName launcher){
            try{
                if(!SavedAppPairs.activeLauncher(context,launcher))return null;
                ActivityInfo info=context.getPackageManager().getActivityInfo(launcher,0);
                return info.applicationInfo==null?null:new Selected(launcher,info.applicationInfo.uid);
            }catch(Exception unavailable){return null;}
        }
        boolean owns(Row r){
            // Row input comes only from same-user display-0 Android TaskInfo,
            // never screen text, referrers, caller-supplied IDs or extras.
            return r!=null&&r.base!=null&&r.top!=null
                    &&launcher.getPackageName().equals(r.base.getPackageName())
                    &&launcher.getPackageName().equals(r.top.getPackageName())
                    &&(r.topUid<0||r.topUid==uid);
        }
    }
    private static Row waitSelected(Tasks atm,int user,Selected selected,long ms)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+ms;
        Row previous=null;int stable=0;
        while(SystemClock.elapsedRealtime()<deadline&&!Thread.currentThread().isInterrupted()){
            Row r=focused(atm.read(user));
            if(selected.owns(r)&&r.mode==1){
                if(previous!=null&&r.id==previous.id&&java.util.Objects.equals(previous.base,r.base)){
                    if(++stable>=3)return r;
                }else stable=1;
                previous=r;
            }else{previous=null;stable=0;}
            Thread.sleep(150);
        }
        return null;
    }
    private static Row sameTask(List<Row> rows,Row selected,Selected app){
        if(rows==null||selected==null)return null;
        for(Row r:rows)if(r.id==selected.id&&java.util.Objects.equals(selected.base,r.base)&&app.owns(r))return r;
        return null;
    }
    private static void recoverSelected(Tasks atm,int user,Row original,Selected a,Selected b){
        if(atm==null||original==null||Thread.currentThread().isInterrupted())return;
        try{
            List<Row> rows=atm.read(user,true);
            if(rows==null||activeSplit(rows))return;
            Row current=focused(rows);
            if(current==null||current.id==original.id||!(a.owns(current)||b.owns(current)))return;
            for(Row r:rows)if(r.id==original.id&&java.util.Objects.equals(original.base,r.base)
                    &&java.util.Objects.equals(original.top,r.top)){atm.front(r);return;}
        }catch(Exception unavailable){}
    }

    static int openPopup(Context context,ComponentName app,int user){
        if(!eligibleUser(user)||app==null||!RecentDismissPolicy.validPackage(app.getPackageName())
                ||!app.getClassName().matches("[A-Za-z0-9_.$]{1,255}"))return UNAVAILABLE;
        ComponentName resolved=canonical(context,app);
        if(resolved==null)return UNAVAILABLE;
        Tasks atm=null;Row original=null;boolean attempted=false,opened=false;
        try{
            atm=new Tasks();
            List<Row> before=atm.read(user,true);
            if(before==null||activeSplit(before))return UNAVAILABLE;
            original=focused(before);
            Row old=find(before,-1,app,resolved);
            if(old!=null&&old.visible&&old.mode==5)return OPEN;
            attempted=true;
            String out=run(2600,"/system/bin/am","start","--user","0","--display","0",
                    "--windowingMode","5","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER",
                    "-n",app.flattenToString());
            if(out==null||!fr.neamar.kiss.utils.FreeformLaunchCommand.accepted(out))return UNAVAILABLE;
            long deadline=SystemClock.elapsedRealtime()+2800;
            while(SystemClock.elapsedRealtime()<deadline){
                Row task=find(atm.read(user),-1,app,resolved);
                if(task!=null&&task.visible&&task.mode==5&&!task.bounds.isEmpty()){opened=true;return OPEN;}
                Thread.sleep(90);
            }
            // The firmware can ignore the launch option and open fullscreen.
            return FAILED;
        }catch(InterruptedException canceled){Thread.currentThread().interrupt();}
        catch(Exception unavailable){}
        finally{if(attempted&&!opened)recover(atm,user,original,app,resolved,null,null);}
        return UNAVAILABLE;
    }

    /** Narrow task metadata; no URL, URI, extras, title, or screen content crosses this bridge. */
    static String[] captureOrigin(Context context,int user,int chooserTask,boolean external){
        if(!eligibleUser(user))return rejected("Authorized Shizuku task access unavailable");
        try{
            Tasks tasks=new Tasks(context);
            List<Row> rows=tasks.read(user);
            if(rows==null)return rejected("Android task information unavailable");
            if(activeSplit(rows))return rejected("Already in split screen; close it before starting another pair");
            Row own=null;
            for(Row row:rows)if(row.id==chooserTask&&owner(row.top))own=row;
            ChooserOriginRecord caller=null;
            boolean manual=false;
            if(external){
                if(own==null||!own.visible)return rejected("Waiting for the incoming chooser task");
                // Referrer extras describe web pages and can be set by callers.
                // Android's actual activity record, not the URL/referrer, supplies provenance.
                caller=recordedCaller(own,user);
                manual=caller==null||!validOriginPackage(caller.pkg);
                if(manual)caller=null;
                rows=tasks.read(user);
                if(rows==null||activeSplit(rows))return rejected("Original task changed");
                own=null;
                for(Row row:rows)if(row.id==chooserTask&&owner(row.top))own=row;
                if(own==null)return rejected("Original chooser task changed");
            }
            if(own!=null&&own.base!=null&&!owner(own.base)&&own.mode==1&&own.visible
                    &&(manual||caller!=null&&caller.pkg.equals(own.base.getPackageName())
                    &&(caller.sourceTask<0||caller.sourceTask==own.id))){
                try{
                    int uid=context.getPackageManager().getApplicationInfo(own.base.getPackageName(),0).uid;
                    if(uid/100000==user&&(manual||caller.uid==uid)){
                        String[] same={Integer.toString(own.id),own.base.getPackageName(),own.base.flattenToString(),"1:"+uid};
                        if(!manual)return same;
                        return new String[]{same[0],same[1],same[2],same[3],"confirm"};
                    }
                }catch(Exception unavailable){}
            }
            // The incoming activity may be opaque on OEM firmware. Actual running
            // tasks underneath it can be invisible; visibility and resize flags
            // are not proof that native split cannot work. Never guess a hidden
            // caller. Require explicit selection unless ActivityRecord proves it.
            ArrayList<String> proposed=new ArrayList<>();
            Row verifiedVisible=null;int verifiedVisibleCount=0;
            for(Row row:rows){
                if(row.id==chooserTask||row.top==null||row.base==null
                        ||!validOriginPackage(row.top.getPackageName())||row.mode!=1
                        ||!row.top.getPackageName().equals(row.base.getPackageName()))continue;
                if(!external&&chooserTask<0&&!row.focused)continue;
                boolean proven=caller!=null&&caller.pkg.equals(row.top.getPackageName())
                        &&row.topUid>=0&&caller.uid==row.topUid&&caller.sourceTask==row.id;
                if(proven)return new String[]{Integer.toString(row.id),caller.pkg,row.base.flattenToString(),"3:"+row.topUid};
                if(row.topUid<0||row.topUid/100000!=user)continue;
                if(caller!=null&&caller.pkg.equals(row.top.getPackageName())&&caller.uid==row.topUid
                        &&caller.sourceTask<0&&row.visible){verifiedVisible=row;verifiedVisibleCount++;}
                if(!external&&!row.visible)continue;
                if(!external&&row.focused)return new String[]{Integer.toString(row.id),row.top.getPackageName(),row.base.flattenToString(),"3:"+row.topUid};
                if(proposed.size()>=100*4)break;
                java.util.Collections.addAll(proposed,Integer.toString(row.id),row.top.getPackageName(),
                        row.base.flattenToString(),"3:"+row.topUid);
            }
            if(verifiedVisibleCount==1&&verifiedVisible!=null)
                return new String[]{Integer.toString(verifiedVisible.id),verifiedVisible.top.getPackageName(),
                        verifiedVisible.base.flattenToString(),"3:"+verifiedVisible.topUid};
            if(!proposed.isEmpty()){
                proposed.add(0,"select-source");
                return proposed.toArray(new String[0]);
            }
            return rejected("No eligible original app task identified; reopen the chooser from the source app");
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();return rejected("Window check interrupted");}
        catch(Exception denied){return rejected("Android task information unavailable");}
    }
    private static String[] rejected(String reason){return new String[]{reason};}
    private static ChooserOriginRecord recordedCaller(Row own,int user)throws InterruptedException{
        java.lang.Process dump=null;
        FutureTask<ChooserOriginRecord> reader=null;
        try{
            dump=new ProcessBuilder("/system/bin/dumpsys","-t","2","activity","-a","activities",own.top.getPackageName())
                    .redirectErrorStream(true).start();
            final java.lang.Process child=dump;
            reader=new FutureTask<>(()->{
                try(java.io.BufferedReader in=new java.io.BufferedReader(new java.io.InputStreamReader(
                        child.getInputStream(),StandardCharsets.UTF_8))){
                    return ChooserOriginRecord.read(in,user,own.id,own.top.flattenToShortString(),120000L);
                }
            });
            Thread thread=new Thread(reader,"Chooser origin metadata");thread.setDaemon(true);thread.start();
            return reader.get(2500,TimeUnit.MILLISECONDS);
        }catch(InterruptedException stopped){throw stopped;}
        catch(Exception denied){return null;}
        finally{if(reader!=null)reader.cancel(true);if(dump!=null)dump.destroy();}
    }
    private static boolean eligibleUser(int user){
        return android.os.Build.VERSION.SDK_INT>=35&&android.os.Build.VERSION.SDK_INT<=36
                &&(Process.myUid()==2000||Process.myUid()==0)&&user==0;
    }
    private static boolean owner(ComponentName c){return c!=null&&"za.co.edgeswitch.sidebar".equals(c.getPackageName());}
    static boolean exactTarget(String pkg){return validOriginPackage(pkg);}
    private static boolean validOriginPackage(String pkg){
        return RecentDismissPolicy.validPackage(pkg)&&!"android".equals(pkg)
                &&!"com.android.systemui".equals(pkg)&&!"za.co.edgeswitch.sidebar".equals(pkg)
                &&!"com.android.settings".equals(pkg)&&!pkg.endsWith(".launcher")&&!pkg.endsWith(".nexuslauncher");
    }
    private static String[] origin(Row row,String pkg,boolean inside,boolean confirm){
        String[] exact={Integer.toString(row.id),pkg,row.base.flattenToString(),inside?"1":"0"};
        if(!confirm)return exact;
        return new String[]{exact[0],exact[1],exact[2],exact[3],"confirm"};
    }
    private static Row source(List<Row> rows,String[] origin,boolean before){
        if(rows==null||origin==null||origin.length!=4)return null;
        int id;
        try{id=Integer.parseInt(origin[0]);}catch(NumberFormatException invalid){return null;}
        ComponentName base=ComponentName.unflattenFromString(origin[2]);
        if(id<=0||base==null||!validOriginPackage(origin[1])||!("0".equals(origin[3])||"1".equals(origin[3])||"2".equals(origin[3])||origin[3].matches("[13]:[0-9]{1,9}")))return null;
        Row match=null;
        for(Row r:rows)if(r.id==id&&base.equals(r.base)&&r.mode==1&&r.top!=null){
            boolean verified=origin[1].equals(r.top.getPackageName());
            boolean inside=before&&("1".equals(origin[3])||origin[3].startsWith("1:"))
                    &&owner(r.top)&&origin[1].equals(r.base.getPackageName());
            if(inside||verified&&(!origin[3].contains(":")||origin[3].endsWith(":"+r.topUid)))match=r;
        }
        return match;
    }
    static boolean validateOrigin(Context context,int user,String[] origin){
        if(!eligibleUser(user))return false;
        try{List<Row> rows=new Tasks(context).read(user);Row r=source(rows,origin,true);
            if(r==null||activeSplit(rows))return false;
            if(origin[3].startsWith("1:")&&!origin[3].equals("1:"+context.getPackageManager().getApplicationInfo(origin[1],0).uid))return false;
            return r.visible||"2".equals(origin[3])||origin[3].startsWith("3:");
        }
        catch(Exception unavailable){return false;}
    }
    private static Row exactForeground(List<Row> tasks,ComponentName selected,int except){
        if(tasks==null||selected==null)return null;
        Row found=null;
        for(Row t:tasks)if(t.id!=except&&t.focused&&t.visible&&t.top!=null
                &&t.base!=null&&selected.getPackageName().equals(t.base.getPackageName())
                &&selected.getPackageName().equals(t.top.getPackageName())
                &&(t.mode==1||t.mode==5)){
            // The selected, normal-permissions launch can enter a browser's
            // internal activity. Only the unique actual focused task can be moved.
            if(found!=null)return null;
            found=t;
        }
        return found;
    }
    /** Complete an explicitly chosen window request after the owning app launched
     * the original exact Intent. Never launch a generic launcher or pass its data to shell. */
    static int completeExact(Context context,int user,String[] origin,ComponentName selected,boolean splitRequest){
        if(!eligibleUser(user)||selected==null||!validOriginPackage(selected.getPackageName()))return UNAVAILABLE;
        if(splitRequest&&origin==null||origin!=null&&(origin.length!=4||selected.getPackageName().equals(origin[1])))return UNAVAILABLE;
        try{
            Tasks atm=new Tasks(context);
            boolean systemUi=false;
            if(splitRequest){
                systemUi=exportsSplit(run(2400,"/system/bin/dumpsys","activity","service","SystemUIService","WMShell","help"));
                if(!systemUi&&!exportsSplit(run(1400,"/system/bin/cmd","window","shell","help")))return UNAVAILABLE;
            }
            int except=origin!=null?Integer.parseInt(origin[0]):-1;
            int expectedUid=context.getPackageManager().getApplicationInfo(selected.getPackageName(),0).uid;
            if(expectedUid/100000!=user)return UNAVAILABLE;
            Row target=null,from=null;
            long until=SystemClock.elapsedRealtime()+6500L;
            Row previous=null;int stable=0;
            while(SystemClock.elapsedRealtime()<until&&!Thread.currentThread().isInterrupted()){
                List<Row> tasks=atm.read(user);
                if(tasks==null||activeSplit(tasks))return UNAVAILABLE;
                target=exactForeground(tasks,selected,except);
                if(target!=null&&target.topUid!=expectedUid)target=null;
                from=splitRequest?source(tasks,origin,false):null;
                if(target!=null&&(!splitRequest||from!=null)){
                    if(!splitRequest)break;
                    if(previous!=null&&previous.id==target.id&&java.util.Objects.equals(previous.base,target.base)
                            &&previous.topUid==target.topUid){if(++stable>=3)break;}
                    else stable=1;
                    previous=target;
                }else{previous=null;stable=0;}
                target=null;
                Thread.sleep(80);
            }
            if(target==null)return FAILED;
            if(!splitRequest){
                // The owning chooser already requested native freeform with the
                // exact Intent. Observe, never rewrite the task's presentation.
                long settle=SystemClock.elapsedRealtime()+1800L;
                Row current=target;
                while(SystemClock.elapsedRealtime()<settle){
                    List<Row> rows=atm.read(user);if(rows==null)return FAILED;
                    Row observed=exactForeground(rows,selected,except),original=source(rows,origin,false);
                    if(observed==null||observed.id!=target.id||observed.topUid!=expectedUid)return FAILED;
                    current=observed;
                    if(current.mode==5&&original!=null&&!original.bounds.isEmpty()&&!current.bounds.isEmpty()
                            &&current.bounds.width()<original.bounds.width()&&current.bounds.height()<original.bounds.height()
                            &&current.bounds.left>=original.bounds.left&&current.bounds.top>=original.bounds.top
                            &&current.bounds.right<=original.bounds.right&&current.bounds.bottom<=original.bounds.bottom)return OPEN;
                    Thread.sleep(85L);
                }
                if(restorePopupOrigin(atm,user,origin,selected,current))return POPUP_RETURNED;
                return current.resizable?FAILED:TARGET_NOT_RESIZABLE;
            }
            if(from==null||target.mode!=1||from.id==target.id)return FAILED;
            String id=Integer.toString(from.id);
            String answer=systemUi?run(2700,"/system/bin/dumpsys","activity","service","SystemUIService","WMShell",
                    "splitscreen","moveToSideStage",id,"0"):
                    run(2300,"/system/bin/cmd","window","shell","splitscreen","moveToSideStage",id,"0");
            if(answer==null||answer.contains("Error:")||answer.contains("Invalid command")){
                return restorePopupOrigin(atm,user,origin,selected,target)?POPUP_RETURNED:FAILED;
            }
            long deadline=SystemClock.elapsedRealtime()+5000L;
            while(SystemClock.elapsedRealtime()<deadline){
                List<Row> after=atm.read(user);if(after==null)return FAILED;
                Row a=null,b=null;
                for(Row row:after){
                    if(row.id==from.id&&java.util.Objects.equals(from.base,row.base)&&row.topUid==from.topUid&&row.top!=null&&origin[1].equals(row.top.getPackageName()))a=row;
                    if(row.id==target.id&&java.util.Objects.equals(target.base,row.base)&&row.topUid==target.topUid&&row.top!=null&&selected.getPackageName().equals(row.top.getPackageName()))b=row;
                }
                if(a!=null&&b!=null&&paired(a,b))return OPEN;
                Thread.sleep(90);
            }
            if(restorePopupOrigin(atm,user,origin,selected,target))return POPUP_RETURNED;
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
        catch(Exception unavailable){android.util.Log.w("EdgeSwitchWindow","Exact window request unavailable: "+unavailable.getClass().getSimpleName());}
        return FAILED;
    }

    private static boolean restorePopupOrigin(Tasks atm,int user,String[] origin,ComponentName selected,Row target)throws Exception{
        // A failed floating request must not drag the user away from a page
        // they subsequently chose. Return only while the failed exact target
        // remains focused and the original task identity still matches.
        if(origin==null)return false;
        List<Row> rows=atm.read(user);
        if(rows==null||activeSplit(rows))return false;
        Row current=exactForeground(rows,selected,-1),from=source(rows,origin,false);
        if(current==null||current.id!=target.id||current.topUid!=target.topUid||!java.util.Objects.equals(current.base,target.base)||current.mode!=1||from==null||from.id==current.id)return false;
        try{atm.front(from);}catch(Exception unavailable){return false;}
        long until=SystemClock.elapsedRealtime()+1200L;
        while(SystemClock.elapsedRealtime()<until){
            Row original=source(atm.read(user),origin,false);
            if(original!=null&&original.focused&&original.visible)return true;
            Thread.sleep(75);
        }
        return false;
    }

    // A read-only capability check. Never starts or moves a task.
    static int probe(int user)throws InterruptedException{
        if(!eligibleUser(user))return 0;
        return exportsSplit(run(2400,"/system/bin/dumpsys","activity","service","SystemUIService","WMShell","help"))
                ||exportsSplit(run(1400,"/system/bin/cmd","window","shell","help"))?1:0;
    }
    private static boolean valid(ComponentName a,ComponentName b){
        return a!=null&&b!=null&&!a.getPackageName().equals(b.getPackageName())
                &&RecentDismissPolicy.validPackage(a.getPackageName())&&RecentDismissPolicy.validPackage(b.getPackageName())
                &&a.getClassName().matches("[A-Za-z0-9_.$]{1,255}")&&b.getClassName().matches("[A-Za-z0-9_.$]{1,255}");
    }
    static boolean exportsSplit(String help){
        return help!=null && help.contains("splitscreen") && help.contains("moveToSideStage") && help.contains("taskId");
    }
    private static boolean split(int mode){return mode==3||mode==4||mode==6;}
    private static boolean activeSplit(List<Row> rows){
        for(Row t:rows)if(split(t.mode)&&t.visible)return true;
        return false;
    }
    // Android TaskInfo may report the real Activity behind a manifest launcher alias.
    // Resolve only that declared alias, never replace the user's explicit launch Intent.
    private static ComponentName canonical(Context context,ComponentName selected){
        try{
            ActivityInfo info=context.getPackageManager().getActivityInfo(selected,0);
            return info.targetActivity==null?selected:new ComponentName(selected.getPackageName(),info.targetActivity);
        }catch(Exception unavailable){return null;}
    }
    private static Row focused(List<Row> rows){
        if(rows==null)return null;
        Row match=null;
        for(Row r:rows)if(r.focused&&r.visible){if(match!=null)return null;match=r;}
        return match;
    }
    private static void recover(Tasks atm,int user,Row original,ComponentName a,ComponentName ac,ComponentName b,ComponentName bc){
        if(atm==null||original==null||Thread.currentThread().isInterrupted())return;
        try{
            List<Row> rows=atm.read(user,true);
            if(rows==null||activeSplit(rows))return;
            Row current=focused(rows);
            if(current==null||current.id==original.id||!(current.matches(a,ac)||b!=null&&current.matches(b,bc)))return;
            for(Row r:rows)if(r.id==original.id&&java.util.Objects.equals(original.base,r.base)
                    &&java.util.Objects.equals(original.top,r.top)){atm.front(r);return;}
        }catch(Exception unavailable){}
    }
    private static Row find(List<Row> tasks,int id,ComponentName target,ComponentName canonical){
        if(tasks!=null)for(Row t:tasks)if((id<0||id==t.id)&&t.matches(target,canonical))return t;
        return null;
    }
    private static Row waitTop(Tasks atm,int user,ComponentName name,ComponentName canonical,long ms)throws Exception{
        long until=SystemClock.elapsedRealtime()+ms;
        while(SystemClock.elapsedRealtime()<until){
            Row r=find(atm.read(user),-1,name,canonical);
            if(r!=null&&r.mode==1&&r.focused&&r.visible)return r;
            Thread.sleep(65);
        }
        return null;
    }
    private static boolean launch(ComponentName target)throws InterruptedException{
        String output=run(3800,"/system/bin/am","start","--user","0","-f","0x10200000",
                "-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-n",target.flattenToString());
        return output!=null&&!output.startsWith("Error")&&!output.contains("Error:")&&!output.contains("Exception:");
    }
    private static String run(long timeout,String... cmd)throws InterruptedException{
        java.lang.Process p=null; FutureTask<byte[]> reader=null;
        try{
            p=new ProcessBuilder(cmd).redirectErrorStream(true).start();
            final java.lang.Process child=p;
            reader=new FutureTask<>(()->{
                try(InputStream in=child.getInputStream()){
                    return in.readNBytes(16384);
                }
            });
            Thread t=new Thread(reader,"Split command output");t.setDaemon(true);t.start();
            long until=SystemClock.elapsedRealtime()+timeout;
            byte[] bytes=reader.get(timeout,TimeUnit.MILLISECONDS);
            return bytes.length<16384 && p.waitFor(Math.max(0,until-SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS)
                    &&p.exitValue()==0?new String(bytes,StandardCharsets.UTF_8):null;
        }catch(InterruptedException x){throw x;}
        catch(Exception denied){return null;}
        finally{if(reader!=null)reader.cancel(true);if(p!=null)p.destroy();}
    }
    private static final class Row {
        final int id,mode,topUid;
        final ComponentName base,top;
        final Object token;
        final boolean focused,visible,resizable;
        final android.graphics.Rect bounds;
        Row(Object t,Context context)throws Exception{
            Class<?> c=t.getClass();
            id=c.getField("taskId").getInt(t);
            Object foundToken=null;try{foundToken=c.getField("token").get(t);}catch(Exception unavailable){}token=foundToken;
            mode=(Integer)c.getMethod("getWindowingMode").invoke(t);
            base=(ComponentName)c.getField("baseActivity").get(t);
            top=(ComponentName)c.getField("topActivity").get(t);
            int uid=-1;
            try{android.content.pm.ActivityInfo info=(android.content.pm.ActivityInfo)c.getField("topActivityInfo").get(t);
                if(info!=null&&info.applicationInfo!=null)uid=info.applicationInfo.uid;
            }catch(Exception unavailable){}
            // Some firmware omits topActivityInfo from TaskInfo. Resolve the
            // actual system-reported top component's installed same-user UID
            // (never a caller referrer) when the service context can do so.
            if(uid<0&&context!=null&&top!=null)try{
                uid=context.getPackageManager().getActivityInfo(top,AppLaunch.MATCH_INACTIVE).applicationInfo.uid;
            }catch(Exception unavailable){}
            topUid=uid;
            focused=c.getField("isFocused").getBoolean(t);
            visible=c.getField("isVisible").getBoolean(t);
            resizable=c.getField("supportsMultiWindow").getBoolean(t);
            android.content.res.Configuration config=(android.content.res.Configuration)c.getField("configuration").get(t);
            Object window=config.getClass().getField("windowConfiguration").get(config);
            bounds=new android.graphics.Rect((android.graphics.Rect)window.getClass().getMethod("getBounds").invoke(window));
        }
        boolean matches(ComponentName name,ComponentName canonical){
            return name!=null&&(name.equals(base)||canonical!=null&&canonical.equals(base))&&top!=null&&name.getPackageName().equals(top.getPackageName());
        }
    }
    private static final class Tasks {
        final Object service; final Method get; final Class<?> atm;
        final Context context;
        Tasks()throws Exception{this(null);}
        Tasks(Context context)throws Exception{
            this.context=context;
            Class<?> runtime=Class.forName("dalvik.system.VMRuntime");
            Object vm=runtime.getDeclaredMethod("getRuntime").invoke(null);
            runtime.getDeclaredMethod("setHiddenApiExemptions",String[].class).invoke(vm,(Object)new String[]{
                    "Landroid/os/ServiceManager;","Landroid/app/IActivityTaskManager","Landroid/app/TaskInfo;",
                    "Landroid/app/WindowConfiguration;","Landroid/app/ActivityOptions;","Landroid/content/res/Configuration;->windowConfiguration",
                    "Landroid/window/WindowContainerTransaction;","Landroid/window/WindowContainerToken;","Landroid/window/IWindowOrganizerController;"});
            atm=Class.forName("android.app.IActivityTaskManager");
            Object binder=Class.forName("android.os.ServiceManager").getMethod("getService",String.class)
                    .invoke(null,"activity_task");
            service=Class.forName("android.app.IActivityTaskManager$Stub").getMethod("asInterface",IBinder.class)
                    .invoke(null,binder);
            get=atm.getMethod("getTasks",int.class,boolean.class,boolean.class,int.class);
        }
        void front(Row row)throws Exception{
            if(row.token==null)throw new IllegalStateException("No original task token");
            Class<?> token=Class.forName("android.window.WindowContainerToken");
            Class<?> txClass=Class.forName("android.window.WindowContainerTransaction");
            Object tx=txClass.getConstructor().newInstance();
            txClass.getMethod("reorder",token,boolean.class).invoke(tx,row.token,true);
            Object organizer=atm.getMethod("getWindowOrganizerController").invoke(service);
            Class.forName("android.window.IWindowOrganizerController").getMethod("applyTransaction",txClass).invoke(organizer,tx);
        }
        private boolean allowedType(int type,boolean includeHome){return type==1||includeHome&&type==2;}
        List<Row> read(int user)throws Exception{return read(user,false);}
        List<Row> read(int user,boolean includeHome)throws Exception{
            List<?> list=(List<?>)get.invoke(service,MAX,false,false,0);
            if(list==null||list.size()>=MAX)return null;
            ArrayList<Row> out=new ArrayList<>();
            for(Object t:list){
                if(t==null)continue;
                Class<?> c=t.getClass();
                if(c.getField("userId").getInt(t)!=user||c.getField("displayId").getInt(t)!=0
                        ||!allowedType((Integer)c.getMethod("getActivityType").invoke(t),includeHome)
                        ||!c.getField("isRunning").getBoolean(t))continue;
                out.add(new Row(t,context));
            }
            return out;
        }
    }
}
