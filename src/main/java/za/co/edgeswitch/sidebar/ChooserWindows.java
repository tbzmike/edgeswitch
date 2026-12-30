package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Toast;

import fr.neamar.kiss.freeform.EdgeWindowRoot;
import fr.neamar.kiss.freeform.FreeformOverlayService;

import java.util.ArrayList;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Foreground picker-only exact action window controls. No link/content data is
 * handed to privileged task operations; all actual app launches are done by the
 * grant-owning picker through its existing validated Android intent. */
final class ChooserWindows implements AutoCloseable {
    static final int NORMAL=0,POPUP=1,SPLIT=2;
    private final Context owner,app;
    private String callerPackage;
    private final int chooserTask;
    private final boolean externalSource;
    private android.widget.TextView splitStatus;
    private String splitFailure="Checking window support";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ArrayList<Buttons> buttons=new ArrayList<>();
    private volatile boolean closed;
    private boolean ready,busy,nativePopup,rootPopup,splitCapable;
    private String[] origin;
    private String originLabel;
    private long captured;
    private Thread capture;
    private static final long MAX_ORIGIN_AGE=120000;
    private static final class Buttons {
        final ImageButton popup,split;
        final ComponentName target;
        final String label;
        final boolean compatible;
        Buttons(ImageButton popup,ImageButton split,ComponentName target,String label,boolean compatible){
            this.popup=popup;this.split=split;this.target=target;this.label=label;this.compatible=compatible;
        }
    }
    ChooserWindows(Context owner){
        this.owner=owner;app=owner.getApplicationContext();
        chooserTask=owner instanceof Activity?((Activity)owner).getTaskId():-1;
        String ref=null;
        if(owner instanceof Activity)try{
            Uri uri=((Activity)owner).getReferrer();
            if(uri!=null&&"android-app".equals(uri.getScheme())&&RecentDismissPolicy.validPackage(uri.getHost())
                    &&!app.getPackageName().equals(uri.getHost()))ref=uri.getHost();
        }catch(RuntimeException ignored){}
        callerPackage=ref;
        externalSource=owner instanceof OpenWithActivity||owner instanceof ShareWithActivity
                ||owner instanceof IncomingRouteActivity&&!((IncomingRouteActivity)owner).fromScanner();
        captureSupport();
    }
    private void captureSupport(){
        if(closed||busy||capture!=null&&capture.isAlive())return;
        ready=false;splitFailure="Checking window support";refresh();
        capture=new Thread(()->{
            String[] source=null;boolean split=false;
            String failure="Android 15/16 authorized Shizuku (ADB or root mode) is needed for exact split";
            boolean nativePossible=WindowControls.canCheckSplit()&&ShizukuEnable.windowTaskAccess()&&
                    (WindowControls.popup(app)||FloatActivity.supported(app));
            boolean rootPossible=FloatActivity.supported(app)&&EdgeWindowRoot.restoreConsent(app);
            if(WindowControls.canCheckSplit()&&ShizukuEnable.windowTaskAccess()){
                try(ShizukuRecents access=new ShizukuRecents(app,"chooser_origin")){
                    String[] result=access.captureOrigin(chooserTask,externalSource,3500);
                    if(result!=null&&result.length==1&&result[0].startsWith("Waiting")){
                        Thread.sleep(200L);
                        result=access.captureOrigin(chooserTask,externalSource,2500);
                    }
                    if(result!=null&&result.length==4)source=result;
                    else failure=result==null?"Could not connect to Shizuku for task information":result[0];
                    int capability=access.probeSplit(1500);
                    if(capability!=1&&source!=null&&WindowControls.supportsAutomaticSplit(app))capability=access.probeSplit(2000);
                    nativePossible=nativePossible&&capability>=0;
                    split=source!=null&&capability==1;
                    if(source!=null&&!split)failure=capability<0?"Android split capability check unavailable":
                            "Android native exact-split command is unavailable on this firmware";
                }catch(InterruptedException stopped){Thread.currentThread().interrupt();return;}
                catch(RuntimeException unavailable){nativePossible=false;}
            }
            final String[] saved=source;final boolean allowedSplit=split,allowedPopup=nativePossible;
            final String blocked=failure;
            String label=null;
            if(source!=null)try{label=app.getPackageManager().getApplicationLabel(app.getPackageManager().getApplicationInfo(source[1],0)).toString();}
                catch(Exception unavailable){label=source[1];}
            final String sourceLabel=label;
            main.post(()->{
                if(closed)return;
                origin=saved;originLabel=sourceLabel;splitCapable=allowedSplit;splitFailure=blocked;
                if(origin!=null){captured=SystemClock.elapsedRealtime();callerPackage=origin[1];}
                nativePopup=allowedPopup;rootPopup=rootPossible;
                ready=true;refresh();
            });
        },"EdgeSwitch chooser window origin");
        capture.start();
    }
    View row(View primary,Ui.Palette colors,ComponentName target,String label,boolean compatible,IntConsumer choose){
        if(target==null)return primary; // In-app preview has no external window.
        LinearLayout group=new LinearLayout(owner);
        group.setOrientation(LinearLayout.HORIZONTAL);group.setGravity(Gravity.CENTER_VERTICAL);
        group.setClipChildren(false);
        group.addView(primary,new LinearLayout.LayoutParams(0,-2,1f));
        ImageButton popup=button(colors,false),split=button(colors,true);
        group.addView(popup,iconParams());group.addView(split,iconParams());
        Buttons entry=new Buttons(popup,split,target,label,compatible);buttons.add(entry);
        popup.setOnClickListener(v->chooseWindow(POPUP,target,compatible,choose));
        split.setOnClickListener(v->chooseWindow(SPLIT,target,compatible,choose));
        describe(entry);return group;
    }
    private void chooseWindow(int mode,ComponentName target,boolean compatible,IntConsumer choose){
        String blocked=reason(mode,target,compatible);
        if(blocked==null){choose.accept(mode);return;}
        notice(blocked);
        if(ready&&mode==SPLIT&&origin!=null&&SystemClock.elapsedRealtime()-captured>MAX_ORIGIN_AGE)captureSupport();
    }
    private LinearLayout.LayoutParams iconParams(){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(Ui.dp(owner,48),Ui.dp(owner,48));
        p.leftMargin=Ui.dp(owner,4);return p;
    }
    private ImageButton button(Ui.Palette colors,boolean split){
        ImageButton b=new ImageButton(owner);b.setPadding(Ui.dp(owner,9),Ui.dp(owner,9),Ui.dp(owner,9),Ui.dp(owner,9));
        b.setBackground(Ui.shape(owner,colors.container,12));b.setImageDrawable(new Glyph(colors.onContainer,split));
        b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);return b;
    }
    void clearRows(){buttons.clear();}
    View status(Ui.Palette colors){
        splitStatus=Ui.label(owner,"",12,colors.sub);
        splitStatus.setPadding(0,Ui.dp(owner,3),0,Ui.dp(owner,3));
        splitStatus.setOnClickListener(v->{if(ready&&!busy)captureSupport();});
        refreshStatus();return splitStatus;
    }
    private void refreshStatus(){
        if(splitStatus==null)return;
        if(!ready){splitStatus.setText("Checking split-screen support…");splitStatus.setEnabled(false);}
        else if(splitCapable&&origin!=null){splitStatus.setText("Split with "+(originLabel==null?origin[1]:originLabel));splitStatus.setEnabled(false);}
        else {splitStatus.setText("Split unavailable: "+splitFailure+". Tap to retry.");splitStatus.setEnabled(!busy);}
    }
    private void refresh(){refreshStatus();for(Buttons b:buttons)describe(b);}
    private void describe(Buttons b){
        describe(b.popup,POPUP,b);describe(b.split,SPLIT,b);
    }
    private void describe(ImageButton view,int mode,Buttons b){
        String reason=reason(mode,b.target,b.compatible);
        String title=(mode==POPUP?"Open in popup":"Open split screen")+": "+b.label;
        if(mode==SPLIT&&reason==null&&origin!=null){
            title+=" with "+(originLabel==null?origin[1]:originLabel);
        }
        view.setContentDescription(reason==null?title:title+" — "+reason);
        view.setTooltipText(reason==null?title:reason);
        view.setEnabled(reason==null);view.setAlpha(reason==null?1f:.38f);
    }
    private String reason(int mode,ComponentName target,boolean compatible){
        if(!compatible)return "This app cannot handle the selected content";
        if(closed||!ready)return "Checking window support";
        if(busy)return "Another window request is in progress";
        if(target==null||AppLockController.suppressPreview(app,target.getPackageName()))return "Protected app; open normally to authenticate";
        // A single-task browser can ignore NEW_DOCUMENT and reuse its source.
        // Do not move that existing source window under the guise of a second app.
        if(target.getPackageName().equals(callerPackage)||origin!=null&&target.getPackageName().equals(origin[1]))
            return "The source and destination are the same app";
        if(origin!=null&&AppLockController.suppressPreview(app,origin[1]))return "Protected source app; window preview unavailable";
        if(mode==POPUP)return nativePopup&&PlatformSplitPair.exactTarget(target.getPackageName())||rootPopup?null:"Popup support not verified or privileged access unavailable";
        if(!splitCapable||origin==null)return splitFailure;
        if(SystemClock.elapsedRealtime()-captured>MAX_ORIGIN_AGE)return "Original task expired; reopen the chooser";
        if(!PlatformSplitPair.exactTarget(target.getPackageName()))return "This system or launcher task does not support the exact split route";
        return null;
    }
    boolean can(int mode,ComponentName target,boolean compatible){return mode==NORMAL||reason(mode,target,compatible)==null;}
    /** Complete an explicit owner action. The callback revalidates and opens only
     * the original exact Intent; success reports dispatch, not layout success. */
    boolean open(int mode,ComponentName target,BooleanSupplier launch,Runnable opened){
        if(mode==NORMAL){if(!launch.getAsBoolean())return false;opened.run();return true;}
        String reason=reason(mode,target,true);
        if(reason!=null){notice(reason);return false;}
        final String[] source=origin==null||SystemClock.elapsedRealtime()-captured>MAX_ORIGIN_AGE?null:origin.clone();
        final boolean root=mode==POPUP&&(!nativePopup||!PlatformSplitPair.exactTarget(target.getPackageName()))&&rootPopup;
        if(root&&!FreeformOverlayService.prepare(owner)){notice("Could not prepare the existing popup engine.");return false;}
        busy=true;refresh();
        final java.util.concurrent.atomic.AtomicBoolean actuallyOpened=new java.util.concurrent.atomic.AtomicBoolean();
        final BooleanSupplier dispatch=()->{
            FutureTask<Boolean> action=new FutureTask<>(()->{
                if(closed||owner instanceof Activity&&(((Activity)owner).isFinishing()||((Activity)owner).isDestroyed()||!((Activity)owner).hasWindowFocus())
                        ||AppLockController.suppressPreview(app,target.getPackageName())
                        ||source!=null&&AppLockController.suppressPreview(app,source[1]))return false;
                if(!launch.getAsBoolean())return false;
                actuallyOpened.set(true);opened.run();return true;
            });
            // Android can deliver the thaw result just before restoring focus.
            // Wait only during this explicit request; never launch behind another app.
            final long focusDeadline=SystemClock.uptimeMillis()+650L;
            main.post(new Runnable(){@Override public void run(){
                if(closed||action.isCancelled()||!(owner instanceof Activity)
                        ||((Activity)owner).hasWindowFocus()||((Activity)owner).isFinishing()||((Activity)owner).isDestroyed()
                        ||SystemClock.uptimeMillis()>=focusDeadline)action.run();
                else main.postDelayed(this,35L);
            }});
            try{return action.get(8,TimeUnit.SECONDS);}
            catch(Exception unavailable){action.cancel(false);return false;}
        };
        new Thread(()->{
            boolean dispatched=false;int status=PlatformSplitPair.UNAVAILABLE;
            try{
                if(root){
                    status=FreeformOverlayService.openManagedAction(app,target.getPackageName(),false,dispatch);
                    // This root path verifies its own geometry and reports
                    // OPEN_UNVERIFIED when Android ignored the window request.
                    dispatched=actuallyOpened.get();
                    if(status==FreeformOverlayService.OPEN_VERIFIED)status=PlatformSplitPair.OPEN;
                    else status=PlatformSplitPair.FAILED;
                }else try(ShizukuRecents access=new ShizukuRecents(app,"chooser_exact")){
                    boolean originValid=source!=null&&access.validateOrigin(source,3000);
                    if(mode!=SPLIT||originValid){
                        dispatched=dispatch.getAsBoolean();
                        if(dispatched)status=access.completeExact(originValid?source:null,target,mode==SPLIT,3000);
                    }
                }
            }catch(InterruptedException cancelled){Thread.currentThread().interrupt();}
            catch(RuntimeException ignored){}
            final boolean sent=dispatched||actuallyOpened.get();final int result=status;
            if(result==PlatformSplitPair.OPEN){
                if(mode==SPLIT)WindowControls.saveSplitTest(app,true);
                else if(!root)WindowControls.recordPopup(app,target,PlatformSplitPair.OPEN);
            }
            main.post(()->{
                busy=false;
                if(!closed)refresh();
                if(result==PlatformSplitPair.OPEN)notice(mode==SPLIT?"Verified: source and destination are side by side.":"Verified: opened in popup.");
                else if(result==PlatformSplitPair.POPUP_RETURNED)notice("This app could not open in popup on this device. Returned to the original app.");
                else if(result==PlatformSplitPair.TARGET_NOT_RESIZABLE)notice("Android marked this app as not resizable. The exact content opened fullscreen, not in popup.");
                else if(sent)notice("Android refused the requested "+(mode==SPLIT?"split":"popup")+". The exact content opened normally; no verified window was created.");
                else notice("Window request could not be verified. No unrelated app was opened.");
            });
        },"EdgeSwitch selected exact window request").start();
        return true;
    }
    private void notice(String text){Toast.makeText(app,text,Toast.LENGTH_LONG).show();}
    @Override public void close(){closed=true;if(capture!=null)capture.interrupt();capture=null;buttons.clear();splitStatus=null;}
    private static final class Glyph extends Drawable {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final boolean split;
        Glyph(int color,boolean split){p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.9f);p.setStrokeJoin(Paint.Join.ROUND);this.split=split;}
        @Override public void draw(Canvas canvas){
            Rect b=getBounds();canvas.save();canvas.translate(b.left,b.top);canvas.scale(b.width()/24f,b.height()/24f);
            if(split){
                canvas.drawRoundRect(new RectF(3,3,21,21),2f,2f,p);
                canvas.drawLine(12,3,12,21,p);
            }else{
                canvas.drawRoundRect(new RectF(3,3,21,21),2f,2f,p);
                canvas.drawRoundRect(new RectF(9,8,19,18),1.4f,1.4f,p);
                canvas.drawLine(9,11,19,11,p);
            }
            canvas.restore();
        }
        @Override public void setAlpha(int alpha){p.setAlpha(alpha);invalidateSelf();}
        @Override public void setColorFilter(ColorFilter filter){p.setColorFilter(filter);invalidateSelf();}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
