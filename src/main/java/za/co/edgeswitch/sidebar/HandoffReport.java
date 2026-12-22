package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.text.format.DateUtils;

/** One local result; never accepts a URI, share, draft, label from the sender, or attachment. */
final class HandoffReport {
    enum Kind {
        WEB("Web link"), EMAIL("Email link"), SHARE("Android Share"), FILE("Android Open with");
        final String label;
        Kind(String label){this.label=label;}
    }
    enum Outcome {
        CHOOSER("EdgeSwitch showed the app picker."),
        NO_MATCH("No compatible app was found."),
        WAITING("Waiting for the app or its configured helpers to be enabled."),
        OPENED("EdgeSwitch handed the request to Android."),
        ENABLE_FAILED("The selected app could not be enabled. Check your freezer method."),
        SHIZUKU_UNAVAILABLE("Shizuku wasn’t ready. Start or authorize it, then retry."),
        HELPER_BLOCKED("A configured helper app could not be enabled. Check Enable rules for details."),
        UNAVAILABLE("The request or selected app is no longer available."),
        CANCELED("The handoff didn’t complete.");
        final String message;
        Outcome(String message){this.message=message;}
    }
    private static final String OUTCOME="handoff_outcome";
    private HandoffReport(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("last_handoff_result",0);}
    static String packageFor(String flattened){
        ComponentName c=flattened==null?null:ComponentName.unflattenFromString(flattened);
        return c==null?null:c.getPackageName();
    }
    static void record(Context c,Kind kind,Outcome result,String pkg,boolean frozen){
        SharedPreferences.Editor edit=prefs(c).edit().putString("kind",kind.name()).putString("outcome",result.name())
                .putString("package",pkg!=null&&pkg.length()<=255&&pkg.matches("[a-zA-Z0-9_.]+")?pkg:null)
                .putBoolean("frozen",frozen).putLong("time",System.currentTimeMillis());
        if(kind!=Kind.WEB||result!=Outcome.OPENED)edit.remove("delivery").remove("activity");
        edit.apply();
    }
    // Only local route metadata: no URLs, message IDs, account names, or payloads.
    static void webDelivery(Context c,ComponentName target,String mode){
        if(target==null)return;
        String activity=target.getClassName();
        if(activity.length()>255||!activity.matches("[a-zA-Z0-9_.$]+"))activity=null;
        prefs(c).edit().putString("delivery",mode).putString("activity",activity).apply();
    }
    static Intent resultData(Outcome outcome){return new Intent().putExtra(OUTCOME,outcome.name());}
    static Outcome result(int result,Intent data){
        if(result==Activity.RESULT_OK)return Outcome.OPENED;
        String signal=data==null?null:data.getStringExtra(OUTCOME);
        for(Outcome outcome:new Outcome[]{Outcome.ENABLE_FAILED,Outcome.SHIZUKU_UNAVAILABLE,Outcome.HELPER_BLOCKED,Outcome.UNAVAILABLE})
            if(outcome.name().equals(signal))return outcome;
        return Outcome.CANCELED;
    }
    static void saveOutcome(android.os.Bundle state,Outcome outcome){
        if(outcome!=null)state.putString(OUTCOME,outcome.name());
    }
    static Outcome savedOutcome(android.os.Bundle state){
        if(state==null)return null;
        try{return Outcome.valueOf(state.getString(OUTCOME,""));}
        catch(IllegalArgumentException invalid){return null;}
    }
    private static final String RECOVERY_VIEW="handoff_recovery";
    static void removeRecovery(android.widget.LinearLayout rows){
        android.view.View prior=rows.findViewWithTag(RECOVERY_VIEW);
        if(prior!=null)rows.removeView(prior);
    }
    static void recovery(Activity activity,android.widget.LinearLayout rows,Ui.Palette colors,
                         Outcome outcome,Runnable retry,boolean other){
        removeRecovery(rows);
        android.widget.LinearLayout strip=new android.widget.LinearLayout(activity);
        strip.setTag(RECOVERY_VIEW);
        strip.setOrientation(android.widget.LinearLayout.VERTICAL);
        Ui.place(activity,strip,Ui.label(activity,outcome.message,14,colors.sub),4);
        if(retry!=null){
            android.widget.TextView again=Ui.action(activity,"Retry",true,colors);
            again.setOnClickListener(v->{rows.removeView(strip);retry.run();});
            Ui.place(activity,strip,again,6);
        }
        if(other){
            android.widget.TextView choose=Ui.action(activity,"Choose another app",false,colors);
            choose.setOnClickListener(v->rows.removeView(strip));
            Ui.place(activity,strip,choose,6);
        }
        rows.addView(strip,Math.min(rows.getChildCount(),2));
    }
    static void show(Activity activity){
        SharedPreferences p=prefs(activity);
        String value="No handoff recorded yet.";
        try{
            Kind kind=Kind.valueOf(p.getString("kind",""));
            Outcome outcome=Outcome.valueOf(p.getString("outcome",""));
            String pkg=p.getString("package",null),label=pkg;
            if(pkg!=null)try{
                android.content.pm.PackageManager pm=activity.getPackageManager();
                label=pm.getApplicationLabel(pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE)).toString();
            }catch(android.content.pm.PackageManager.NameNotFoundException|RuntimeException unavailable){}
            value=kind.label+" · "+DateUtils.getRelativeTimeSpanString(p.getLong("time",0),
                    System.currentTimeMillis(),DateUtils.MINUTE_IN_MILLIS)
                    +(label==null?"":"\n"+label+(p.getBoolean("frozen",false)?" · Was frozen":""))
                    +"\n\n"+outcome.message;
            if(kind==Kind.WEB&&outcome==Outcome.OPENED){
                String delivery=p.getString("delivery",null),target=p.getString("activity",null);
                if(delivery!=null)value+="\n\nDelivery: "+delivery;
                if(target!=null)value+="\nActivity: "+target;
            }
        }catch(IllegalArgumentException unavailable){}
        new AlertDialog.Builder(activity).setTitle("Last handoff").setMessage(value)
                .setNeutralButton("Clear result",(dialog,which)->p.edit().clear().apply())
                .setPositiveButton("Done",null).show();
    }
}
