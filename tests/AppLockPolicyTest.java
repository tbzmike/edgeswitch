package za.co.edgeswitch.sidebar;
import java.util.*;
public final class AppLockPolicyTest {
    private static void expect(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static Set<String> set(String... keys){return new HashSet<>(Arrays.asList(keys));}
    public static void main(String[] args){
        AppLockPolicy p=new AppLockPolicy();
        String a="a.app",b="b.app",feature="b.app/b.app.Secret",safe="b.app.Safe";
        p.configure(false,true,set(a),set(feature));expect(p.activity(a,"a.app.Main")==null,"disabled gate");
        p.configure(true,false,set(a),set(feature));
        expect(a.equals(p.activity(a,"a.app.Main")),"whole app");
        expect(p.activity(b,"b.app.Secret")==null,"advanced off feature disabled");
        expect(!p.authorize(a),"cannot authorize stale target");
        p.configure(true,true,set(a),set(feature));
        expect(a.equals(p.activity(a,"a.app.Main")),"whole app again");
        expect(p.authorize(a),"exact active grant");
        expect(p.activity(a,"a.app.Other")==null,"whole app grant same app");
        expect(p.activity(b,safe)==null,"unprotected feature");
        expect(a.equals(p.activity(a,"a.app.Main")),"leave relocks immediately");
        expect(feature.equals(p.activity(b,"b.app.Secret")),"exact activity protected");
        expect(!p.authorize(a),"no cross app grant");
        expect(p.authorize(feature),"exact activity granted");
        expect(p.activity(b,safe)==null,"same app different screen is unlocked");
        expect(feature.equals(p.activity(b,"b.app.Secret")),"leaving exact activity relocks");
        expect(p.authorize(feature),"grant again");
        expect(p.observe(null,1000,30)==null,"grace begins on leaving");
        expect(p.authorized(feature,30999),"valid exact route grace");
        expect(!p.authorized(a,1001),"no cross rule grace");
        expect(p.observe(feature,2000,0)==null,"grace restores exact grant");
        expect(p.observe(null,2500,30)==null,"leave again");
        expect(feature.equals(p.observe(feature,32501,0)),"expired grace relocks");
        expect(p.authorize(feature),"grant");
        p.reset();expect(feature.equals(p.activity(b,"b.app.Secret")),"screen off reset");
        expect(AppLockPolicy.feature(b,".Secret").equals(feature),"short class normalized");
        String hdr1=b+"/b.app.Shared.header:v1|b.app:id/toolbar_title|digest1";
        String hdr2=b+"/b.app.Shared.header:v1|b.app:id/toolbar_title|digest2";
        p.configure(true,true,set(),set());
        expect(hdr1.equals(p.observe(hdr1,100,0)),"header rule isolated");
        expect(p.authorize(hdr1),"header exact grant");
        expect(hdr2.equals(p.observe(hdr2,101,0)),"different header cannot inherit grant");
        expect(!p.authorize(hdr1),"stale header cannot authorize");
        p.reset();expect(hdr1.equals(p.observe(hdr1,102,0)),"header reentry after screen off");
        System.out.println("PASS AppLockPolicy: master, whole/feature, stale grants, exact screen key and one-shot grace");
    }
}
