package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.text.format.DateUtils;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** One local outcome per saved app-launch rule; no history, polling or exported diagnostics. */
final class EnableRuleReport {
    static final String LAUNCH="EdgeSwitch launch", DETECTION="App-launch detection", TEST="Manual test";
    static final String HANDOFF="Incoming handoff";
    static final String UNAVAILABLE="Shizuku was unavailable. Start Shizuku and try again.";
    static final String PERMISSION="Shizuku access wasn’t granted or couldn’t be checked. Check access in Shizuku.";
    static final String NO_ACCESS="Automatic enable is off. Check Apps & links.";
    static final String SHIZUKU_FAILED="Still disabled after trying Shizuku.";
    static final String ROOT_FAILED="Still disabled after trying root.";
    static final String DHIZUKU_FAILED="Still frozen after trying Dhizuku.";
    static final String NOT_FOUND="App wasn’t found in this profile.";
    static final String TIMEOUT="The rule timed out before all helpers were verified.";
    static final String GAMES_FAILED="Couldn’t check for disabled games.";
    static final String CANCELLED="The run was interrupted. Some helpers may already have been enabled.";
    private static final int MAX_DETAILS=8;

    private final String owner,rule,source;
    private final long started=System.currentTimeMillis();
    private final JSONArray details=new JSONArray();
    private int failures,verified,skipped,accessibilityVerified;

    EnableRuleReport(String owner,String rule,String source){
        this.owner=owner;this.rule=rule;this.source=source;
    }

    void verified(){verified++;}
    void accessibilityVerified(){accessibilityVerified++;}
    void skipped(String name){
        skipped++;
        if(details.length()<MAX_DETAILS)details.put(name+": Not installed. Skipped by app-launch detection; edit the rule to remove it.");
    }
    void failed(String name,String why,int count){
        failures+=count;
        if(details.length()<MAX_DETAILS)details.put(name==null?why:name+": "+why);
    }

    void save(Context c,boolean cancelled){
        if(!rule.equals(EnableRules.prefs(c).getString(owner,"")))return;
        JSONObject previous=read(c,owner);
        if(previous!=null&&previous.optLong("started")>started)return;
        // Foreground window callbacks can repeat while an IME or app is still open.
        // Keep a fresh result when it changes; identical passive observations
        // need not rewrite the local preferences hundreds of times a minute.
        if(DETECTION.equals(source)&&!cancelled&&previous!=null
                &&DETECTION.equals(previous.optString("source"))&&!previous.optBoolean("cancelled")
                &&previous.optInt("failures")==failures
                // A subsequent passive no-op after real verified enabling
                // must not erase the useful success diagnostic.
                &&(previous.optInt("verified")==verified||
                    failures==0&&verified==0&&previous.optInt("verified")>0)
                &&previous.optInt("accessibilityVerified")==accessibilityVerified
                &&previous.optInt("skipped")==skipped
                &&details.toString().equals(previous.optString("details"))
                &&started>=previous.optLong("time")&&started-previous.optLong("time")<300_000L)return;
        try{
            JSONObject data=new JSONObject();
            data.put("rule",rule).put("source",source).put("started",started)
                .put("time",System.currentTimeMillis()).put("verified",verified)
                .put("failures",failures).put("accessibilityVerified",accessibilityVerified).put("skipped",skipped).put("cancelled",cancelled).put("details",details);
            c.getSharedPreferences("enable_rule_last_run",0).edit().putString(owner,data.toString()).apply();
        }catch(JSONException ignored){ /* Reporting must not interrupt launches. */ }
    }

    static void clear(Context c,String owner){
        c.getSharedPreferences("enable_rule_last_run",0).edit().remove(owner).apply();
    }

    private static JSONObject read(Context c,String owner){
        String raw=c.getSharedPreferences("enable_rule_last_run",0).getString(owner,"");
        if(raw.isEmpty())return null;
        try{
            JSONObject data=new JSONObject(raw);
            return data.optString("rule").equals(EnableRules.prefs(c).getString(owner,""))?data:null;
        }catch(JSONException invalid){return null;}
    }

    static String describe(Context c,String owner){
        JSONObject data=read(c,owner);
        if(data==null)return "Last run: Not run yet";
        int verified=data.optInt("verified");
        int failures=data.optInt("failures");
        int access=data.optInt("accessibilityVerified");
        int skipped=data.optInt("skipped");
        boolean cancelled=data.optBoolean("cancelled");
        StringBuilder out=new StringBuilder("Last recorded run: ");
        out.append(DateUtils.formatDateTime(c,data.optLong("time"),DateUtils.FORMAT_SHOW_DATE
                |DateUtils.FORMAT_SHOW_YEAR|DateUtils.FORMAT_SHOW_TIME))
                .append(" · ").append(data.optString("source")).append('\n');
        if(cancelled)out.append(CANCELLED);
        else if(failures>0)out.append("Rule incomplete");
        else if(skipped>0)out.append("Missing helpers skipped: ").append(skipped);
        else if(verified==0&&access==0)out.append("No helpers needed enabling.");
        else out.append("Rule passed");
        if(verified>0)out.append(" · ").append(verified).append(" verified enabled");
        if(access>0)out.append(" · ").append(access).append(" accessibility action(s) verified");
        JSONArray details=data.optJSONArray("details");
        if(details!=null)for(int i=0;i<details.length();i++)out.append('\n').append(details.optString(i));
        return out.toString();
    }
}
