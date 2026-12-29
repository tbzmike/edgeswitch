package za.co.edgeswitch.sidebar;

/** Native auth and our exact dispatch trampolines are not actual destination transitions. */
final class AppLockForegroundPolicy {
    private AppLockForegroundPolicy(){}
    static boolean transientWindow(String owner,String pkg,String klass){
        if(pkg==null||klass==null)return false;
        if(pkg.equals(owner)){
            return klass.equals(owner+".AppLockGateActivity")
                ||klass.equals(owner+".AppLockPreflightActivity")
                ||klass.equals(owner+".FreezerShortcutActivity")
                ||klass.equals(owner+".SavedShortcutLaunchActivity")
                ||klass.equals(owner+".EnableActivity");
        }
        if(pkg.equals("com.android.settings")){
            // The OS may deliver credential window metadata after its result and target resume.
            // Never ignore unrelated Settings screens or all events from Settings.
            return klass.startsWith("com.android.settings.password.ConfirmDeviceCredentialActivity")
                ||klass.startsWith("com.android.settings.password.ConfirmLockPassword")
                ||klass.startsWith("com.android.settings.password.ConfirmLockPattern");
        }
        if(pkg.equals("com.android.systemui")||pkg.equals("android")){
            return klass.startsWith("com.android.systemui.biometrics.AuthContainer")
                ||klass.startsWith("com.android.systemui.biometrics.AuthCredential")
                ||klass.startsWith("com.android.systemui.biometrics.BiometricPrompt")
                ||klass.startsWith("com.android.systemui.keyguard.ui.binder.DeviceEntry");
        }
        return false;
    }
    /** Cancel stays opaque until a real destination confirms departure. Never grants. */
    static final class Cancellation {
        private long started,exit;
        void begin(long now){started=now;exit=0;}
        boolean waiting(){return started>0;}
        boolean canConfirmExit(long observed){return waiting()&&observed>0&&observed>=started;}
        void confirm(long observed){if(canConfirmExit(observed)){started=0;exit=observed;}}
        boolean stale(long observed){return observed>0&&observed<Math.max(started,exit);}
        void reset(){started=0;exit=0;}
    }
    /** AccessibilityEvent timestamps use uptime; preflight launch happens after the native result. */
    static boolean queuedBeforeLaunch(long eventUptime,long authorizedUptime){
        return authorizedUptime>0&&eventUptime>0&&eventUptime<authorizedUptime;
    }
}
