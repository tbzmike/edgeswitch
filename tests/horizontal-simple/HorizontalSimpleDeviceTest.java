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
    private int singleMode=-1;
    private boolean singleBottom;
    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        if(args!=null&&args.getString("singleMode")!=null){
            singleMode=Integer.parseInt(args.getString("singleMode"));
            singleBottom="true".equals(args.getString("singleBottom"));
        }
        start();
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            Context app=getTargetContext();
            check("1".equals(shell("getprop ro.kernel.qemu").trim())||"1".equals(shell("getprop ro.boot.qemu").trim()),"emulator only");
            check(PanelModes.next(PanelModes.FULL)==PanelModes.COMPACT
                    &&PanelModes.next(PanelModes.COMPACT)==PanelModes.SIMPLE
                    &&PanelModes.next(PanelModes.SIMPLE)==PanelModes.SIMPLE_HORIZONTAL
                    &&PanelModes.next(PanelModes.SIMPLE_HORIZONTAL)==PanelModes.FULL,"four-mode cycle");
            android.content.SharedPreferences prefs=Ui.prefs(app);
            if(singleMode>=0){
                check(PanelModes.valid(singleMode),"invalid requested mode");
                android.content.SharedPreferences.Editor setup=prefs.edit();
                PanelModes.write(setup,singleMode);
                setup.putBoolean(PanelPreferences.BOTTOM_UP,singleBottom).putInt("tab",2).putBoolean(Ui.KEYBOARD_ON_LAUNCH,false).commit();
                startActivitySync(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                final Throwable[] error={null};
                runOnMainSync(()->{try{app.startForegroundService(new Intent(app,SidebarService.class));}
                    catch(RuntimeException e){error[0]=e;}});
                check(error[0]==null,"ordinary service failed to start "+error[0]);
                await(()->find(HandleSettings.Mark.class)!=null,"ordinary handle missing");
                verifyEnter(app,prefs,singleMode,singleBottom);
                result.putString("stream","PASS: independent physical Enter mode="+singleMode+" bottomUp="+singleBottom+".\n");
                finish(Activity.RESULT_OK,result);return;
            }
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
            // Search is still the real adapter, mounted inside the horizontal strip.
            setSearch("Edge Test App");
            await(()->stripText("Edge Test App")!=null,"fixture search missing from horizontal strip");
            check(find(HorizontalSimpleStrip.class)!=null&&stripChildCount()>0,"search changed to vertical");
            setSearch("Profile application");
            await(()->stripTextPrefix("Profile application")&&scrollRange()>100,"multiple matching search cards did not overflow horizontally");
            int searchOffset=scrollX();
            swipe(bounds(find(HorizontalSimpleStrip.class)));
            await(()->scrollX()>searchOffset,"matched search cards did not scroll horizontally");
            check(stripChildCount()<=10,"search mounted all cards");
            screenshot(app,"horizontal-simple-search.png");
            setSearch("");
            await(()->find(HorizontalSimpleStrip.class)!=null&&stripChildCount()>=2,"horizontal cards not restored after search");
            // Tap the actual panel shortcut four times; no orientation long-press.
            click(resource(app,"sidebar_go_full"));
            await(()->PanelModes.selected(prefs)==PanelModes.FULL&&find(HorizontalSimpleStrip.class)==null,"Full mode missing");
            click(resource(app,"sidebar_go_compact"));
            await(()->PanelModes.selected(prefs)==PanelModes.COMPACT&&find(HorizontalSimpleStrip.class)==null,"Compact mode missing");
            click(resource(app,"sidebar_go_simple"));
            await(()->PanelModes.selected(prefs)==PanelModes.SIMPLE&&find(HorizontalSimpleStrip.class)==null,"Simple mode missing");
            check(find(SidebarTabStrip.class)==null,"vertical Simple tabs changed");
            click("Horizontal Simple");
            await(()->PanelModes.selected(prefs)==PanelModes.SIMPLE_HORIZONTAL&&find(HorizontalSimpleStrip.class)!=null,"Horizontal Simple shortcut missing");
            check(find(SidebarTabStrip.class)!=null,"horizontal tabs missing after cycle");
            Bundle cycle=new Bundle();cycle.putString("stream","PASS: horizontal panel and four-mode cycle before Enter tests.\n");sendStatus(1,cycle);
            // Exercise physical Enter in every mode with both vertical placement
            // preferences. The old bug appeared only with horizontal + bottom-up.
            click("Close EdgeSwitch panel");
            await(()->find(EditText.class)==null,"panel did not close before Enter tests");
            // Test the user's ordinary sidebar handle, not the independent
            // transparent launcher-search lifetime. Start the genuine normal
            // foreground service from the fixture's own foreground app.
            goHomeStable(app);
            startActivitySync(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            final Throwable[] startError={null};
            runOnMainSync(()->{try{app.startForegroundService(new Intent(app,SidebarService.class));}
                catch(RuntimeException e){startError[0]=e;}});
            check(startError[0]==null,"normal sidebar service failed to start: "+startError[0]);
            await(()->find(HandleSettings.Mark.class)!=null,"ordinary sidebar handle did not appear");
            goHomeStable(app);
            for(boolean bottom:new boolean[]{false,true})
                for(int mode:new int[]{PanelModes.FULL,PanelModes.COMPACT,PanelModes.SIMPLE,PanelModes.SIMPLE_HORIZONTAL})
                    verifyEnter(app,prefs,mode,bottom);
            result.putString("stream","PASS: real horizontal Simple panel, visible tabs, bottom search, actual horizontal swipe, bounded cards, horizontal search and four-mode shortcut cycle.\nPASS: physical Enter launches the first ranked actual result across all four modes, both vertical search orders, with multiple distinct matches.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable e){
            try{screenshot(getTargetContext(),"horizontal-simple-failure.png");}catch(Exception ignored){}
            result.putString("stream","ERROR: "+android.util.Log.getStackTraceString(e)+"\n"+stripMetrics()+"\n");finish(Activity.RESULT_CANCELED,result);
        }
    }
    private void verifyEnter(Context app,android.content.SharedPreferences prefs,int mode,boolean bottom)throws Exception{
        // Home transitions and the previous transparent launch session can
        // finish after KEYCODE_HOME returns. Wait for the actual home activity
        // and focused window to settle before issuing another real launch.
        goHomeStable(app);
        android.content.SharedPreferences.Editor edit=prefs.edit();
        PanelModes.write(edit,mode);
        edit.putBoolean(PanelPreferences.BOTTOM_UP,bottom).putInt("tab",2).putBoolean(Ui.KEYBOARD_ON_LAUNCH,false).commit();
        await(()->find(HandleSettings.Mark.class)!=null,"ordinary handle missing for mode "+mode);
        Rect handle=bounds(find(HandleSettings.Mark.class));
        shell("input tap "+handle.centerX()+" "+handle.centerY());
        // Compact opens its actual Recents panel with the editor hidden until
        // the keyboard button is tapped. Observe that visible control instead
        // of treating an intentionally collapsed search bar as failed launch.
        String keyboard=resource(app,"sidebar_show_keyboard");
        await(()->find(EditText.class)!=null||findText(keyboard)!=null,"ordinary sidebar missing for mode "+mode);
        if(find(EditText.class)==null)click(keyboard);
        await(()->find(EditText.class)!=null,"actual search editor did not appear after keyboard button");
        check((find(HorizontalSimpleStrip.class)!=null)==(mode==PanelModes.SIMPLE_HORIZONTAL),"wrong panel mode");
        // Fresh Android 16 fixture has over a hundred alias activities; await
        // the real catalogue result, not an arbitrary elapsed sleep.
        if(mode==PanelModes.SIMPLE_HORIZONTAL&&findText("All apps")!=null){
            click("All apps");
            awaitFor(120000,()->{final boolean[] ready={false};runOnMainSync(()->{
                RecentSwipeList list=findDirect(RecentSwipeList.class);
                ready[0]=list!=null&&list.getCount()>0;
            });return ready[0];},"All apps catalogue did not populate");
        }
        Rect field=bounds(find(EditText.class));shell("input tap "+field.centerX()+" "+field.centerY());
        setSearch("Profile application");
        final SidebarService.Entry[] first={null},last={null};
        awaitFor(120000,()->{
            runOnMainSync(()->{
                RecentSwipeList list=findDirect(RecentSwipeList.class);
                if(list==null||list.getCount()<2)return;
                boolean reversed=list.isStackFromBottom();
                if(reversed!=(bottom&&mode!=PanelModes.SIMPLE_HORIZONTAL))return;
                int count=list.getCount();
                Object a=list.getItemAtPosition(reversed?count-1:0),b=list.getItemAtPosition(reversed?0:count-1);
                if(a instanceof SidebarService.Entry&&b instanceof SidebarService.Entry){
                    SidebarService.Entry aa=(SidebarService.Entry)a,bb=(SidebarService.Entry)b;
                    if(aa.name!=null&&bb.name!=null&&aa.label.startsWith("Profile application")&&bb.label.startsWith("Profile application")
                            &&!aa.name.getPackageName().equals(bb.name.getPackageName())){first[0]=aa;last[0]=bb;}
                }
            });
            return first[0]!=null&&last[0]!=null;
        },"distinct multi-match search not populated mode="+mode+" bottom="+bottom);
        String expected=first[0].name.getPackageName();
        check(!expected.equals(last[0].name.getPackageName()),"ambiguous Enter fixture");
        // Actual physical key dispatch from the focused EditText, not a simulated
        // app launch or a call to submitPanelSearch.
        final boolean[] focused={false};await(()->{runOnMainSync(()->{EditText box=findDirect(EditText.class);focused[0]=box!=null&&box.hasFocus()&&box.hasWindowFocus();});return focused[0];},"search missing actual input focus");
        shell("input keyevent KEYCODE_ENTER");
        await(()->{
            String state=shell("dumpsys activity activities");
            for(String line:state.split("\\n"))
                if((line.contains("topResumedActivity")||line.contains("mResumedActivity"))&&line.contains(expected+"/"))return true;
            return false;
        },"Enter opened another app instead of "+expected+" mode="+mode+" bottom="+bottom);
        await(()->find(EditText.class)==null,"search did not close after correct Enter");
        Bundle checkpoint=new Bundle();checkpoint.putString("stream","ENTER_PASS mode="+mode+" bottomUp="+bottom+" expected="+expected+" not="+last[0].name.getPackageName()+"\n");sendStatus(1,checkpoint);
        goHomeStable(app);
    }
    private void goHomeStable(Context app)throws Exception{
        android.content.pm.ResolveInfo home=app.getPackageManager().resolveActivity(
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0);
        check(home!=null&&home.activityInfo!=null,"could not resolve emulator Home");
        String pkg=home.activityInfo.packageName+"/";
        shell("input keyevent KEYCODE_HOME");
        final int[] stable={0};
        await(()->{
            boolean resumed=false,focused=false;
            for(String line:shell("dumpsys activity activities").split("\\n"))
                if((line.contains("topResumedActivity")||line.contains("mResumedActivity"))&&line.contains(pkg))resumed=true;
            for(String line:shell("dumpsys window").split("\\n"))
                if(line.contains("mCurrentFocus=")&&line.contains(pkg))focused=true;
            stable[0]=resumed&&focused&&find(EditText.class)==null?stable[0]+1:0;
            return stable[0]>=3;
        },"actual Home did not settle");
        SystemClock.sleep(500);
    }
    private interface Query{boolean yes() throws Exception;}
    private void await(Query q,String why)throws Exception{awaitFor(30000,q,why);}
    private void awaitFor(long millis,Query q,String why)throws Exception{
        long end=SystemClock.elapsedRealtime()+millis;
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
    private String resource(Context app,String name){
        int id=app.getResources().getIdentifier(name,"string",app.getPackageName());
        check(id!=0,"missing resource "+name);return app.getString(id);
    }
    private boolean stripTextPrefix(String prefix) {
        final boolean[] out={false};runOnMainSync(()->{HorizontalSimpleStrip strip=findDirect(HorizontalSimpleStrip.class);
            if(strip!=null)out[0]=textPrefix(strip,prefix);});return out[0];
    }
    private boolean textPrefix(View v,String prefix) {
        if(!v.isShown())return false;
        if(v instanceof TextView&&((TextView)v).getText().toString().startsWith(prefix))return true;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(textPrefix(g.getChildAt(i),prefix))return true;}
        return false;
    }
    private View stripText(String label){
        final View[] out={null};runOnMainSync(()->{HorizontalSimpleStrip strip=findDirect(HorizontalSimpleStrip.class);
            if(strip!=null)out[0]=text(strip,label);});return out[0];
    }
    private View findText(String label){final View[] out={null};runOnMainSync(()->out[0]=textDirect(label));return out[0];}
    private void click(String label)throws Exception{
        final boolean[] clicked={false};
        await(()->{runOnMainSync(()->{View v=textDirect(label);if(v!=null&&v.isShown())clicked[0]=v.performClick();});return clicked[0];},"cannot click "+label);
    }
    private void setSearch(String query)throws Exception{
        final boolean[] done={false};
        await(()->{runOnMainSync(()->{EditText box=findDirect(EditText.class);if(box!=null){box.setText(query);done[0]=true;}});return done[0];},"search field vanished");
    }
    private Rect bounds(View view){Rect rect=new Rect();final boolean[] visible={false};runOnMainSync(()->{
        if(view==null||!view.getLocalVisibleRect(rect))return;
        int[] screen=new int[2];view.getLocationOnScreen(screen);rect.offset(screen[0],screen[1]);visible[0]=true;
    });check(visible[0],"view not visible");return rect;}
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
