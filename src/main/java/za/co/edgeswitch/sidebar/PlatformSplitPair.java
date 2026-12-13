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
    static final int UNAVAILABLE=0, OPEN=1, FAILED=2;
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
        final int id,mode;
        final ComponentName base,top;
        final boolean focused,visible,resizable;
        final android.graphics.Rect bounds;
        Row(Object t)throws Exception{
            Class<?> c=t.getClass();
            id=c.getField("taskId").getInt(t);
            mode=(Integer)c.getMethod("getWindowingMode").invoke(t);
            base=(ComponentName)c.getField("baseActivity").get(t);
            top=(ComponentName)c.getField("topActivity").get(t);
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
        final Object service; final Method get;
        Tasks()throws Exception{
            Class<?> runtime=Class.forName("dalvik.system.VMRuntime");
            Object vm=runtime.getDeclaredMethod("getRuntime").invoke(null);
            runtime.getDeclaredMethod("setHiddenApiExemptions",String[].class).invoke(vm,(Object)new String[]{
                    "Landroid/os/ServiceManager;","Landroid/app/IActivityTaskManager","Landroid/app/TaskInfo;",
                    "Landroid/app/WindowConfiguration;","Landroid/content/res/Configuration;->windowConfiguration"});
            Class<?> atm=Class.forName("android.app.IActivityTaskManager");
            Object binder=Class.forName("android.os.ServiceManager").getMethod("getService",String.class)
                    .invoke(null,"activity_task");
            service=Class.forName("android.app.IActivityTaskManager$Stub").getMethod("asInterface",IBinder.class)
                    .invoke(null,binder);
            get=atm.getMethod("getTasks",int.class,boolean.class,boolean.class,int.class);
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
