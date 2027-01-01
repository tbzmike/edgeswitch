package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.os.Process;
import java.util.List;

/** Publisher shortcut metadata only, through Android's own checked launcher API.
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
}
