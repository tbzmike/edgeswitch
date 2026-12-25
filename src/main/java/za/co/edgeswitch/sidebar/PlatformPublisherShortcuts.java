package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.os.Process;
import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Exact publisher shortcut launches only, through Android's own checked launcher API.
 * The ADB shell has ACCESS_SHORTCUTS on Android 11–16. We never claim to be
 * the active launcher, start a private activity directly, or change Home. */
public final class PlatformPublisherShortcuts {
    private PlatformPublisherShortcuts(){}
    static boolean valid(String pkg,String id){
        return RecentDismissPolicy.validPackage(pkg)&&!"za.co.edgeswitch.sidebar".equals(pkg)
                &&id!=null&&!id.isEmpty()&&id.length()<=1024&&!id.matches("(?s).*[\\p{Cntrl}\\p{Zl}\\p{Zp}].*");
    }
    private static LauncherApps shellApps(Context context)throws android.content.pm.PackageManager.NameNotFoundException{
        if(Process.myUid()!=2000)return null;
        Context shell=context.createPackageContext("com.android.shell",0);
        if(shell.getApplicationInfo().uid!=Process.myUid())return null;
        LauncherApps apps=shell.getSystemService(LauncherApps.class);
        return apps!=null&&apps.hasShortcutHostPermission()?apps:null;
    }
    static String[] list(Context context,String pkg,int user){
        if(user!=0||Process.myUid()!=2000||pkg!=null&&!RecentDismissPolicy.validPackage(pkg))return null;
        try{
            LauncherApps apps=shellApps(context);
            if(apps==null)return null;
            android.os.UserHandle handle=Process.myUserHandle();
            LauncherApps.ShortcutQuery q=new LauncherApps.ShortcutQuery().setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST|LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC);
            if(pkg!=null)q.setPackage(pkg);
            List<ShortcutInfo> rows=apps.getShortcuts(q,handle);
            if(rows==null)return null;
            java.util.ArrayList<String> result=new java.util.ArrayList<>();
            int size=0;
            for(ShortcutInfo row:rows){
                if(!row.isEnabled()||!valid(row.getPackage(),row.getId())||!handle.equals(row.getUserHandle())
                        ||row.getShortLabel()==null||pkg!=null&&!pkg.equals(row.getPackage()))continue;
                String label=row.getShortLabel().toString();
                if(label.length()>160)label=label.substring(0,160);
                int next=row.getPackage().length()+row.getId().length()+label.length();
                if(size+next>120000||result.size()>=12288)break;
                size+=next;result.add(row.getPackage());result.add(row.getId());result.add(label);
            }
            return result.toArray(new String[0]);
        }catch(RuntimeException|android.content.pm.PackageManager.NameNotFoundException unavailable){return null;}
    }
    static boolean open(Context context,String pkg,String id,int user){
        if(!valid(pkg,id)||user!=0||Process.myUid()!=2000)return false;
        try{
            LauncherApps apps=shellApps(context);
            if(apps==null)return false;
            android.os.UserHandle handle=Process.myUserHandle();
            LauncherApps.ShortcutQuery q=new LauncherApps.ShortcutQuery().setPackage(pkg)
                    .setShortcutIds(Collections.singletonList(id)).setQueryFlags(
                            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                            |LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                            |LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            List<ShortcutInfo> rows=apps.getShortcuts(q,handle);
            if(rows!=null)for(ShortcutInfo row:rows){
                if(row.isEnabled()&&pkg.equals(row.getPackage())&&id.equals(row.getId())
                        &&handle.equals(row.getUserHandle())){
                    apps.startShortcut(row,null,null);
                    return true;
                }
            }
        }catch(RuntimeException|android.content.pm.PackageManager.NameNotFoundException unavailable){
            android.util.Log.i("EdgeShortcut","Publisher launcher API rejected or unavailable");
        }
        return false;
    }
    // A root-authorized one-shot subprocess permanently drops to the real
    // shell UID before asking Android. No root/foreign package identity spoofing.
    public static void main(String[] args){
        if(args.length!=2||Process.myUid()!=0||!valid(args[0],args[1]))System.exit(2);
        try{
            android.system.Os.setgid(2000);android.system.Os.setuid(2000);
            if(Process.myUid()!=2000)System.exit(2);
            Class<?> thread=Class.forName("android.app.ActivityThread");
            Object at=thread.getMethod("systemMain").invoke(null);
            Context context=(Context)thread.getMethod("getSystemContext").invoke(at);
            System.exit(open(context,args[0],args[1],0)?0:3);
        }catch(Exception|LinkageError unavailable){System.exit(3);}
    }
    private static String quote(String value){return "'"+value.replace("'","'\\''")+"'";}
    static boolean openWithRoot(Context c,String pkg,String id,boolean alreadyRoot)throws InterruptedException{
        if(!valid(pkg,id)||(!alreadyRoot&&Process.myUid()/100000!=0))return false;
        if(alreadyRoot&&Process.myUid()!=0)return false;
        if(!alreadyRoot&&!Ui.prefs(c).getBoolean(AppLaunch.ROOT_OPT_IN,false))return false;
        File log=null;java.lang.Process p=null;
        try{
            if(!alreadyRoot){
                log=File.createTempFile("edge-shortcut-",".log",c.getCacheDir());
                String command="exec /system/bin/env "+quote("CLASSPATH="+c.getApplicationInfo().sourceDir)
                        +" /system/bin/app_process /system/bin "+PlatformPublisherShortcuts.class.getName()
                        +" "+quote(pkg)+" "+quote(id);
                p=new ProcessBuilder("su","-c",command).redirectErrorStream(true).redirectOutput(log).start();
            }else{
                ProcessBuilder builder=new ProcessBuilder("/system/bin/app_process","/system/bin",
                        PlatformPublisherShortcuts.class.getName(),pkg,id);
                builder.environment().put("CLASSPATH",c.getApplicationInfo().sourceDir);
                p=builder.redirectErrorStream(true).redirectOutput(new File("/dev/null")).start();
            }
            return p.waitFor(8,TimeUnit.SECONDS)&&p.exitValue()==0;
        }catch(java.io.IOException unavailable){return false;}
        finally{if(p!=null)p.destroyForcibly();if(log!=null)log.delete();}
    }
}
