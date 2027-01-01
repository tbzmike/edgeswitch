package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Opt-in, foreground launcher callbacks only; never reads Usage Access or Accessibility. */
final class HelperSuggestions {
    private static final String OPT_IN="opt_in", PAIRS="pairs";
    private static String previous;
    private static long launchedAt;
    private HelperSuggestions(){}

    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("local_helper_suggestions",Context.MODE_PRIVATE);}

    static boolean enabled(Context c){return prefs(c).getBoolean(OPT_IN,false);}

    static synchronized void setEnabled(Context c,boolean enable){
        previous=null;
        launchedAt=0;
        prefs(c).edit().clear().putBoolean(OPT_IN,enable).apply();
    }

    static synchronized void launched(Context c,String pkg){
        SharedPreferences store=prefs(c);
        if(!store.getBoolean(OPT_IN,false)||!EnableRules.valid(c,pkg))return;
        long elapsed=SystemClock.elapsedRealtime();
        if(previous!=null&&!previous.equals(pkg)&&elapsed>=launchedAt&&elapsed-launchedAt<=HelperSuggestionPolicy.MAX_GAP){
            long now=System.currentTimeMillis();
            List<HelperSuggestionPolicy.Pair> log=read(store,now);
            HelperSuggestionPolicy.observe(log,previous,now-(elapsed-launchedAt),pkg,now);
            store.edit().putString(PAIRS,HelperSuggestionPolicy.write(log)).apply();
        }
        previous=pkg;
        launchedAt=elapsed;
    }

    static synchronized List<HelperSuggestionPolicy.Pair> current(Context c){
        List<HelperSuggestionPolicy.Pair> out=new ArrayList<>();
        SharedPreferences store=prefs(c);
        if(!store.getBoolean(OPT_IN,false))return out;
        List<HelperSuggestionPolicy.Pair> log=read(store,System.currentTimeMillis());
        log.removeIf(p->!EnableRules.valid(c,p.owner)||!EnableRules.valid(c,p.helper)
                ||!EnableRules.installed(c,p.owner)||!EnableRules.installed(c,p.helper));
        String sanitized=HelperSuggestionPolicy.write(log);
        if(!sanitized.equals(store.getString(PAIRS,"")))store.edit().putString(PAIRS,sanitized).apply();
        Set<String> listed=new HashSet<>();
        for(HelperSuggestionPolicy.Pair pair:HelperSuggestionPolicy.suggestions(log)){
            if(storeForRulesContains(c,pair.owner)||!listed.add(pair.owner))continue;
            out.add(pair);
            if(out.size()==4)break;
        }
        return out;
    }

    private static boolean storeForRulesContains(Context c,String pkg){return EnableRules.prefs(c).contains(pkg);}

    static synchronized void dismiss(Context c,HelperSuggestionPolicy.Pair pair){
        SharedPreferences store=prefs(c);
        if(!store.getBoolean(OPT_IN,false))return;
        List<HelperSuggestionPolicy.Pair> log=read(store,System.currentTimeMillis());
        HelperSuggestionPolicy.dismiss(log,pair.owner,pair.helper);
        store.edit().putString(PAIRS,HelperSuggestionPolicy.write(log)).apply();
    }

    static synchronized boolean approve(Context c,HelperSuggestionPolicy.Pair pair){
        if(!enabled(c))return false;
        for(HelperSuggestionPolicy.Pair fresh:current(c))if(fresh.owner.equals(pair.owner)&&fresh.helper.equals(pair.helper))
            return EnableRules.saveSuggested(c,pair.owner,pair.helper);
        return false;
    }

    private static List<HelperSuggestionPolicy.Pair> read(SharedPreferences store,long now){
        return HelperSuggestionPolicy.read(store.getString(PAIRS,""),now);
    }
}
