package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class PanelEntranceInstrumentation extends Instrumentation {
    private static final String PANEL="EdgeSwitch panel";
    private static final String HANDLE="EdgeSwitch handle";
    private Context app;
    private Activity activity;
    private SharedPreferences settings;
    private UiAutomation automation;

    @Override public void onCreate(Bundle args){super.onCreate(args);start();}

    @Override public void onStart(){
        Bundle result=new Bundle();
        int code=Activity.RESULT_CANCELED;
        app=getTargetContext();
        settings=Ui.prefs(app);
        automation=getUiAutomation();
        try {
            settings.edit().putBoolean(Ui.KEYBOARD_ON_LAUNCH,false)
                    .putString(AppearanceSpec.KEY,
                            new AppearanceSpec(2,0,0,AppearanceSpec.DEFAULT_SEED).encode())
                    .apply();
            activity=startActivitySync(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(()->app.startForegroundService(new Intent(app,SidebarService.class)));
            waitForWindow(HANDLE,true);
            long scaleDeadline=SystemClock.uptimeMillis()+3000;
            while(android.animation.ValueAnimator.areAnimatorsEnabled()&&SystemClock.uptimeMillis()<scaleDeadline)
                Thread.sleep(20);
            require(!android.animation.ValueAnimator.areAnimatorsEnabled(),"Android animations must be disabled");
            StringBuilder report=new StringBuilder();
            for(boolean compact:new boolean[]{false,true}){
                settings.edit().putBoolean(Ui.COMPACT_PANEL,compact).apply();
                compare(compact?"Compact slide":"Full slide",PanelEntrance.LEFT,report);
            }
            compare("Compact right slide",PanelEntrance.RIGHT,report);
            compare("Compact top slide",PanelEntrance.TOP,report);
            compare("Compact bottom slide",PanelEntrance.BOTTOM,report);
            compare("Compact fade",PanelEntrance.FADE,report);
            result.putString("stream","PASS: screen pixels distinguish 0.5× and 10× with Android animation scale off. "+report+"\n");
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

    private void compare(String label,int direction,StringBuilder report) throws Exception {
        selectSpeed("0.5×",1);
        Probe probe=calibrate(label);
        settings.edit().putInt(PanelEntrance.PREF,direction).apply();
        Seen slow=record(probe,true);
        require(slow.intermediate>=1&&slow.visibleMs>=100,
                label+" at 0.5× skipped visible motion. "+slow);
        selectSpeed("10×",20);
        Seen fast=record(probe,false);
        require(slow.visibleMs-fast.visibleMs>=90,
                label+" looked equally fast on screen. 0.5× "+slow+", 10× "+fast);
        report.append(label).append(" 0.5× ").append(slow).append(", 10× ").append(fast).append(". ");
    }

    private void selectSpeed(String label,int stored) throws Exception {
        runOnMainSync(()->activity.startActivity(new Intent(activity,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
        long focusDeadline=SystemClock.uptimeMillis()+5000;
        while(!activity.hasWindowFocus()&&SystemClock.uptimeMillis()<focusDeadline)Thread.sleep(20);
        require(activity.hasWindowFocus(),"Could not return to Settings");
        View content=activity.findViewById(android.R.id.content);
        runOnMainSync(()->{
            TextView control=(TextView)findText(content,"Panel entrance speed:");
            require(control!=null&&control.performClick(),"Couldn't open Panel entrance speed");
        });
        runOnMainSync(()->{
            ListView dialog=null;
            for(View root:WindowInspector.getGlobalWindowViews()){
                dialog=findOptions(root);
                if(dialog!=null)break;
            }
            require(dialog!=null,"Couldn't find speed choices");
            int position=stored-1;
            require(label.contentEquals((CharSequence)dialog.getAdapter().getItem(position)),
                    "Unexpected label for speed "+stored);
            require(dialog.performItemClick(null,position,dialog.getAdapter().getItemId(position)),
                    "Couldn't select "+label);
        });
        long deadline=SystemClock.uptimeMillis()+3000;
        while(Ui.panelEntranceSpeed(app)!=stored&&SystemClock.uptimeMillis()<deadline)Thread.sleep(20);
        require(Ui.panelEntranceSpeed(app)==stored,"Settings didn't save "+label);
        press(KeyEvent.KEYCODE_HOME);
        long homeDeadline=SystemClock.uptimeMillis()+5000;
        while(activity.hasWindowFocus()&&SystemClock.uptimeMillis()<homeDeadline)Thread.sleep(20);
        require(!activity.hasWindowFocus(),"Could not return to the home screen");
        SystemClock.sleep(350);
    }

    private Probe calibrate(String label) throws Exception {
        settings.edit().putInt(PanelEntrance.PREF,PanelEntrance.NONE).apply();
        Bitmap closed=screenshot();
        tapHandle();
        waitForWindow(PANEL,true);
        Rect area=bounds(PANEL);
        try {
            long deadline=SystemClock.uptimeMillis()+4500;
            while(SystemClock.uptimeMillis()<deadline){
                Bitmap open=screenshot();
                try{
                    Probe probe=new Probe(area,closed,open);
                    if(probe.pixels.size()>=32){
                        closePanel();
                        return probe;
                    }
                }finally{open.recycle();}
                Thread.sleep(30);
            }
            throw new AssertionError(label+" never appeared on screen at "+area);
        }finally{closed.recycle();}
    }

    private Seen record(Probe probe,boolean relayout) throws Exception {
        Rect handle=bounds(HANDLE);
        FutureTask<Void> open=new FutureTask<>(()->{tap(handle);return null;});
        new Thread(open,"EdgeSwitch test tap").start();
        long start=SystemClock.uptimeMillis();
        long firstVisible=-1;
        int intermediate=0;
        boolean reflowed=false;
        List<Integer> samples=new ArrayList<>();
        while(SystemClock.uptimeMillis()-start<5500){
            Bitmap frame=screenshot();
            double amount;
            try{amount=probe.coverage(frame);}
            finally{frame.recycle();}
            long captured=SystemClock.uptimeMillis();
            samples.add((int)Math.round(amount*100));
            if(amount>=.92){
                require(!relayout||reflowed,"No intermediate frame for configuration test");
                open.get(3,TimeUnit.SECONDS);
                closePanel();
                SystemClock.sleep(230);
                return new Seen(firstVisible<0?0:captured-firstVisible,intermediate,samples);
            }
            if(amount>=.15){
                if(firstVisible<0)firstVisible=captured;
                intermediate++;
                if(relayout&&!reflowed){
                    assertConfigurationPreservesEntrance();
                    reflowed=true;
                }
            }
            Thread.sleep(12);
        }
        throw new AssertionError("Panel never reached its settled appearance. Pixel coverage "+samples);
    }

    private void assertConfigurationPreservesEntrance() {
        AtomicReference<Throwable> failure=new AtomicReference<>();
        runOnMainSync(()->{
            try {
                View panel=findWindow(PANEL);
                require(panel!=null,"Panel vanished before configuration change");
                Field outer=panel.getClass().getDeclaredField("this$0");
                outer.setAccessible(true);
                SidebarService service=(SidebarService)outer.get(panel);
                Object motion=activeEntrance(panel);
                require(motion!=null,"Entrance ended before configuration change");
                Field reflowField=SidebarService.class.getDeclaredField("resizeOverlays");
                reflowField.setAccessible(true);
                Runnable reflow=(Runnable)reflowField.get(service);
                Field mainField=SidebarService.class.getDeclaredField("main");
                mainField.setAccessible(true);
                android.os.Handler main=(android.os.Handler)mainField.get(service);
                float opacity=((WindowManager.LayoutParams)panel.getLayoutParams()).alpha;
                service.onConfigurationChanged(new Configuration(panel.getResources().getConfiguration()));
                // Execute the actual queued callback before the clock can finish on a
                // different message. This checks relayout, not scheduling latency.
                main.removeCallbacks(reflow);
                reflow.run();
                require(findWindow(PANEL)==panel,"Configuration replaced the panel mid-motion");
                require(activeEntrance(panel)==motion,"Relayout finished or restarted the entrance");
                require(((WindowManager.LayoutParams)panel.getLayoutParams()).alpha==opacity,
                        "Relayout reset the panel opacity");
            } catch (Throwable problem) { failure.set(problem); }
        });
        require(failure.get()==null,"Configuration regression: "+failure.get());
    }

    private static Object activeEntrance(View panel) throws ReflectiveOperationException {
        Field field=panel.getClass().getDeclaredField("entrance");
        field.setAccessible(true);
        return field.get(panel);
    }

    private Bitmap screenshot(){
        Bitmap image=automation.takeScreenshot();
        require(image!=null,"Couldn't capture the display");
        return image;
    }

    private void tapHandle(){tap(bounds(HANDLE));}

    private void closePanel() throws InterruptedException {
        press(KeyEvent.KEYCODE_BACK);
        waitForWindow(PANEL,false);
    }

    private void press(int code){
        long down=SystemClock.uptimeMillis();
        for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP}){
            KeyEvent event=new KeyEvent(down,SystemClock.uptimeMillis(),action,code,0);
            require(automation.injectInputEvent(event,true),"Couldn't send key "+code);
        }
    }

    private void tap(Rect target){
        long down=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,
                    target.exactCenterX(),target.exactCenterY(),0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            try{require(automation.injectInputEvent(event,true),"Couldn't tap the sidebar handle");}
            finally{event.recycle();}
        }
    }

    private Rect bounds(String title){
        AtomicReference<Rect> bounds=new AtomicReference<>();
        runOnMainSync(()->{
            View view=findWindow(title);
            require(view!=null&&view.isAttachedToWindow(),"Missing window "+title);
            int[] location=new int[2];
            view.getLocationOnScreen(location);
            bounds.set(new Rect(location[0],location[1],location[0]+view.getWidth(),
                    location[1]+view.getHeight()));
        });
        return bounds.get();
    }

    private void waitForWindow(String title,boolean open) throws InterruptedException {
        long deadline=SystemClock.uptimeMillis()+7000;
        while(SystemClock.uptimeMillis()<deadline){
            AtomicReference<Boolean> visible=new AtomicReference<>();
            runOnMainSync(()->{
                View found=findWindow(title);
                visible.set(found!=null&&found.isAttachedToWindow()&&found.getWidth()>0);
            });
            if(visible.get()==open)return;
            Thread.sleep(20);
        }
        throw new AssertionError("Window did not reach expected state "+title);
    }

    private static View findWindow(String title){
        for(View root:WindowInspector.getGlobalWindowViews()){
            if(root.getLayoutParams() instanceof WindowManager.LayoutParams
                    &&title.contentEquals(((WindowManager.LayoutParams)root.getLayoutParams()).getTitle()))return root;
        }
        return null;
    }

    private static View findText(View view,String prefix){
        if(view instanceof TextView&&((TextView)view).getText().toString().startsWith(prefix))return view;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                View match=findText(group.getChildAt(i),prefix);
                if(match!=null)return match;
            }
        }
        return null;
    }

    private static ListView findOptions(View view){
        if(view instanceof ListView){
            ListView list=(ListView)view;
            if(list.getCount()==20&&"10×".equals(list.getAdapter().getItem(19)))return list;
        }
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                ListView match=findOptions(group.getChildAt(i));
                if(match!=null)return match;
            }
        }
        return null;
    }

    private static final class Probe {
        final List<Pixel> pixels=new ArrayList<>();

        Probe(Rect area,Bitmap closed,Bitmap open){
            // Include the body so a wallpaper that resembles the header cannot hide the motion.
            for(int row=1;row<=10;row++){
                int y=area.top+area.height()*row/13;
                for(int col=1;col<30;col++){
                    int x=area.left+area.width()*col/30;
                    Pixel pixel=new Pixel(x,y,closed.getPixel(x,y),open.getPixel(x,y));
                    if(pixel.distance>=900)pixels.add(pixel);
                }
            }
        }

        double coverage(Bitmap frame){
            double sum=0;
            for(Pixel pixel:pixels)sum+=pixel.coverage(frame.getPixel(pixel.x,pixel.y));
            return sum/pixels.size();
        }
    }

    private static final class Pixel {
        final int x,y,r,g,b,dr,dg,db,distance;
        Pixel(int x,int y,int closed,int open){
            this.x=x;this.y=y;
            r=Color.red(closed);g=Color.green(closed);b=Color.blue(closed);
            dr=Color.red(open)-r;dg=Color.green(open)-g;db=Color.blue(open)-b;
            distance=dr*dr+dg*dg+db*db;
        }
        double coverage(int color){
            int dot=(Color.red(color)-r)*dr+(Color.green(color)-g)*dg+(Color.blue(color)-b)*db;
            return Math.max(0,Math.min(1,(double)dot/distance));
        }
    }

    private static final class Seen {
        final long visibleMs;
        final int intermediate;
        final List<Integer> samples;
        Seen(long visibleMs,int intermediate,List<Integer> samples){
            this.visibleMs=visibleMs;this.intermediate=intermediate;this.samples=samples;
        }
        @Override public String toString(){
            return visibleMs+" ms from first partial to settled, pixels "+samples;
        }
    }

    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
