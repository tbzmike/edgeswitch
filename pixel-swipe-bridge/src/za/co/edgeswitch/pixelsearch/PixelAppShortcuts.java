package za.co.edgeswitch.pixelsearch;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.LauncherApps;
import android.content.pm.ResolveInfo;
import android.content.pm.ShortcutInfo;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import android.os.UserHandle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Only the selected publisher's manifest/dynamic shortcuts, using the current Home role. */
final class PixelAppShortcuts {
    private static final String EDGE="za.co.edgeswitch.sidebar";
    private static final String QUERY=EDGE+".action.LIST_APP_SHORTCUTS";
    private static final String OPEN=EDGE+".action.OPEN_APP_SHORTCUT";
    private boolean registered;

    void attach(Activity activity) {
        if(registered || activity==null || activity.getDisplay()==null || activity.getDisplay().getDisplayId()!=0) return;
        IntentFilter filter=new IntentFilter(QUERY);
        filter.addAction(OPEN);
        activity.getApplicationContext().registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c,Intent request) {
                if (!SplitRequestGate.accepts(isOrderedBroadcast(),getSentFromPackage(),request.getLongExtra("issued",-1),
                        SystemClock.elapsedRealtime()) || !ready(c)) return;
                try {
                    String pkg=request.getStringExtra("publisher");
                    if(pkg==null || pkg.length()>255 || EDGE.equals(pkg) || c.getPackageName().equals(pkg)
                            || c.getPackageManager().getLaunchIntentForPackage(pkg)==null) return;
                    LauncherApps api=c.getSystemService(LauncherApps.class);
                    if(api==null || !api.hasShortcutHostPermission()) return;
                    UserHandle user=Process.myUserHandle();
                    LauncherApps.ShortcutQuery q=new LauncherApps.ShortcutQuery().setPackage(pkg)
                            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                                    | LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC);
                    if(OPEN.equals(request.getAction())) {
                        String id=request.getStringExtra("id");
                        if(id==null || id.isEmpty() || id.length()>512) return;
                        q.setShortcutIds(java.util.Collections.singletonList(id));
                        List<ShortcutInfo> result=api.getShortcuts(q,user);
                        if(result!=null) for(ShortcutInfo s:result) if(valid(s,pkg) && id.equals(s.getId())) {
                            api.startShortcut(s,null,null);
                            setResultCode(Activity.RESULT_OK);
                            break;
                        }
                    } else if(QUERY.equals(request.getAction())) {
                        List<ShortcutInfo> result=api.getShortcuts(q,user);
                        ArrayList<ShortcutInfo> live=new ArrayList<>();
                        if(result!=null) for(ShortcutInfo s:result) if(valid(s,pkg)) live.add(s);
                        live.sort(Comparator.comparingInt(ShortcutInfo::getRank).thenComparing(ShortcutInfo::getId));
                        ArrayList<String> ids=new ArrayList<>(), labels=new ArrayList<>();
                        for(ShortcutInfo s:live) {
                            if(ids.size()>=40) break;
                            String label=s.getShortLabel().toString().trim();
                            if(label.isEmpty()||ids.contains(s.getId())) continue;
                            ids.add(s.getId()); labels.add(label.substring(0,Math.min(label.length(),180)));
                        }
                        Bundle reply=new Bundle();
                        reply.putStringArrayList("ids",ids);
                        reply.putStringArrayList("labels",labels);
                        setResultExtras(reply);
                        setResultCode(Activity.RESULT_OK);
                    }
                } catch(RuntimeException unavailable) { /* Leave the local menu and launch unchanged. */ }
            }
        },filter,EDGE+".permission.APP_SHORTCUT_MENU",null,Context.RECEIVER_EXPORTED);
        registered=true;
    }

    private static boolean valid(ShortcutInfo s,String pkg) {
        return s!=null && pkg.equals(s.getPackage()) && s.isEnabled() && (s.isDeclaredInManifest()||s.isDynamic())
                && s.getShortLabel()!=null && s.getId()!=null && !s.getId().isEmpty() && s.getId().length()<=512;
    }

    private static boolean ready(Context c) {
        PowerManager power=c.getSystemService(PowerManager.class);
        KeyguardManager lock=c.getSystemService(KeyguardManager.class);
        if(power==null||!power.isInteractive()||lock==null||lock.isKeyguardLocked()) return false;
        ResolveInfo home=c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME),0);
        return home!=null && home.activityInfo!=null && c.getPackageName().equals(home.activityInfo.packageName);
    }
}
