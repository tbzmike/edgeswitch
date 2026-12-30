package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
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

    static int open(ComponentName first,ComponentName second,int user) {
        if(android.os.Build.VERSION.SDK_INT<35||android.os.Build.VERSION.SDK_INT>36
                ||Process.myUid()!=2000||user!=0||!valid(first,second))return UNAVAILABLE;
        try{
            Tasks atm=new Tasks();
            boolean systemUi=exportsSplit(run(2400,"/system/bin/dumpsys","activity","service","SystemUIService","WMShell","help"));
            if(!systemUi&&!exportsSplit(run(1400,"/system/bin/cmd","window","shell","help")))return UNAVAILABLE;
            List<Row> before=atm.read(user);
            if(before==null||activeSplit(before))return UNAVAILABLE;
            if(!launch(first))return FAILED;
            Row one=waitTop(atm,user,first,1650);
            if(one==null||!one.resizable)return FAILED;
            if(!launch(second))return FAILED;
            Row two=waitTop(atm,user,second,1650);
            if(two==null||!two.resizable||one.id==two.id)return FAILED;
            // Android can report the next task focused before the previous task has
            // finished its fullscreen exit animation. Recheck only during this user action.
            boolean settled=false;
            long settleDeadline=SystemClock.elapsedRealtime()+1800;
            while(SystemClock.elapsedRealtime()<settleDeadline&&!Thread.currentThread().isInterrupted()){
                List<Row> current=atm.read(user);
                if(current==null||activeSplit(current))return FAILED;
                Row firstNow=find(current,one.id,first), secondNow=find(current,two.id,second);
                if(firstNow==null||secondNow==null||firstNow.mode!=1||secondNow.mode!=1)return FAILED;
                if(secondNow.focused&&secondNow.visible&&!firstNow.visible){settled=true;break;}
                Thread.sleep(65);
            }
            if(!settled)return FAILED;
            String id=Integer.toString(one.id);
            String result=systemUi
                    ?run(2700,"/system/bin/dumpsys","activity","service","SystemUIService","WMShell",
                         "splitscreen","moveToSideStage",id,"0")
                    :run(2300,"/system/bin/cmd","window","shell","splitscreen","moveToSideStage",id,"0");
            if(result==null)return FAILED;
            long deadline=SystemClock.elapsedRealtime()+2000;
            while(SystemClock.elapsedRealtime()<deadline&&!Thread.currentThread().isInterrupted()){
                List<Row> tasks=atm.read(user);
                Row a=find(tasks,one.id,first), b=find(tasks,two.id,second);
                if(a!=null&&b!=null&&split(a.mode)&&split(b.mode)&&a.visible&&b.visible
                        && !a.bounds.isEmpty()&&!b.bounds.isEmpty()&&!android.graphics.Rect.intersects(a.bounds,b.bounds))
                    return OPEN;
                Thread.sleep(90);
            }
        }catch(InterruptedException canceled){Thread.currentThread().interrupt();}
        catch(Exception unavailable){}
        return FAILED;
    }

    static int openPopup(ComponentName app,int user){
        if(android.os.Build.VERSION.SDK_INT<35||android.os.Build.VERSION.SDK_INT>36||Process.myUid()!=2000
                ||user!=0||app==null||!RecentDismissPolicy.validPackage(app.getPackageName())
                ||!app.getClassName().matches("[A-Za-z0-9_.$]{1,255}"))return UNAVAILABLE;
        try{
            Tasks atm=new Tasks();
            List<Row> before=atm.read(user);
            if(before==null||activeSplit(before))return UNAVAILABLE;
            Row old=find(before,-1,app);
            if(old!=null&&old.visible&&old.mode==5)return OPEN;
            String out=run(2600,"/system/bin/am","start","--user","0","--display","0",
                    "--windowingMode","5","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER",
                    "-n",app.flattenToString());
            if(out==null||!fr.neamar.kiss.utils.FreeformLaunchCommand.accepted(out))return UNAVAILABLE;
            long deadline=SystemClock.elapsedRealtime()+2800;
            while(SystemClock.elapsedRealtime()<deadline){
                Row task=find(atm.read(user),-1,app);
                if(task!=null&&task.visible&&task.mode==5&&!task.bounds.isEmpty())return OPEN;
                Thread.sleep(90);
            }
            // The firmware can ignore the launch option and open fullscreen.
            return FAILED;
        }catch(InterruptedException canceled){Thread.currentThread().interrupt();}
        catch(Exception unavailable){}
        return UNAVAILABLE;
    }

    /** Narrow task metadata; no URL, URI, extras, title, or screen content crosses this bridge. */
    static String[] captureOrigin(int user,int chooserTask,boolean external){
        if(!eligibleUser(user))return rejected("Authorized shell split access unavailable");
        try{
            Tasks tasks=new Tasks();
            List<Row> rows=tasks.read(user);
            if(rows==null)return rejected("Android task information unavailable");
            if(activeSplit(rows))return rejected("Already in split screen; close it before starting another pair");
            Row own=null;
            for(Row row:rows)if(row.id==chooserTask&&owner(row.top))own=row;
            ChooserOriginRecord caller=null;
            if(external){
                if(own==null||!own.visible)return rejected("Waiting for the incoming chooser task");
                // Referrer extras describe web pages and can be set by callers.
                // Android's actual activity record, not the URL/referrer, supplies provenance.
                caller=recordedCaller(own,user);
                if(caller==null||!validOriginPackage(caller.pkg))
                    return rejected("Android did not identify the original app");
                rows=tasks.read(user);
                if(rows==null||activeSplit(rows))return rejected("Original task changed");
                own=null;
                for(Row row:rows)if(row.id==chooserTask&&owner(row.top))own=row;
                if(own==null)return rejected("Original chooser task changed");
            }
            if(own!=null&&own.base!=null&&!owner(own.base)&&own.mode==1&&own.resizable&&own.visible
                    &&caller!=null&&caller.pkg.equals(own.base.getPackageName())
                    &&(caller.sourceTask<0||caller.sourceTask==own.id))
                return origin(own,caller.pkg,true);
            Row candidate=null;
            boolean callerPresent=false,notResizable=false;
            for(Row row:rows){
                if(row.id==chooserTask||row.top==null||row.base==null||!validOriginPackage(row.top.getPackageName()))continue;
                if(caller!=null&&(!caller.pkg.equals(row.top.getPackageName())
                        ||row.topUid>=0&&caller.uid!=row.topUid
                        ||caller.sourceTask>=0&&caller.sourceTask!=row.id))continue;
                if(chooserTask<0&&!row.focused)continue;
                callerPresent=true;
                if(row.mode!=1||!row.visible)continue;
                if(!row.resizable){notResizable=true;continue;}
                if(candidate!=null)return rejected("More than one possible original task");
                candidate=row;
            }
            if(candidate!=null)return origin(candidate,candidate.top.getPackageName(),false);
            return rejected(notResizable?"Android marks the original app as not resizable":
                    callerPresent?"Original app is not a visible fullscreen task":"Original app task is unavailable");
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
                &&Process.myUid()==2000&&user==0;
    }
    private static boolean owner(ComponentName c){return c!=null&&"za.co.edgeswitch.sidebar".equals(c.getPackageName());}
    static boolean exactTarget(String pkg){return validOriginPackage(pkg);}
    private static boolean validOriginPackage(String pkg){
        return RecentDismissPolicy.validPackage(pkg)&&!"android".equals(pkg)
                &&!"com.android.systemui".equals(pkg)&&!"za.co.edgeswitch.sidebar".equals(pkg)
                &&!"com.android.settings".equals(pkg)&&!pkg.endsWith(".launcher")&&!pkg.endsWith(".nexuslauncher");
    }
    private static String[] origin(Row row,String pkg,boolean inside){
        return new String[]{Integer.toString(row.id),pkg,row.base.flattenToString(),inside?"1":"0"};
    }
    private static Row source(List<Row> rows,String[] origin,boolean before){
        if(rows==null||origin==null||origin.length!=4)return null;
        int id;
        try{id=Integer.parseInt(origin[0]);}catch(NumberFormatException invalid){return null;}
        ComponentName base=ComponentName.unflattenFromString(origin[2]);
        if(id<=0||base==null||!validOriginPackage(origin[1])||!("0".equals(origin[3])||"1".equals(origin[3])))return null;
        Row match=null;
        for(Row r:rows)if(r.id==id&&base.equals(r.base)&&r.mode==1&&r.resizable&&r.top!=null){
            boolean verified=origin[1].equals(r.top.getPackageName());
            if(!verified&&before&&"1".equals(origin[3]))verified=owner(r.top)&&origin[1].equals(r.base.getPackageName());
            if(verified)match=r;
        }
        return match;
    }
    static boolean validateOrigin(int user,String[] origin){
        if(!eligibleUser(user))return false;
        try{List<Row> rows=new Tasks().read(user);Row r=source(rows,origin,true);return rows!=null&&!activeSplit(rows)&&r!=null&&r.visible;}
        catch(Exception unavailable){return false;}
    }
    private static Row exactForeground(List<Row> tasks,ComponentName selected,int except){
        if(tasks==null||selected==null)return null;
        Row found=null;
        for(Row t:tasks)if(t.id!=except&&t.focused&&t.visible&&t.top!=null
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
    static int completeExact(int user,String[] origin,ComponentName selected,boolean splitRequest){
        if(!eligibleUser(user)||selected==null||!validOriginPackage(selected.getPackageName()))return UNAVAILABLE;
        if(splitRequest&&origin==null||origin!=null&&(origin.length!=4||selected.getPackageName().equals(origin[1])))return UNAVAILABLE;
        try{
            Tasks atm=new Tasks();
            boolean systemUi=false;
            if(splitRequest){
                systemUi=exportsSplit(run(2400,"/system/bin/dumpsys","activity","service","SystemUIService","WMShell","help"));
                if(!systemUi&&!exportsSplit(run(1400,"/system/bin/cmd","window","shell","help")))return UNAVAILABLE;
            }
            int except=origin!=null?Integer.parseInt(origin[0]):-1;
            Row target=null,from=null;
            long until=SystemClock.elapsedRealtime()+4500L;
            while(SystemClock.elapsedRealtime()<until&&!Thread.currentThread().isInterrupted()){
                List<Row> tasks=atm.read(user);
                if(tasks==null||activeSplit(tasks))return UNAVAILABLE;
                target=exactForeground(tasks,selected,except);
                from=splitRequest?source(tasks,origin,false):null;
                if(target!=null&&(!splitRequest||from!=null&&!from.visible))break;
                target=null;
                Thread.sleep(80);
            }
            if(target==null)return FAILED;
            if(!splitRequest){
                if(target.mode==5&&!target.bounds.isEmpty())return OPEN;
                if(!target.resizable)return restorePopupOrigin(atm,user,origin,selected,target)?POPUP_RETURNED:TARGET_NOT_RESIZABLE;
                if(target.mode!=1||target.token==null||target.bounds.isEmpty())return FAILED;
                // Only the already launched, actual foreground task is moved.
                android.graphics.Rect full=target.bounds;
                int width=Math.max(1,(full.width()*72)/100),height=Math.max(1,(full.height()*72)/100);
                android.graphics.Rect wanted=new android.graphics.Rect(full.centerX()-width/2,full.centerY()-height/2,
                        full.centerX()+width/2,full.centerY()+height/2);
                try{atm.popup(target,wanted);}catch(Exception ignored){}
                if(waitPopup(atm,user,target,selected,full,1200L))return OPEN;
                // Some Shell implementations leave the task fullscreen when a
                // bare WCT changes mode. Request one coordinated transition of
                // the exact same task (never launch the VIEW a second time).
                Row current=exactForeground(atm.read(user),selected,except);
                if(current!=null&&current.id==target.id&&current.mode==1&&current.resizable){
                    try{atm.popupTransition(current,wanted);}catch(Exception ignored){}
                    if(waitPopup(atm,user,target,selected,full,2500L))return OPEN;
                }
                return restorePopupOrigin(atm,user,origin,selected,target)?POPUP_RETURNED:FAILED;
            }
            if(from==null||target.mode!=1||!target.resizable||from.id==target.id)return FAILED;
            String id=Integer.toString(from.id);
            String answer=systemUi?run(2700,"/system/bin/dumpsys","activity","service","SystemUIService","WMShell",
                    "splitscreen","moveToSideStage",id,"0"):
                    run(2300,"/system/bin/cmd","window","shell","splitscreen","moveToSideStage",id,"0");
            if(answer==null)return FAILED;
            long deadline=SystemClock.elapsedRealtime()+2800L;
            while(SystemClock.elapsedRealtime()<deadline){
                List<Row> after=atm.read(user);if(after==null)return FAILED;
                Row a=null,b=null;
                for(Row row:after){
                    if(row.id==from.id&&row.top!=null&&origin[1].equals(row.top.getPackageName()))a=row;
                    if(row.id==target.id&&row.top!=null&&selected.getPackageName().equals(row.top.getPackageName()))b=row;
                }
                if(a!=null&&b!=null&&split(a.mode)&&split(b.mode)&&a.visible&&b.visible
                        &&!a.bounds.isEmpty()&&!b.bounds.isEmpty()&&!android.graphics.Rect.intersects(a.bounds,b.bounds))return OPEN;
                Thread.sleep(90);
            }
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
        catch(Exception unavailable){android.util.Log.w("EdgeSwitchWindow","Exact window request unavailable: "+unavailable.getClass().getSimpleName());}
        return FAILED;
    }

    private static boolean waitPopup(Tasks atm,int user,Row target,ComponentName selected,android.graphics.Rect full,long ms)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+ms;
        while(SystemClock.elapsedRealtime()<deadline&&!Thread.currentThread().isInterrupted()){
            List<Row> rows=atm.read(user);
            if(rows==null)return false;
            for(Row t:rows)if(t.id==target.id&&t.mode==5&&t.visible&&!t.bounds.isEmpty()
                    &&t.bounds.width()<full.width()&&t.bounds.height()<full.height()
                    &&t.top!=null&&selected.getPackageName().equals(t.top.getPackageName()))return true;
            Thread.sleep(85);
        }
        return false;
    }
    private static boolean restorePopupOrigin(Tasks atm,int user,String[] origin,ComponentName selected,Row target)throws Exception{
        // A failed floating request must not drag the user away from a page
        // they subsequently chose. Return only while the failed exact target
        // remains focused and the original task identity still matches.
        if(origin==null)return false;
        List<Row> rows=atm.read(user);
        if(rows==null||activeSplit(rows))return false;
        Row current=exactForeground(rows,selected,-1),from=source(rows,origin,false);
        if(current==null||current.id!=target.id||current.mode!=1||from==null||from.id==current.id)return false;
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
        if(android.os.Build.VERSION.SDK_INT<35||android.os.Build.VERSION.SDK_INT>36
                ||Process.myUid()!=2000||user!=0)return 0;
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
    private static Row find(List<Row> tasks,int id,ComponentName target){
        if(tasks!=null)for(Row t:tasks)if((id<0||id==t.id)&&t.matches(target))return t;
        return null;
    }
    private static Row waitTop(Tasks atm,int user,ComponentName name,long ms)throws Exception{
        long until=SystemClock.elapsedRealtime()+ms;
        while(SystemClock.elapsedRealtime()<until){
            Row r=find(atm.read(user),-1,name);
            if(r!=null&&r.mode==1&&r.focused&&r.visible)return r;
            Thread.sleep(65);
        }
        return null;
    }
    private static boolean launch(ComponentName target)throws InterruptedException{
        String output=run(2500,"/system/bin/am","start","--user","0","-f","0x10200000",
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
        Row(Object t)throws Exception{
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
            topUid=uid;
            focused=c.getField("isFocused").getBoolean(t);
            visible=c.getField("isVisible").getBoolean(t);
            resizable=c.getField("supportsMultiWindow").getBoolean(t);
            android.content.res.Configuration config=(android.content.res.Configuration)c.getField("configuration").get(t);
            Object window=config.getClass().getField("windowConfiguration").get(config);
            bounds=new android.graphics.Rect((android.graphics.Rect)window.getClass().getMethod("getBounds").invoke(window));
        }
        boolean matches(ComponentName name){
            return name.equals(base)&&top!=null&&name.getPackageName().equals(top.getPackageName());
        }
    }
    private static final class Tasks {
        final Object service; final Method get; final Class<?> atm;
        Tasks()throws Exception{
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
        void popup(Row row,android.graphics.Rect bounds)throws Exception{
            Class<?> token=Class.forName("android.window.WindowContainerToken");
            Class<?> txClass=Class.forName("android.window.WindowContainerTransaction");
            Object tx=txClass.getConstructor().newInstance();
            txClass.getMethod("setWindowingMode",token,int.class).invoke(tx,row.token,5);
            txClass.getMethod("setBounds",token,android.graphics.Rect.class).invoke(tx,row.token,bounds);
            Object organizer=atm.getMethod("getWindowOrganizerController").invoke(service);
            Class.forName("android.window.IWindowOrganizerController").getMethod("applyTransaction",txClass).invoke(organizer,tx);
        }
        void popupTransition(Row row,android.graphics.Rect bounds)throws Exception{
            Class<?> token=Class.forName("android.window.WindowContainerToken");
            Class<?> txClass=Class.forName("android.window.WindowContainerTransaction");
            Object tx=txClass.getConstructor().newInstance();
            txClass.getMethod("setWindowingMode",token,int.class).invoke(tx,row.token,5);
            txClass.getMethod("setBounds",token,android.graphics.Rect.class).invoke(tx,row.token,bounds);
            android.app.ActivityOptions options=android.app.ActivityOptions.makeBasic();
            options.setLaunchDisplayId(0);
            options.setLaunchBounds(bounds);
            android.app.ActivityOptions.class.getMethod("setLaunchWindowingMode",int.class).invoke(options,5);
            txClass.getMethod("startTask",int.class,android.os.Bundle.class).invoke(tx,row.id,options.toBundle());
            Object organizer=atm.getMethod("getWindowOrganizerController").invoke(service);
            Class.forName("android.window.IWindowOrganizerController").getMethod("startNewTransition",int.class,txClass)
                    .invoke(organizer,3,tx);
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
        List<Row> read(int user)throws Exception{
            List<?> list=(List<?>)get.invoke(service,MAX,false,false,0);
            if(list==null||list.size()>=MAX)return null;
            ArrayList<Row> out=new ArrayList<>();
            for(Object t:list){
                if(t==null)continue;
                Class<?> c=t.getClass();
                if(c.getField("userId").getInt(t)!=user||c.getField("displayId").getInt(t)!=0
                        ||(Integer)c.getMethod("getActivityType").invoke(t)!=1
                        ||!c.getField("isRunning").getBoolean(t))continue;
                out.add(new Row(t));
            }
            return out;
        }
    }
}
