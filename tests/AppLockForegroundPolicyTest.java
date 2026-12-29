package za.co.edgeswitch.sidebar;
import java.util.Collections;
public final class AppLockForegroundPolicyTest {
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    public static void main(String[] args){
        String edge="za.co.edgeswitch.sidebar",fixture="fixture.pkg",app="fixture.pkg.Main";
        AppLockPolicy policy=new AppLockPolicy();policy.configure(true,true,Collections.singleton(fixture),Collections.emptySet());
        check(fixture.equals(policy.activity(fixture,app)),"initial exact route challenge");
        check(policy.authorize(fixture),"native auth grant");
        String[][] transientEvents={{"com.android.settings","com.android.settings.password.ConfirmDeviceCredentialActivity"},
            {"com.android.settings","com.android.settings.password.ConfirmLockPassword$InternalActivity"},
            {edge,edge+".AppLockGateActivity"},{edge,edge+".AppLockPreflightActivity"},
            {edge,edge+".FreezerShortcutActivity"},{edge,edge+".SavedShortcutLaunchActivity"}};
        for(String[] event:transientEvents){
            check(AppLockForegroundPolicy.transientWindow(edge,event[0],event[1]),"precise auth/dispatch transient");
            check(policy.authorized(fixture,0),"transient cannot revoke exact grant");
        }
        check(AppLockForegroundPolicy.queuedBeforeLaunch(100,101),"queued before native result");
        check(!AppLockForegroundPolicy.queuedBeforeLaunch(102,101),"actual later event");
        check(!AppLockForegroundPolicy.queuedBeforeLaunch(0,101),"unknown timestamp never trusted");
        check(!AppLockForegroundPolicy.transientWindow(edge,"com.android.settings","com.android.settings.Settings"),"ordinary Settings is a real exit");
        check(!AppLockForegroundPolicy.transientWindow(edge,"launcher.pkg","launcher.pkg.Home"),"Home is a real exit");
        check(!AppLockForegroundPolicy.transientWindow(edge,"other.pkg","other.pkg.Main"),"unrelated app never ignored");
        check(!AppLockForegroundPolicy.transientWindow(edge,edge,edge+".MainActivity"),"real own UI still exits");
        check(policy.activity("launcher.pkg","launcher.pkg.Home")==null,"Home leaves route");
        check(!policy.authorized(fixture,0),"Home revoked exact grant");
        check(fixture.equals(policy.activity(fixture,app)),"reenter challenged");
        check(!policy.authorize("other.pkg"),"never authorize unrelated target");
        System.out.println("PASS exact preflight/auth transition policy");
    }
}
