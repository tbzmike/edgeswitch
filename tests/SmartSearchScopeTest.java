package za.co.edgeswitch.sidebar;

public final class SmartSearchScopeTest {
    private static SmartSearchScope parse(String raw){return SmartSearchScope.parse(raw,SearchRank.key(raw));}
    public static void main(String[] args){
        expect("frozen camera",SmartSearchScope.Mode.FROZEN,"camera");
        expect("RuNNING   music",SmartSearchScope.Mode.RUNNING,"music");
        expect("  settings: hòtspot ",SmartSearchScope.Mode.SETTINGS,"hotspot");
        expect("frozen:",SmartSearchScope.Mode.FROZEN,"");
        expect("running\tmusic",SmartSearchScope.Mode.RUNNING,"music");
        expect("settings",SmartSearchScope.Mode.NONE,"settings");
        expect("running ",SmartSearchScope.Mode.NONE,"running");
        expect("settings.example",SmartSearchScope.Mode.NONE,"settings example");
        expect("best running music",SmartSearchScope.Mode.NONE,"best running music");
        expect("\"frozen camera\"",SmartSearchScope.Mode.NONE,"frozen camera");
        expect("tag frozen camera",SmartSearchScope.Mode.NONE,"tag frozen camera");

        SmartSearchScope frozen=parse("frozen camrea");
        require(SearchRank.score(frozen.term,"camera","")!=SearchRank.NO_MATCH,"Tail uses existing fuzzy rank");
        require(frozen.accepts(true,true,false,false),"Include a frozen app");
        require(!frozen.accepts(true,false,true,false),"Exclude an enabled app in frozen scope");
        require(!frozen.accepts(false,true,false,true),"Exclude non-app rows");
        SmartSearchScope running=parse("running music");
        require(running.accepts(true,false,true,false),"Include a confirmed running app");
        require(!running.accepts(true,false,false,false),"Exclude unknown and non-running states");
        require(!running.accepts(true,true,true,false),"Exclude stale running information on a frozen app");
        require(parse("settings hotspot").accepts(false,false,false,true),"Include Settings row");
        require(!parse("settings hotspot").accepts(true,false,false,false),"Exclude apps in settings scope");
        require(parse("camera").accepts(false,true,false,false),"Unscoped retains ordinary candidate eligibility");
        System.out.println("PASS: explicit smart-search scopes, fuzzy tail, candidate gating and literal compatibility.");
    }
    static void expect(String raw,SmartSearchScope.Mode mode,String term){
        SmartSearchScope q=parse(raw);
        require(q.mode==mode&&q.term.equals(term),"Wrong parse for "+raw+": "+q.mode+" "+q.term);
    }
    static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
