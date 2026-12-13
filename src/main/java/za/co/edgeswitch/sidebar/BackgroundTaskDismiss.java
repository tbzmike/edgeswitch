package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.os.IBinder;
import android.os.Process;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Fixed task removal limited to an explicitly selected package with hidden standard tasks. */
public final class BackgroundTaskDismiss {
    private static final String PREFIX="EDGE_CLOSE:";
    private BackgroundTaskDismiss(){}
    public static void main(String[] args){
        int uid=Process.myUid();
        if((uid!=0&&uid!=2000)||args.length!=2)return;
        try{System.out.println(PREFIX+close(args[1],Integer.parseInt(args[0])));}
        catch(RuntimeException unavailable){System.out.println(PREFIX+"-1");}
    }

    static int close(String pkg,int user){
        if(!RecentDismissPolicy.validPackage(pkg)||user<0||android.os.Build.VERSION.SDK_INT<35)return 0;
        int uid=Process.myUid();
        if(uid!=0&&uid!=2000)return -1;
        try{
            Class<?> runtime=Class.forName("dalvik.system.VMRuntime");
            Object vm=runtime.getDeclaredMethod("getRuntime").invoke(null);
            runtime.getDeclaredMethod("setHiddenApiExemptions",String[].class).invoke(vm,(Object)new String[]{
                "Landroid/os/ServiceManager;","Landroid/app/IActivityTaskManager",
                "Landroid/app/TaskInfo;","Landroid/app/ActivityManager$RunningTaskInfo;"});
            Class<?> atm=Class.forName("android.app.IActivityTaskManager");
            Object binder=Class.forName("android.os.ServiceManager").getMethod("getService",String.class)
                    .invoke(null,"activity_task");
            Object service=Class.forName("android.app.IActivityTaskManager$Stub")
                    .getMethod("asInterface",IBinder.class).invoke(null,binder);
            java.lang.reflect.Method list=atm.getMethod("getTasks",int.class,boolean.class,boolean.class,int.class);
            List<?> tasks=(List<?>)list.invoke(service,200,false,false,-1);
            if(tasks==null||tasks.size()>=200)return -1;
            List<Integer> eligible=targetIds(tasks,pkg,user);
            int removed=0;
            for(int id:eligible){
                if(Thread.currentThread().isInterrupted())break;
                // Inspect the exact task again immediately before requesting removal.
                List<?> now=(List<?>)list.invoke(service,200,false,false,-1);
                if(now==null||now.size()>=200||!targetIds(now,pkg,user).contains(id))break;
                if(Boolean.TRUE.equals(atm.getMethod("removeTask",int.class).invoke(service,id)))removed++;
            }
            return removed;
        }catch(Exception unavailable){return -1;}
    }
    private static List<Integer> targetIds(List<?> tasks,String pkg,int user)throws Exception{
        List<Integer> ids=new ArrayList<>();
        for(Object task:tasks){
            if(task==null)continue;
            Class<?> t=task.getClass();
            int owner=t.getField("userId").getInt(task);
            if(owner!=user)continue;
            String base=packageOf((ComponentName)t.getField("baseActivity").get(task));
            String top=packageOf((ComponentName)t.getField("topActivity").get(task));
            if(!pkg.equals(base)&&!pkg.equals(top))continue;
            boolean visible=t.getField("isVisible").getBoolean(task),focused=t.getField("isFocused").getBoolean(task);
            if(visible||focused)return java.util.Collections.emptyList();
            if(RecentDismissPolicy.eligible(owner,user,(Integer)t.getMethod("getActivityType").invoke(task),
                    t.getField("displayId").getInt(task),(Integer)t.getMethod("getWindowingMode").invoke(task),
                    t.getField("isRunning").getBoolean(task),visible,focused,base,top,pkg)){
                int id=t.getField("taskId").getInt(task);
                if(id>0)ids.add(id);
            }
        }
        return ids;
    }
    private static String packageOf(ComponentName name){return name==null?"":name.getPackageName();}
    private static String quote(String value){return "'"+value.replace("'","'\\''")+"'";}

    static int closeWithRoot(Context c,String pkg){
        if(!RecentTaskSnapshot.rootAllowed(c)||!RecentDismissPolicy.validPackage(pkg))return -1;
        File output=null;
        java.lang.Process process=null;
        try{
            output=File.createTempFile("edge-close-",".txt",c.getCacheDir());
            String command="exec /system/bin/env "+quote("CLASSPATH="+c.getApplicationInfo().sourceDir)
                    +" /system/bin/app_process /system/bin "+BackgroundTaskDismiss.class.getName()
                    +" "+(Process.myUid()/100000)+" "+quote(pkg);
            process=new ProcessBuilder("su","-c",command).redirectErrorStream(true).redirectOutput(output).start();
            if(!process.waitFor(6,TimeUnit.SECONDS)||process.exitValue()!=0||output.length()>8192)return -1;
            for(String line:new String(java.nio.file.Files.readAllBytes(output.toPath()),StandardCharsets.UTF_8).split("\\r?\\n"))
                if(line.startsWith(PREFIX))return Integer.parseInt(line.substring(PREFIX.length()));
        }catch(InterruptedException canceled){Thread.currentThread().interrupt();}
        catch(Exception unavailable){}
        finally{
            if(process!=null)process.destroyForcibly();
            if(output!=null)output.delete();
        }
        return -1;
    }
}
