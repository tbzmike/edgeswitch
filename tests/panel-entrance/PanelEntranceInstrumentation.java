package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.inspector.WindowInspector;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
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
            StringBuilder timing=new StringBuilder();
            for(boolean compact:new boolean[]{false,true}){
                settings.edit().putBoolean(Ui.COMPACT_PANEL,compact).apply();
                String mode=compact?"Compact":"Full";
                compareSpeeds(PanelEntrance.LEFT,mode+" slide",timing);
                compareSpeeds(PanelEntrance.FADE,mode+" fade",timing);
            }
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
                    +timing+"Shizuku-first preferences verified.\n");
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

    private void compareSpeeds(int direction,String label,StringBuilder report) throws InterruptedException {
        Motion slow=exercise(direction,1,false);
        Motion fast=exercise(direction,6,false);
        int maximum=PanelEntrance.SPEEDS.length;
        Motion fastest=exercise(direction,maximum,false);
        require(slow.stillMoving>=3&&slow.visibleUntilMs>=270,
                label+" moved visibly for too little of 0.5×: "+slow);
        require(fast.stillMoving>=1&&slow.durationMs-fast.durationMs>=300,
                label+" did not visibly distinguish 0.5× from 3×: "+slow+" vs "+fast);
        require(slow.durationMs-fastest.durationMs>=300,
                label+" did not finish promptly at 10×: "+slow+" vs "+fastest);
        report.append(label).append(" 0.5× ").append(slow).append(", 3× ").append(fast)
                .append(", 10× ").append(fastest).append(". ");
    }

    private Motion exercise(int direction,int speed,boolean instant) throws InterruptedException {
        List<Sample> frames=new ArrayList<>();
        CountDownLatch ended=new CountDownLatch(1);
        Sample initial=begin(direction,speed,frames,ended);
        if(instant){
            require(initial.resting(),"Expected instant panel");
        }else{
            direction(initial,direction);
            if(direction!=PanelEntrance.FADE){
                require(initial.alpha>=.65f,"The slider should be visible as it enters");
                float travel=Math.abs(initial.x)+Math.abs(initial.y);
                int extent=initial.x!=0?initial.width:initial.height;
                require(travel>=extent*.5f,"The slide covers too little of the panel");
            }
            require(ended.await(6,TimeUnit.SECONDS),"Entrance never reached its final drawn frame");
        }
        close();
        if(instant)return new Motion(0,0,0);
        long first=frames.get(0).time;
        long visibleUntil=0;
        int visibleFrames=0;
        for(Sample next:frames){
            if(next.resting())break;
            if(direction==PanelEntrance.FADE){
                direction(next,direction);
                if(next.alpha<.95f&&next.alpha>.10f){
                    visibleFrames++;
                    visibleUntil=next.time-first;
                }
            }else{
                boolean horizontal=initial.x!=0;
                float along=horizontal?next.x:next.y;
                float across=horizontal?next.y:next.x;
                float displacement=along/(horizontal?initial.x:initial.y);
                require(across==0&&displacement>=0&&displacement<=1,
                        "Unexpected slide path for direction "+direction+": "+next.x+", "+next.y);
                if(next.alpha>=.65f&&displacement>.08f&&displacement<.94f){
                    visibleFrames++;
                    visibleUntil=next.time-first;
                }
            }
        }
        // At 10× a slow display can draw only the opening and settled frames.
        if(speed<PanelEntrance.SPEEDS.length)
            require(visibleFrames>0,"No visible moving frame for direction "+direction);
        return new Motion(frames.get(frames.size()-1).time-first,visibleUntil,visibleFrames);
    }

    private static final class Motion {
        final long durationMs,visibleUntilMs;
        final int stillMoving;
        Motion(long durationMs,long visibleUntilMs,int stillMoving) {
            this.durationMs=durationMs;
            this.visibleUntilMs=visibleUntilMs;
            this.stillMoving=stillMoving;
        }
        @Override public String toString() {
            return durationMs+" ms total, "+stillMoving+" visible intermediate frames";
        }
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

    private void begin(int direction,int speed) {
        begin(direction,speed,null,null);
    }

    private Sample begin(int direction,int speed,List<Sample> frames,CountDownLatch ended){
        AtomicReference<Sample> initial=new AtomicReference<>();
        runOnMainSync(()->{
            settings.edit().putInt(PanelEntrance.PREF,direction).putInt(PanelEntrance.SPEED_PREF,speed).apply();
            View handle=find("EdgeSwitch handle");
            require(handle!=null&&handle.performClick(),"Could not open panel");
            View panel=find("EdgeSwitch panel");
            require(panel!=null,"Panel was not added");
            initial.set(new Sample(panel));
            if(frames!=null&&!initial.get().resting()){
                panel.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                    @Override public boolean onPreDraw() {
                        Sample current=new Sample(panel);
                        frames.add(current);
                        if(current.resting()){
                            panel.getViewTreeObserver().removeOnPreDrawListener(this);
                            ended.countDown();
                        }
                        return true;
                    }
                });
            }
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
    private static final class Sample{
        final float x,y,alpha;
        final int width,height;
        final long time=SystemClock.uptimeMillis();
        Sample(View view){
            x=view.getTranslationX();
            y=view.getTranslationY();
            alpha=view.getAlpha();
            width=view.getLayoutParams().width;
            height=view.getLayoutParams().height;
        }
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
