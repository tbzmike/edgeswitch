package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import java.util.function.Supplier;

/** Independent, secure application overlay. Never uses task reparenting or requires root. */
final class FloatingFilesWindow {
    private final Context context;
    private final WindowManager manager;
    private final Supplier<Point> available;
    private final Runnable close,interacted;
    private final LinearLayout root;
    private final FilePanel browser;
    private final WindowManager.LayoutParams layout;
    private final OnBackInvokedCallback backCallback;
    private OnBackInvokedDispatcher dispatcher;
    private boolean attached,closed;

    FloatingFilesWindow(Context c,WindowManager wm,Supplier<Point> size,FilePanel.Host host,
                        Runnable close,Runnable interacted,Bundle state){
        context=c;manager=wm;available=size;this.close=close;this.interacted=interacted;
        Ui.Palette colors=new Ui.Palette(c,true);
        root=new LinearLayout(c){
            @Override public boolean dispatchTouchEvent(MotionEvent e){
                if(e.getActionMasked()==MotionEvent.ACTION_DOWN||e.getActionMasked()==MotionEvent.ACTION_UP)interacted.run();
                return super.dispatchTouchEvent(e);
            }
            @Override public boolean dispatchKeyEvent(KeyEvent e){
                if(e.getKeyCode()==KeyEvent.KEYCODE_BACK||e.getKeyCode()==KeyEvent.KEYCODE_ESCAPE){
                    if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled())post(FloatingFilesWindow.this::back);
                    return true;
                }
                return super.dispatchKeyEvent(e);
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFocusableInTouchMode(true);
        root.setPadding(dp(8),dp(5),dp(8),dp(5));
        root.setBackground(Ui.shape(c,colors.bg,16));
        root.setClipToOutline(true);
        root.setElevation(dp(8));
        LinearLayout titlebar=new LinearLayout(c);titlebar.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=Ui.label(c,"Files",18,colors.text);
        title.setContentDescription("Move floating Files window");
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setOnTouchListener(new Drag(false));
        titlebar.addView(title,new LinearLayout.LayoutParams(0,dp(44),1));
        TextView full=Ui.action(c,"Full screen",false,colors);
        full.setContentDescription("Full screen Files");
        full.setOnClickListener(v->host.fullscreen(browserState()));
        titlebar.addView(full,new LinearLayout.LayoutParams(-2,dp(42)));
        TextView dismiss=Ui.action(c,"×",false,colors);dismiss.setContentDescription("Close floating Files");
        dismiss.setTooltipText("Close floating Files");dismiss.setOnClickListener(v->close.run());
        titlebar.addView(dismiss,new LinearLayout.LayoutParams(dp(44),dp(42)));
        root.addView(titlebar,new LinearLayout.LayoutParams(-1,-2));
        browser=new FilePanel(c,colors,host,true,state);
        root.addView(browser,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout footer=new LinearLayout(c);footer.setGravity(Gravity.CENTER_VERTICAL);
        TextView refresh=Ui.action(c,"Refresh files",false,colors);
        refresh.setOnClickListener(v->browser.refresh());
        footer.addView(refresh,new LinearLayout.LayoutParams(0,dp(38),1));
        TextView resize=Ui.action(c,"↘  Resize",false,colors);
        resize.setContentDescription("Resize floating Files window");
        resize.setOnTouchListener(new Drag(true));
        footer.addView(resize,new LinearLayout.LayoutParams(-2,dp(38)));
        root.addView(footer,new LinearLayout.LayoutParams(-1,-2));

        Point p=size();
        int w=Math.max(1,Math.min(p.x-dp(18),dp(500)));
        int h=Math.max(1,Math.min(p.y-dp(36),dp(620)));
        layout=new WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_SECURE,
                PixelFormat.TRANSLUCENT);
        layout.setTitle("EdgeSwitch floating Files");
        layout.gravity=Gravity.TOP|Gravity.LEFT;
        layout.x=Math.max(0,(p.x-w)/2);layout.y=Math.max(0,(p.y-h)/2);
        layout.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                |WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN;
        if(Build.VERSION.SDK_INT>=30){
            layout.setFitInsetsTypes(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            layout.setFitInsetsIgnoringVisibility(false);
        }
        backCallback=Build.VERSION.SDK_INT>=33?this::back:null;
    }

    private int dp(float n){return Ui.dp(context,n);}
    private Point size(){Point p=available.get();return new Point(Math.max(1,p.x),Math.max(1,p.y));}
    Bundle state(){return browser.state();}
    private Bundle browserState(){return state();}
    boolean show(){
        if(closed)return false;
        try{
            manager.addView(root,layout);attached=true;root.requestFocus();
            if(Build.VERSION.SDK_INT>=33){
                dispatcher=root.findOnBackInvokedDispatcher();
                if(dispatcher!=null)dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,backCallback);
            }
            return true;
        }catch(RuntimeException unavailable){dispose();return false;}
    }
    private void back(){if(!closed&&!browser.back())close.run();}
    void fit(){
        if(!attached||closed)return;
        Point p=size();
        layout.width=Math.max(1,Math.min(p.x,layout.width));
        layout.height=Math.max(1,Math.min(p.y,layout.height));
        layout.x=SidebarResize.bound(layout.x,0,p.x-layout.width);
        layout.y=SidebarResize.bound(layout.y,0,p.y-layout.height);
        update();
    }
    private void update(){
        if(attached&&!closed)try{manager.updateViewLayout(root,layout);}
        catch(RuntimeException removed){close.run();}
    }
    void dispose(){
        if(closed)return;closed=true;
        if(Build.VERSION.SDK_INT>=33&&dispatcher!=null)try{dispatcher.unregisterOnBackInvokedCallback(backCallback);}
        catch(RuntimeException ignored){}
        browser.close();
        if(attached)try{manager.removeViewImmediate(root);}
        catch(RuntimeException ignored){}
        attached=false;
    }
    private final class Drag implements View.OnTouchListener {
        final boolean resize;
        float startX,startY;
        SidebarResize.Frame start;
        Point screen;
        Drag(boolean resize){this.resize=resize;}
        @Override public boolean onTouch(View v,MotionEvent event){
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                startX=event.getRawX();startY=event.getRawY();screen=size();
                start=new SidebarResize.Frame(layout.x,layout.y,layout.width,layout.height);
                return true;
            }
            if(start==null)return false;
            if(event.getActionMasked()==MotionEvent.ACTION_CANCEL||event.getPointerCount()!=1||!screen.equals(size())){
                start=null;return true;
            }
            if(event.getActionMasked()==MotionEvent.ACTION_MOVE||event.getActionMasked()==MotionEvent.ACTION_UP){
                int dx=Math.round(event.getRawX()-startX),dy=Math.round(event.getRawY()-startY);
                if(resize){
                    SidebarResize.Frame next=SidebarResize.drag(start,SidebarResize.RIGHT|SidebarResize.BOTTOM,dx,dy,
                            screen.x,screen.y,dp(280),dp(360));
                    layout.width=next.width;layout.height=next.height;
                }else{
                    layout.x=SidebarResize.bound(start.left+(long)dx,0,Math.max(0,screen.x-layout.width));
                    layout.y=SidebarResize.bound(start.top+(long)dy,0,Math.max(0,screen.y-layout.height));
                }
                update();
                if(event.getActionMasked()==MotionEvent.ACTION_UP)start=null;
            }
            return true;
        }
    }
}
