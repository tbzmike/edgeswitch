package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.format.DateFormat;
import org.json.JSONObject;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.Collections;

/** One last-run record. No task queries, notification text or package reads. */
final class FreezeRunReport {
    static final String KEY="last_freeze_decisions";

    enum Decision {
        NOT_CHECKED("Auto Freeze stopped before checking this app."),
        FOREGROUND("Protected as a foreground or live recent app."),
        NOTIFICATION("Protected by an active notification."),
        CHARGING("Charging protection was on."),
        MEDIA("Media playback was active."),
        CALL("A call or communication session was active."),
        WINDOWS("An EdgeSwitch floating window was open."),
        FOREGROUND_UNKNOWN("Could not verify the foreground app. Check Usage Access."),
        RECENTS_UNKNOWN("Could not verify Live Recents. Check its access settings."),
        NOTIFICATION_UNKNOWN("Could not check active notifications. Check Freezer access."),
        STATE_UNKNOWN("Could not verify the phone’s current state."),
        PROTECTED_PROVIDER("Protected privilege provider; Freezer will not disable it."),
        ACCESS_UNAVAILABLE("Freeze provider disconnected or was not ready."),
        PROTECTED_SYSTEM("Protected system app, phone/emergency/SMS role, active launcher, keyboard or admin."),
        SYSTEM_SCREEN_LOCK_REQUIRED("System Auto Freeze requires a secure screen lock."),
        SYSTEM_PROVIDER_UNSUPPORTED("The selected provider cannot automatically freeze system apps."),
        PACKAGE_REJECTED("Android or the selected freezer provider rejected this package change."),
        PACKAGE_CHANGE_PENDING("Android accepted the command but has not published the requested package state; no duplicate operation was sent."),
        PACKAGE_OUTCOME_UNKNOWN("The provider response was interrupted or uncertain and package state could not be confirmed; no duplicate operation was sent."),
        PAUSED("Auto Freeze was paused for this app."),
        BLUETOOTH("Protected by a connected Bluetooth device’s enable rule."),
        SESSION("Protected by an active Use once session."),
        MAINTENANCE("Google cache maintenance is enabled; this app was not auto-disabled."),
        ALREADY_FROZEN("The app was already frozen."),
        NOT_ELIGIBLE("It was no longer selected or available for Auto Freeze."),
        FROZEN("Auto Freeze confirmed that this app was frozen."),
        FAILED("The app’s frozen state could not be confirmed. Check Freezer access.");

        final String text;
        Decision(String text){this.text=text;}
    }

    static final class Run {
        private final long when=System.currentTimeMillis(),clearToken;
        private final Map<String,Decision> choices=new LinkedHashMap<>();
        private final Set<String> keepAliveTargets;
        private final boolean general;

        Run(Context c,Iterable<String> packages) {
            clearToken=Ui.prefs(c).getLong(FreezeControls.CLEAR_REASONS,0);
            general=FreezeControls.reasonsEnabled(c);
            Set<String> selected;
            try{selected=AccessibilityKeepAlive.selectedPackages(c);}catch(RuntimeException unavailable){selected=Collections.emptySet();}
            keepAliveTargets=selected;
            for(String pkg:packages){
                if(general||keepAliveTargets.contains(pkg))choices.put(pkg,Decision.NOT_CHECKED);
            }
        }

        void pending(Iterable<String> packages){
            if(choices.isEmpty())return;
            for(String pkg:packages)if(general||keepAliveTargets.contains(pkg))choices.put(pkg,Decision.NOT_CHECKED);
        }

        void record(String pkg,Decision result){
            if(choices.containsKey(pkg))choices.put(pkg,result);
        }

        void blockRemaining(Decision reason){
            if(reason==null)return;
            choices.replaceAll((pkg,result)->result==Decision.NOT_CHECKED?reason:result);
        }

        void save(Context c){
            synchronized(FreezeRunReport.class){saveLocked(c);}
        }
        private void saveLocked(Context c){
            for(String pkg:keepAliveTargets){
                Decision decision=choices.get(pkg);
                if(decision!=null)AccessibilityKeepAlive.recordFreeze(c,pkg,false,decision.text);
            }
            if(!general||choices.isEmpty()||!FreezeControls.reasonsEnabled(c)
                    ||clearToken!=Ui.prefs(c).getLong(FreezeControls.CLEAR_REASONS,0))return;
            try{
                JSONObject data=new JSONObject(), items=new JSONObject();
                for(Map.Entry<String,Decision> row:choices.entrySet())
                    items.put(row.getKey(),row.getValue().name());
                data.put("at",when);
                data.put("apps",items);
                AutoFreeze.prefs(c).edit().putString(KEY,data.toString()).apply();
            }catch(org.json.JSONException ignored){/* No effect on Auto Freeze. */}
        }
    }

    static String explain(Context c,String pkg){
        SharedPreferences settings=AutoFreeze.prefs(c);
        String live=settings.getInt(AutoFreeze.DELAY,0)==0?"Auto Freeze is off now."
                :!AutoFreeze.scheduled(c).contains(pkg)?"This app is not selected for Auto Freeze now.":"";
        if(BluetoothRuleReceiver.protects(c,pkg))live=live.isEmpty()?Decision.BLUETOOTH.text:live+"\n"+Decision.BLUETOOTH.text;
        if(FreezePause.active(c,pkg))
            live=live.isEmpty()?Decision.PAUSED.text:live+"\n"+Decision.PAUSED.text;
        try{
            JSONObject stored=new JSONObject(settings.getString(KEY,"{}"));
            JSONObject apps=stored.optJSONObject("apps");
            String result=apps==null?"":apps.optString(pkg,"");
            if(!result.isEmpty()&&stored.optLong("at")>0){
                long stamp=stored.getLong("at");
                String at=DateFormat.getMediumDateFormat(c).format(new Date(stamp))+" "
                        +DateFormat.getTimeFormat(c).format(new Date(stamp));
                return "Last Auto Freeze decision · "+at+"\n"+Decision.valueOf(result).text
                        +(live.isEmpty()?"":"\n\n"+live);
            }
        }catch(org.json.JSONException|IllegalArgumentException ignored){ }
        return live.isEmpty()?"No Auto Freeze decision has been recorded for this app yet.":live;
    }

    /** On-demand aggregate of the last opt-in record. Never reads notifications or
     * starts a provider. Unknown/malformed records are not counted as successes. */
    static String summary(Context c){
        if(!FreezeControls.reasonsEnabled(c))return "Freeze explanations are disabled.";
        try{
            JSONObject data=new JSONObject(AutoFreeze.prefs(c).getString(KEY,"{}"));
            JSONObject apps=data.optJSONObject("apps");
            long stamp=data.optLong("at");
            if(apps==null||stamp<=0)return "No recorded Auto Freeze decisions yet.";
            Map<Decision,Integer> counts=new java.util.EnumMap<>(Decision.class);
            int unknown=0;
            java.util.Iterator<String> keys=apps.keys();
            while(keys.hasNext()){
                try{Decision d=Decision.valueOf(apps.optString(keys.next(),""));
                    counts.put(d,counts.getOrDefault(d,0)+1);}
                catch(IllegalArgumentException invalid){unknown++;}
            }
            StringBuilder report=new StringBuilder("Recorded decisions · ")
                .append(DateFormat.getMediumDateFormat(c).format(new Date(stamp))).append(" ")
                .append(DateFormat.getTimeFormat(c).format(new Date(stamp))).append("\n");
            for(Map.Entry<Decision,Integer> count:counts.entrySet())
                report.append("\n").append(count.getValue()).append(" × ").append(count.getKey().text);
            if(unknown>0)report.append("\n").append(unknown).append(" × Unknown or older decision record.");
            return report.toString();
        }catch(org.json.JSONException|IllegalArgumentException ignored){return "Last decision report unavailable.";}
    }

    static synchronized void clear(Context c){
        Ui.prefs(c).edit().putLong(FreezeControls.CLEAR_REASONS,System.nanoTime()).apply();
        AutoFreeze.prefs(c).edit().remove(KEY).apply();
    }

    private FreezeRunReport(){}
}
