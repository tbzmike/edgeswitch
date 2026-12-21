package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Device-local, opt-in handle exclusion list. No foreground package history is saved. */
final class HandleHiddenApps {
    static final String KEY="handle_hidden_apps";
    static final String LABEL="Hide handle in selected apps";

    static Set<String> selected(Context c) {
        return decode(Ui.prefs(c).getString(KEY,""),c.getPackageName());
    }

    static Set<String> decode(String raw,String self) {
        Set<String> result=new LinkedHashSet<>();
        for(String name:raw.split("\\n")){
            if(!name.equals(self)&&name.matches("[a-zA-Z_][a-zA-Z_0-9]*(\\.[a-zA-Z_][a-zA-Z_0-9]*)*"))
                result.add(name);
        }
        return result;
    }

    static void show(Activity a) {
        boolean allowed=ForegroundEnableService.enabled(a);
        AlertDialog.Builder d=new AlertDialog.Builder(a).setTitle(LABEL)
                .setMessage("The handle disappears in the apps you choose and returns when you switch away. "
                        +"When the list is active, EdgeSwitch uses its Accessibility service to recognize app windows "
                        +"by package and activity name. It does not read screen content or save a history."
                        +(allowed?"":"\n\nTurn on EdgeSwitch app-launch rules in Android Accessibility settings to use this feature."))
                .setNegativeButton("Cancel",null).setPositiveButton("Choose apps",(dialog,which)->choose(a));
        if(!allowed)d.setNeutralButton("Accessibility settings",(dialog,which)->{
            try{a.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
            catch(RuntimeException ignored){/* Settings not available on this build. */}
        });
        d.show();
    }

    private static void choose(Activity a) {
        PackageManager pm=a.getPackageManager();
        Set<String> selected=selected(a);
        Map<String,String> appLabels=new TreeMap<>();
        for(ResolveInfo row:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                AppLaunch.MATCH_INACTIVE)){
            if(row.activityInfo==null||row.activityInfo.packageName.equals(a.getPackageName()))continue;
            CharSequence name=row.activityInfo.applicationInfo.loadLabel(pm);
            appLabels.put(row.activityInfo.packageName,name==null?row.activityInfo.packageName:name.toString());
        }
        for(String pkg:selected)appLabels.putIfAbsent(pkg,pkg);
        List<Map.Entry<String,String>> rows=new ArrayList<>(appLabels.entrySet());
        rows.sort(Comparator.comparing((Map.Entry<String,String> row)->row.getValue().toLowerCase(Locale.ROOT))
                .thenComparing(Map.Entry::getKey));
        boolean[] checked=new boolean[rows.size()];
        CharSequence[] titles=new CharSequence[rows.size()];
        for(int i=0;i<rows.size();i++){
            Map.Entry<String,String> row=rows.get(i);
            checked[i]=selected.contains(row.getKey());
            titles[i]=row.getValue().equals(row.getKey())?row.getKey():row.getValue()+"\n"+row.getKey();
        }
        new AlertDialog.Builder(a).setTitle(LABEL)
                .setMultiChoiceItems(titles,checked,(dialog,which,mark)->checked[which]=mark)
                .setNegativeButton("Cancel",null)
                .setNeutralButton("Clear list",(dialog,which)->Ui.prefs(a).edit().remove(KEY).apply())
                .setPositiveButton("Save",(dialog,which)->{
                    Set<String> next=new LinkedHashSet<>();
                    for(int i=0;i<rows.size();i++)if(checked[i])next.add(rows.get(i).getKey());
                    Ui.prefs(a).edit().putString(KEY,String.join("\n",next)).apply();
                }).show();
    }

    private HandleHiddenApps(){}
}
