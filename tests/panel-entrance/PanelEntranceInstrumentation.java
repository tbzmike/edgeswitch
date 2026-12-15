package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import android.view.inspector.WindowInspector;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

public final class PanelEntranceInstrumentation extends Instrumentation {
    private Context app;
    private Activity activity;
    private SharedPreferences settings;

    @Override public void onCreate(Bundle args){super.onCreate(args);start();}

    @Override public void onStart(){
        Bundle result=new Bundle();
        int code=Activity.RESULT_CANCELED;
        app=getTargetContext();
        settings=Ui.prefs(app);
        try {
            checkProviderPreferences();
            settings.edit().putBoolean(Ui.KEYBOARD_ON_LAUNCH,false).apply();
            activity=startActivitySync(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(()->app.startForegroundService(new Intent(app,SidebarService.class)));
            waitFor("sidebar handle",()->view("EdgeSwitch handle")!=null);
            waitFor("Android animator scale to reach this process",
                    ()->!android.animation.ValueAnimator.areAnimatorsEnabled());
            long slow=exercise(PanelEntrance.LEFT,1,false);
            long fast=exercise(PanelEntrance.LEFT,6,false);
            require(slow>=580&&fast>=85&&slow-fast>=300,
                    "Measured timing did not follow the selected speed: "+slow+" ms vs "+fast+" ms");
            exercise(PanelEntrance.RIGHT,2,false);
            exercise(PanelEntrance.TOP,2,false);
            exercise(PanelEntrance.BOTTOM,2,false);
            exercise(PanelEntrance.FADE,2,false);
            exercise(PanelEntrance.NONE,1,true);
            settings.edit().putBoolean(Ui.REDUCE_MOTION,true).apply();
            exercise(PanelEntrance.LEFT,1,true);
            settings.edit().putBoolean(Ui.REDUCE_MOTION,false).apply();
            begin(PanelEntrance.RIGHT,1);
            close();
            SystemClock.sleep(750);
            require(view("EdgeSwitch panel")==null,"An old frame reopened a closed panel");
            result.putString("stream","PASS: independent panel motion at system scale 0, all directions, fade, instant, Reduce motion, and cancellation. "
                    +"0.5× "+slow+" ms, 3× "+fast+" ms. Shizuku-first preferences verified.\n");
            code=Activity.RESULT_OK;
        } catch(Throwable failure) {
            result.putString("stream",android.util.Log.getStackTraceString(failure));
        } finally {
            runOnMainSync(()->{
                app.stopService(new Intent(app,SidebarService.class));
                if(activity!=null)activity.finish();
            });
        }
        finish(code,result);
    }

    private void checkProviderPreferences(){
        require(!ShizukuEnable.automaticOptIn(app),"Shizuku must not auto-enable without consent");
        settings.edit().putBoolean(AppLaunch.ROOT_OPT_IN,true)
                .putBoolean(RecentTaskSnapshot.ROOT_ALLOWED,true).apply();
        require(ShizukuEnable.automaticOptIn(app)&&RecentTaskSnapshot.prefersShizuku(app),
                "Automatic access should try authorized Shizuku before permitted root");
        settings.edit().putBoolean(ShizukuEnable.OPT_IN,false)
                .putBoolean(RecentTaskSnapshot.SHIZUKU_ALLOWED,false).apply();
        require(!ShizukuEnable.automaticOptIn(app)&&!RecentTaskSnapshot.prefersShizuku(app),
                "An explicit Shizuku opt-out must be respected");
        require(!ShizukuEnable.automaticAllowed(app),"No Shizuku permission was granted");
        settings.edit().remove(AppLaunch.ROOT_OPT_IN).remove(RecentTaskSnapshot.ROOT_ALLOWED)
                .remove(ShizukuEnable.OPT_IN).remove(RecentTaskSnapshot.SHIZUKU_ALLOWED).apply();
    }

    private long exercise(int direction,int speed,boolean instant) throws InterruptedException {
        Sample initial=begin(direction,speed);
        if(instant){
            require(initial.resting(),"Expected instant panel");
            close();
            return 0;
        }
        require(initial.alpha==0,"Entrance was already visible before its first frame");
        direction(initial,direction);
        boolean middle=false;
        long start=SystemClock.uptimeMillis();
        long elapsed;
        for(;;){
            Sample next=sample();
            elapsed=SystemClock.uptimeMillis()-start;
            require(elapsed<2500,"Entrance did not finish");
            if(next.resting())break;
            if(direction==PanelEntrance.FADE){
                direction(next,direction);
                middle|=next.alpha>0&&next.alpha<1;
            }else{
                boolean horizontal=initial.x!=0;
                float origin=horizontal?initial.x:initial.y;
                float along=horizontal?next.x:next.y;
                float across=horizontal?next.y:next.x;
                float displacement=along/origin;
                // The panel's spatial easing settles briefly past its docked position.
                require(across==0&&displacement>=-.05f&&displacement<=1f,
                        "Unexpected slide path for direction "+direction+": "+next.x+", "+next.y);
                middle|=next.alpha>0&&displacement>0&&displacement<1;
            }
            Thread.sleep(7);
        }
        require(middle,"No visible animation frame for direction "+direction);
        close();
        return elapsed;
    }

    private static void direction(Sample frame,int direction){
        switch(direction){
            case PanelEntrance.LEFT: require(frame.x<0&&frame.y==0,"Incorrect left movement"); break;
            case PanelEntrance.RIGHT: require(frame.x>0&&frame.y==0,"Incorrect right movement"); break;
            case PanelEntrance.TOP: require(frame.x==0&&frame.y<0,"Incorrect top movement"); break;
            case PanelEntrance.BOTTOM: require(frame.x==0&&frame.y>0,"Incorrect bottom movement"); break;
            case PanelEntrance.FADE: require(frame.x==0&&frame.y==0,"Fade should stay docked"); break;
            default: throw new AssertionError("Unexpected direction");
        }
    }

    private Sample begin(int direction,int speed){
        AtomicReference<Sample> initial=new AtomicReference<>();
        runOnMainSync(()->{
            settings.edit().putInt(PanelEntrance.PREF,direction).putInt(PanelEntrance.SPEED_PREF,speed).apply();
            View handle=find("EdgeSwitch handle");
            require(handle!=null&&handle.performClick(),"Could not open panel");
            View panel=find("EdgeSwitch panel");
            require(panel!=null,"Panel was not added");
            initial.set(new Sample(panel));
        });
        return initial.get();
    }
    private void close() throws InterruptedException {
        runOnMainSync(()->{
            View handle=find("EdgeSwitch handle");
            require(handle!=null&&handle.performClick(),"Could not close panel");
        });
        waitFor("closed panel",()->view("EdgeSwitch panel")==null);
    }
    private View view(String title){
        AtomicReference<View> view=new AtomicReference<>();
        runOnMainSync(()->view.set(find(title)));
        return view.get();
    }
    private static View find(String title){
        for(View child:WindowInspector.getGlobalWindowViews()){
            if(child.getLayoutParams() instanceof WindowManager.LayoutParams){
                WindowManager.LayoutParams params=(WindowManager.LayoutParams)child.getLayoutParams();
                if(title.contentEquals(params.getTitle()))return child;
            }
        }
        return null;
    }
    private Sample sample(){
        AtomicReference<Sample> result=new AtomicReference<>();
        runOnMainSync(()->{
            View panel=find("EdgeSwitch panel");
            require(panel!=null,"Panel disappeared while opening");
            result.set(new Sample(panel));
        });
        return result.get();
    }
    private static final class Sample{
        final float x,y,alpha;
        Sample(View view){x=view.getTranslationX();y=view.getTranslationY();alpha=view.getAlpha();}
        boolean resting(){return x==0&&y==0&&alpha==1;}
    }
    private void waitFor(String label,BooleanSupplier test) throws InterruptedException{
        long deadline=SystemClock.uptimeMillis()+10000;
        while(SystemClock.uptimeMillis()<deadline){
            if(test.getAsBoolean())return;
            Thread.sleep(30);
        }
        throw new AssertionError("Timed out waiting for "+label);
    }
    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
