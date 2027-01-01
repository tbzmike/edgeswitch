package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;

/** Test the genuine overlay using the same app, mode, tabs and touch path as the user. */
public final class HorizontalSimpleDeviceTest extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            Context app=getTargetContext();
            check("1".equals(shell("getprop ro.kernel.qemu").trim())||"1".equals(shell("getprop ro.boot.qemu").trim()),"emulator only");
            check(PanelModes.next(PanelModes.SIMPLE)==PanelModes.FULL,"original cycle changed");
            android.content.SharedPreferences prefs=Ui.prefs(app);
            android.content.SharedPreferences.Editor editor=prefs.edit();
            PanelModes.write(editor,PanelModes.SIMPLE_HORIZONTAL);
            editor.putInt("tab",2).putBoolean(Ui.KEYBOARD_ON_LAUNCH,false).commit();
            check(PanelModes.horizontal(prefs)&&PanelModes.simple(prefs),"mode preference");
            startActivitySync(new Intent(app,OpenSearchActivity.class).setAction(OpenSearchActivity.ACTION)
                .putExtra(OpenSearchActivity.SHOW_RECENTS,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            await(()->find(HorizontalSimpleStrip.class)!=null,"horizontal panel missing");
            click("All apps");
            await(()->stripChildCount()>=2&&scrollRange()>100,"cards did not populate with horizontal overflow");
            System.out.println("CAROUSEL_BEFORE "+stripMetrics());
            check(find(SidebarTabStrip.class)!=null,"tabs are missing");
            Rect cards=bounds(find(HorizontalSimpleStrip.class));
            Rect tabs=bounds(find(SidebarTabStrip.class));
            Rect search=bounds(find(EditText.class));
            check(tabs.top<cards.top&&search.top>=cards.bottom-4,"tab/card/search vertical placement");
            int initial=scrollX();
            screenshot(app,"horizontal-simple-before.png");
            System.out.println("SWIPE_SCREEN_RECT "+cards);
            swipe(cards);
            await(()->scrollX()>initial,"horizontal app cards did not scroll; "+stripMetrics());
            System.out.println("CAROUSEL_AFTER "+stripMetrics());
            check(stripChildCount()<=10,"whole app catalog inflated");
            screenshot(app,"horizontal-simple.png");
            // Search uses the existing real results and returns to horizontal on clearing.
            runOnMainSync(()->findDirect(EditText.class).setText("Edge Test App"));
            await(()->find(HorizontalSimpleStrip.class)==null,"search did not switch to normal results");
            await(()->findText("Edge Test App")!=null,"fixture search not found");
            runOnMainSync(()->findDirect(EditText.class).setText(""));
            await(()->find(HorizontalSimpleStrip.class)!=null&&stripChildCount()>=2,"horizontal cards not restored after search");
            // Hold the mode control to switch orientations, preserving the normal mode cycle.
            // Resolve the live production resource by name; evaluation and
            // merged Gradle R tables may allocate different numeric IDs.
            int fullId=app.getResources().getIdentifier("sidebar_go_full","string",app.getPackageName());
            check(fullId!=0,"live Full control string absent");
            String fullLabel=app.getString(fullId);
            boolean[] toggled={false};
            runOnMainSync(()->{View v=textDirect(fullLabel);toggled[0]=v!=null&&v.performLongClick();});
            check(toggled[0],"mode orientation toggle absent");
            await(()->PanelModes.selected(prefs)==PanelModes.SIMPLE&&find(HorizontalSimpleStrip.class)==null,"original Simple orientation not restored");
            check(find(SidebarTabStrip.class)==null,"vertical Simple tabs changed");
            result.putString("stream","PASS: real horizontal Simple panel, visible tabs, bottom search, actual horizontal swipe, bounded cards, search and original Simple orientation.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable e){
            try{screenshot(getTargetContext(),"horizontal-simple-failure.png");}catch(Exception ignored){}
            result.putString("stream","ERROR: "+android.util.Log.getStackTraceString(e)+"\n"+stripMetrics()+"\n");finish(Activity.RESULT_CANCELED,result);
        }
    }
    private interface Query{boolean yes() throws Exception;}
    private void await(Query q,String why)throws Exception{
        long end=SystemClock.elapsedRealtime()+30000;
        do{if(q.yes())return;SystemClock.sleep(200);}while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError(why);
    }
    private void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    private String shell(String command)throws Exception{
        try(android.os.ParcelFileDescriptor fd=getUiAutomation().executeShellCommand(command);
            java.io.InputStream in=new android.os.ParcelFileDescriptor.AutoCloseInputStream(fd)){
            java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[4096];
            for(int n;(n=in.read(buffer))!=-1;)bytes.write(buffer,0,n);return bytes.toString("UTF-8");
        }
    }
    private <T extends View>T findDirect(Class<T> klass){
        for(View root:WindowInspector.getGlobalWindowViews()){T v=walk(root,klass);if(v!=null)return v;}return null;
    }
    private <T extends View>T walk(View v,Class<T> klass){
        if(!v.isShown())return null;if(klass.isInstance(v))return klass.cast(v);
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){T found=walk(g.getChildAt(i),klass);if(found!=null)return found;}}
        return null;
    }
    private <T extends View>T find(Class<T> type){final View[] p={null};runOnMainSync(()->p[0]=findDirect(type));return type.cast(p[0]);}
    private View textDirect(String label){
        for(View root:WindowInspector.getGlobalWindowViews()){View v=text(root,label);if(v!=null)return v;}return null;
    }
    private View text(View v,String label){
        if(!v.isShown())return null;
        if(v instanceof TextView&&(label.contentEquals(((TextView)v).getText())||label.equals(String.valueOf(v.getContentDescription()))))return v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View found=text(g.getChildAt(i),label);if(found!=null)return found;}}
        return null;
    }
    private View findText(String label){final View[] out={null};runOnMainSync(()->out[0]=textDirect(label));return out[0];}
    private void click(String label)throws Exception{await(()->findText(label)!=null,"missing "+label);runOnMainSync(()->{View v=textDirect(label);check(v.performClick(),"cannot click "+label);});}
    private Rect bounds(View view){Rect rect=new Rect();runOnMainSync(()->{
        check(view!=null&&view.getLocalVisibleRect(rect),"view not visible");
        int[] screen=new int[2];view.getLocationOnScreen(screen);rect.offset(screen[0],screen[1]);
    });return rect;}
    private int scrollRange(){int[] range={0};runOnMainSync(()->{
        HorizontalSimpleStrip strip=findDirect(HorizontalSimpleStrip.class);
        if(strip!=null)range[0]=Math.max(0,strip.getChildAt(0).getWidth()-strip.getWidth());
    });return range[0];}
    private String stripMetrics(){String[] out={"strip not visible"};runOnMainSync(()->{
        HorizontalSimpleStrip strip=findDirect(HorizontalSimpleStrip.class);
        if(strip!=null){View t=strip.getChildAt(0);out[0]="viewport="+strip.getWidth()+" track="+t.getWidth()+" scroll="+strip.getScrollX()+" mounted="+((ViewGroup)t).getChildCount()+" canScrollRight="+strip.canScrollHorizontally(1);}
    });return out[0];}
    private int stripChildCount(){int[] count={0};runOnMainSync(()->{HorizontalSimpleStrip strip=findDirect(HorizontalSimpleStrip.class);if(strip!=null)count[0]=((ViewGroup)strip.getChildAt(0)).getChildCount();});return count[0];}
    private int scrollX(){int[] offset={0};runOnMainSync(()->{HorizontalSimpleStrip strip=findDirect(HorizontalSimpleStrip.class);if(strip!=null)offset[0]=strip.getScrollX();});return offset[0];}
    private void swipe(Rect rect){
        UiAutomation ui=getUiAutomation();long down=SystemClock.uptimeMillis();float start=rect.left+rect.width()*.76f,end=rect.left+rect.width()*.24f,y=rect.top+rect.height()*.35f;
        send(ui,down,MotionEvent.ACTION_DOWN,start,y);
        for(int i=1;i<=12;i++){SystemClock.sleep(32);send(ui,down,MotionEvent.ACTION_MOVE,start+(end-start)*i/12f,y);}
        send(ui,down,MotionEvent.ACTION_UP,end,y);
    }
    private void send(UiAutomation ui,long down,int action,float x,float y){
        MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);try{check(ui.injectInputEvent(e,true),"touch injection failed");}finally{e.recycle();}
    }
    private void screenshot(Context app,String name)throws Exception{
        Bitmap image=getUiAutomation().takeScreenshot();
        if(image==null)return;
        File dir=app.getExternalFilesDir(null);if(dir!=null)try(FileOutputStream out=new FileOutputStream(new File(dir,name))){image.compress(Bitmap.CompressFormat.PNG,100,out);}
        image.recycle();
    }
}
