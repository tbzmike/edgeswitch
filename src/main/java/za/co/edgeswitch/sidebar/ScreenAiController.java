package za.co.edgeswitch.sidebar;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** On-demand capture controller. No service, worker, timer or retained content when idle. */
final class ScreenAiController {
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static Request pending;
    private static Handoff handoff;
    private static Runnable expiry;
    static final String TOKEN="screen_ai_handoff";
    private ScreenAiController(){}
    static boolean unlocked(Context c){
        KeyguardManager keyguard=c.getSystemService(KeyguardManager.class);
        PowerManager power=c.getSystemService(PowerManager.class);
        return keyguard!=null&&power!=null&&power.isInteractive()&&!keyguard.isKeyguardLocked()&&!keyguard.isDeviceLocked();
    }
    static void open(Context c){
        cancel();
        Context app=c.getApplicationContext();
        if(!ScreenAiPrefs.enabled(app)||!unlocked(app))return;
        if(Build.VERSION.SDK_INT<34){
            result(app,new Handoff(null,null,"Android 11–13: use selected or manually pasted text; protected-window checks aren't available."));
            return;
        }
        ScreenAiPrefs.ensureRegistered(app);
        ScreenAiAccessService service=ScreenAiAccessService.current();
        if(!ScreenAiPrefs.captureAllowed(app)||service==null){
            result(app,new Handoff(null,null,"Screen access has not been granted. Tap Enable screen reading, approve EdgeSwitch Screen AI in Android Accessibility, then return to the app and tap Screen AI."));
            return;
        }
        pending=new Request(app,service);
        // Existing panel was explicitly removed by the user's tap. Allow the same
        // foreground app to regain accessibility focus once, not repeated polling.
        main.postDelayed(pending.start,220);
        main.postDelayed(pending.timeout,6500);
    }
    static void manual(Context c){
        cancel();
        if(ScreenAiPrefs.enabled(c)&&unlocked(c))
            result(c.getApplicationContext(),new Handoff(null,null,"Paste or type selected text. EdgeSwitch never reads the clipboard automatically."));
    }
    static void saved(Context c,String text,String source){
        cancel();
        if(ScreenAiPrefs.enabled(c)&&unlocked(c)&&!ScreenAiPrivacy.sensitiveText(text))
            result(c.getApplicationContext(),new Handoff(ScreenAiPrivacy.clean(text),source,"Saved text · Local library"));
    }
    private static final class Request {
        final Context app;final ScreenAiAccessService service;
        final Runnable start,timeout;
        Runnable retryRead;
        boolean focusRetried;
        volatile boolean canceled;
        boolean retried;
        ExecutorService worker;
        Request(Context app,ScreenAiAccessService service){
            this.app=app;this.service=service;
            start=()->begin();
            timeout=()->finish(null,null,"Screen reading stopped: protection check timed out. You can enter text manually.");
        }
        boolean active(){return !canceled&&pending==this&&ScreenAiAccessService.current()==service
                &&ScreenAiPrefs.captureAllowed(app)&&unlocked(app);}
        void begin(){
            if(!active()){finish(null,null,"Screen reading is unavailable.");return;}
            if(worker==null)worker=Executors.newSingleThreadExecutor(r->new Thread(r,"EdgeSwitch one-shot screen read"));
            worker.execute(()->{
                ScreenAiAccessService.Target target=service.foreground();
                main.post(()->{
                    if(!active())return;
                    if(target==null){
                        if(!focusRetried&&service.foregroundFocusMissing()){
                            focusRetried=true;
                            main.postDelayed(start,150); // one bounded metadata retry, no screen read
                        }else finish(null,null,"No permitted foreground app. Return to a supported app and retry, or allow that app. Protected screens remain unreadable.");
                        return;
                    }
                    checkProtection(target);
                });
            });
        }
        void checkProtection(ScreenAiAccessService.Target target){
            if(!active()||Build.VERSION.SDK_INT<34)return;
            try{
                // Explicit consent was required in setup. This platform-only check
                // may fail on secure windows; pixel data is not converted, viewed,
                // copied, saved or transmitted. Close the hardware buffer immediately.
                service.takeScreenshotOfWindow(target.windowId,app.getMainExecutor(),
                        new AccessibilityService.TakeScreenshotCallback(){
                    @Override public void onSuccess(AccessibilityService.ScreenshotResult screenshot){
                        HardwareBuffer buffer=null;boolean closed=false;
                        try{buffer=screenshot.getHardwareBuffer();if(buffer!=null){buffer.close();closed=true;}}
                        catch(RuntimeException ignored){}
                        if(!active())return;
                        if(!closed){finish(null,null,"Could not verify window protection. No screen text read.");return;}
                        ExecutorService read=worker;
                        if(read==null||read.isShutdown())return;
                        read.execute(()->{
                            long deadline=SystemClock.elapsedRealtime()+1800;
                            String text=service.read(target,()->canceled,deadline);
                            main.post(()->{
                                if(!active())return;
                                if(text==null&&!retried&&service.transientReadFailure()){
                                    retried=true;
                                    // Some WebViews instantiate virtual accessibility nodes on the first read.
                                    // Re-check the exact foreground window and protection before one bounded retry.
                                    retryRead=()->{
                                        if(!active()||worker==null||worker.isShutdown())return;
                                        worker.execute(()->{
                                            ScreenAiAccessService.Target current=service.foreground();
                                            main.post(()->{
                                                if(!active())return;
                                                if(target.same(current))checkProtection(current);
                                                else finish(null,null,"The screen changed. Tap Screen AI again on the desired screen.");
                                            });
                                        });
                                    };
                                    main.postDelayed(retryRead,1200);
                                }else if(text==null)finish(null,null,"No safe, readable text. Password, private, changed, dense or protected screens aren't collected.");
                                else finish(text,target.label,"Captured visible text only. Review and edit before any action.");
                            });
                        });
                    }
                    @Override public void onFailure(int reason){
                        if(active()){android.util.Log.d("EdgeSwitchScreenAI","Protection check refused: "+reason);finish(null,null,"Android did not verify this window as capturable. No screen text was read.");}
                    }
                });
            }catch(RuntimeException inaccessible){finish(null,null,"Android did not allow the protection check. No screen text was read.");}
        }
        void finish(String text,String label,String message){
            if(pending!=this)return;
            boolean show=active();
            cancelRequest();
            pending=null;
            if(show&&unlocked(app)&&ScreenAiPrefs.enabled(app))
                result(app,new Handoff(text,label,message));
        }
        void cancelRequest(){
            canceled=true;main.removeCallbacks(start);main.removeCallbacks(timeout);
            if(retryRead!=null){main.removeCallbacks(retryRead);retryRead=null;}
            if(worker!=null){worker.shutdownNow();worker=null;}
        }
    }
    static void cancel(){
        if(Looper.myLooper()!=main.getLooper()){main.post(ScreenAiController::cancel);return;}
        if(pending!=null){pending.cancelRequest();pending=null;}
        clearHandoff();
    }
    private static void clearHandoff(){
        handoff=null;if(expiry!=null){main.removeCallbacks(expiry);expiry=null;}
    }
    static boolean dormant(){return pending==null&&handoff==null;}
    static final class Handoff{
        final String token=UUID.randomUUID().toString(),text,source,message;
        Handoff(String text,String source,String message){this.text=text;this.source=source;this.message=message;}
    }
    static Handoff take(String token){
        Handoff item=handoff;
        if(item==null||!item.token.equals(token))return null;
        clearHandoff();return item;
    }
    private static void result(Context c,Handoff item){
        clearHandoff();handoff=item;
        expiry=ScreenAiController::clearHandoff;main.postDelayed(expiry,5000);
        try{c.startActivity(new Intent(c,ScreenAiActivity.class).putExtra(TOKEN,item.token)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));}
        catch(RuntimeException blocked){clearHandoff();}
    }
}
