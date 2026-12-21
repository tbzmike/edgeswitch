package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.widget.TextView;

/** Local, one-time guidance. No permissions or services are started by this policy. */
final class GettingStarted {
    static final String STORE="edge_first_setup", SEEN="seen";
    static final String TIPS="quick_tips", HANDLE="handle_tip_seen", PANEL="panel_tip_seen";
    private GettingStarted(){}
    static SharedPreferences store(Context c){return c.getSharedPreferences(STORE,Context.MODE_PRIVATE);}
    static boolean fresh(long installed,long updated,boolean seen){
        return !seen&&installed>0&&installed==updated;
    }
    static void maybeOpen(Activity a){
        try{
            PackageInfo info=a.getPackageManager().getPackageInfo(a.getPackageName(),0);
            if(fresh(info.firstInstallTime,info.lastUpdateTime,store(a).getBoolean(SEEN,false)))
                a.startActivity(new Intent(a,GettingStartedActivity.class).putExtra("first",true));
        }catch(PackageManager.NameNotFoundException|RuntimeException ignored){/* Settings stays usable. */}
    }
    static boolean showTip(Context c,String tip){
        SharedPreferences p=store(c);
        return p.getBoolean(TIPS,false)&&!p.getBoolean(tip,false);
    }
    static void tipShown(Context c,String tip){store(c).edit().putBoolean(tip,true).apply();}
    static TextView tip(Context c,Ui.Palette colors,String title,String enabledText){
        TextView v=Ui.action(c,title+"\n"+enabledText,false,colors);
        v.setContentDescription(title+". "+enabledText+" Tap to dismiss tip.");
        v.setOnClickListener(x->v.setVisibility(android.view.View.GONE));
        return v;
    }
}
