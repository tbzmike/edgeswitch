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
    private final String originalReferrer;
    private final int chooserTask;
    private final boolean externalSource;
    private android.widget.TextView splitStatus;
    private String splitFailure="Checking window support";
    private String diagnostic="No completed window check";
    private boolean confirmSource,sourceConfirmed;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ArrayList<Buttons> buttons=new ArrayList<>();
    private volatile boolean closed;
    private boolean ready,busy,nativePopup,rootPopup,splitCapable;
    private int splitProbe=-1;
    private String[] origin;
    private final ArrayList<String[]> sourceChoices=new ArrayList<>();
    private EnableRuleRun selectedThaw;
    private String originLabel;
    private long captured;
    private Thread capture;
    private long checkGeneration;
    // A cold authorized Shizuku UserService may need its full startup window.
    // A bound Binder call itself can also stall, so the chooser owns a separate
    // deadline. Neither condition should disable all window buttons.
    private static final long CHECK_DEADLINE_MS=45000L;
    private Runnable checkTimeout;
    private Runnable pendingSelection;
    private Buttons pendingRow;
    private boolean awaitingSelection;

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
        callerPackage=ref;originalReferrer=ref;
        externalSource=owner instanceof OpenWithActivity||owner instanceof ShareWithActivity
                ||owner instanceof IncomingRouteActivity&&!((IncomingRouteActivity)owner).fromScanner();
        captureSupport();
    }
    private void captureSupport(){
        if(closed||busy||capture!=null)return;
        ready=false;confirmSource=false;sourceConfirmed=false;splitFailure="Checking window support";
        origin=null;sourceChoices.clear();originLabel=null;callerPackage=originalReferrer;splitCapable=false;nativePopup=false;splitProbe=-1;
        final long generation=++checkGeneration;
        // This independent path must not depend on the split probe or its binder.
        try{rootPopup=WindowControls.managedPopup(app);}catch(RuntimeException unavailable){rootPopup=false;}
        refresh();
        checkTimeout=()->{
            if(closed||generation!=checkGeneration)return;
            Thread active=capture;capture=null;++checkGeneration;
            if(active!=null)active.interrupt();
            splitFailure="Window check timed out; tap an icon to retry";
            diagnostic=splitFailure;WindowDiagnostics.remember(diagnostic);
            ready=true;refresh();completeSelection();
        };
        main.postDelayed(checkTimeout,CHECK_DEADLINE_MS);
        capture=new Thread(()->{
            String[] source=null;boolean split=false,confirm=false;
            ArrayList<String[]> candidates=new ArrayList<>();
            int capability=-1;
            String failure="Android 15/16 authorized Shizuku (ADB or root mode) is needed for exact split";
            boolean nativePossible=WindowControls.canCheckSplit()&&ShizukuEnable.windowTaskAccess()&&
                    (WindowControls.popup(app)||FloatActivity.supported(app));
            boolean rootPossible=WindowControls.managedPopup(app);
            if(WindowControls.canCheckSplit()&&ShizukuEnable.windowTaskAccess()){
                try(ShizukuRecents access=new ShizukuRecents(app,"chooser_origin")){
                    String[] result=access.captureOrigin(chooserTask,externalSource,35000);
                    for(int attempt=0;attempt<4&&result!=null&&result.length==1&&result[0].startsWith("Waiting");attempt++){
                        Thread.sleep(150L*(attempt+1));
                        result=access.captureOrigin(chooserTask,externalSource,2500);
                    }
                    if(result!=null&&result.length==4)source=result;
                    else if(result!=null&&result.length==5&&"confirm".equals(result[4])){
                        source=java.util.Arrays.copyOf(result,4);confirm=true;
                    }else if(result!=null&&result.length>1&&"select-source".equals(result[0])&&(result.length-1)%4==0){
                        for(int i=1;i<result.length;i+=4)candidates.add(java.util.Arrays.copyOfRange(result,i,i+4));
                        failure="Choose the original running app";
                    }else failure=result==null?"Could not connect to Shizuku for task information":result[0];
                    capability=access.probeSplit(1500);
                    if(capability!=1&&source!=null&&WindowControls.supportsAutomaticSplit(app))capability=access.probeSplit(2000);
                    split=(source!=null||!candidates.isEmpty());
                    if(split&&capability!=1)failure=capability<0?"Android split capability check unavailable":
                            "Android native exact-split command is unavailable on this firmware";
                }catch(InterruptedException stopped){Thread.currentThread().interrupt();return;}
                catch(RuntimeException unavailable){nativePossible=false;}
            }
            final String[] saved=source;final boolean allowedSplit=split,allowedPopup=nativePossible;
            final String blocked=failure;
            final boolean manualSource=confirm;
            final int probe=capability;
            String label=null;
            if(source!=null)try{label=app.getPackageManager().getApplicationLabel(app.getPackageManager().getApplicationInfo(source[1],0)).toString();}
                catch(Exception unavailable){label=source[1];}
            final String sourceLabel=label;
            String details;
            try{
                details=WindowDiagnostics.describe(app,chooserTask,externalSource,saved,manualSource,probe,rootPossible,allowedPopup,allowedSplit&&probe==1,blocked)+"\nOriginal task candidates: "+candidates.size();
            }catch(RuntimeException unavailable){details="Window check completed: "+blocked;}
            final String checkedDetails=details;
            main.post(()->{
                if(closed||generation!=checkGeneration)return;
                main.removeCallbacks(checkTimeout);checkTimeout=null;capture=null;
                origin=saved;sourceChoices.clear();sourceChoices.addAll(candidates);originLabel=sourceLabel;splitCapable=allowedSplit;splitFailure=blocked;
                confirmSource=manualSource;sourceConfirmed=false;
                if(origin!=null||!sourceChoices.isEmpty())captured=SystemClock.elapsedRealtime();
                if(origin!=null)callerPackage=origin[1];
                nativePopup=allowedPopup;rootPopup=rootPossible;splitProbe=probe;
                diagnostic=checkedDetails;WindowDiagnostics.remember(diagnostic);
                ready=true;refresh();
                completeSelection();
            });
        },"EdgeSwitch chooser window origin");
        capture.start();
    }
    View row(View primary,Ui.Palette colors,ComponentName target,String label,boolean compatible,IntConsumer choose){
        if(target==null)return primary; // In-app preview has no external window.
        LinearLayout group=new LinearLayout(owner);
        group.setOrientation(LinearLayout.HORIZONTAL);group.setGravity(Gravity.CENTER_VERTICAL);
        group.setClipChildren(false);
        group.addView(PickerViews.withLeadingIcon(owner,primary,target),new LinearLayout.LayoutParams(0,-2,1f));
        ImageButton popup=button(colors,false),split=button(colors,true);
        group.addView(popup,iconParams());group.addView(split,iconParams());
        Buttons entry=new Buttons(popup,split,target,label,compatible);buttons.add(entry);
        popup.setOnClickListener(v->requestWindow(POPUP,entry,choose));
        split.setOnClickListener(v->requestWindow(SPLIT,entry,choose));
        describe(entry);return group;
    }
    private boolean selectionVisible(Buttons row){
        if(closed||busy||row==null||!buttons.contains(row)||!row.popup.isShown()||!row.popup.isAttachedToWindow())return false;
        if(!(owner instanceof Activity))return true;
        Activity a=(Activity)owner;
        return !a.isFinishing()&&!a.isDestroyed()&&a.hasWindowFocus();
    }
    void clearSelection(){
        pendingSelection=null;pendingRow=null;awaitingSelection=false;
    }
    private void completeSelection(){
        Runnable action=pendingSelection;Buttons row=pendingRow;clearSelection();refreshStatus();
        if(action!=null&&selectionVisible(row))action.run();
    }
    private void requestWindow(int mode,Buttons row,IntConsumer choose){
        if(closed||busy)return;
        clearSelection();
        if(!row.compatible){notice("This app cannot handle the selected content");return;}
        String blocked=reason(mode,row.target,true);
        if(blocked==null){chooseWindow(mode,row.target,true,choose);return;}
        // First press while checking queues only this row's exact action.
        // A later tap replaces it; dismissing/rebuilding the picker cancels it.
        // When an earlier probe failed, recheck once on this explicit tap.
        if(!ready||(!modeReady(mode)&&WindowControls.canCheckSplit())||
                origin!=null&&SystemClock.elapsedRealtime()-captured>MAX_ORIGIN_AGE){
            pendingRow=row;pendingSelection=()->chooseWindow(mode,row.target,true,choose);
            awaitingSelection=true;
            if(ready)captureSupport();
            refreshStatus();
            notice("Preparing "+(mode==POPUP?"popup":"split screen")+" for "+row.label+"…");
            return;
        }
        notice(blocked);
    }
    private boolean modeReady(int mode){
        return mode==POPUP?rootPopup||nativePopup&&splitCapable:splitCapable;
    }
    private void chooseWindow(int mode,ComponentName target,boolean compatible,IntConsumer choose){
        String blocked=reason(mode,target,compatible);
        if(blocked==null){
            if((mode==SPLIT||mode==POPUP&&!rootPopup)&&origin==null&&!sourceChoices.isEmpty()){
                selectSource(target,mode,choose);return;
            }
            if((mode==SPLIT||mode==POPUP&&!rootPopup)&&confirmSource&&!sourceConfirmed){
                if(!(owner instanceof Activity)||origin==null)return;
                final String[] proposed=origin.clone();
                final String name=originLabel==null?origin[1]:originLabel;
                new android.app.AlertDialog.Builder(owner).setTitle("Confirm original app")
                        .setMessage("Android did not record the original caller. Is "+name+" ("+origin[1]+") the visible app where you opened this content? EdgeSwitch will use only that existing task.")
                        .setNegativeButton("Cancel",null).setPositiveButton(mode==SPLIT?"Yes, split with this app":"Yes, open popup",(d,w)->{
                            if(closed||busy||!java.util.Arrays.equals(proposed,origin)||reason(mode,target,compatible)!=null)return;
                            sourceConfirmed=true;choose.accept(mode);
                        }).show();return;
            }
            choose.accept(mode);return;
        }
        notice(blocked);
        if(ready&&mode==SPLIT&&origin!=null&&SystemClock.elapsedRealtime()-captured>MAX_ORIGIN_AGE)captureSupport();
    }
    /** Candidate task metadata is supplied by authorized Android task access.
     * Referrer extras are only hints, not authority to move a task. */
    private void selectSource(ComponentName target,int mode,IntConsumer choose){
        if(!(owner instanceof Activity))return;
        ArrayList<String[]> choices=new ArrayList<>();
        ArrayList<String> names=new ArrayList<>();
        for(String[] source:sourceChoices){
            if(target.getPackageName().equals(source[1]))continue;
            try{
                android.content.pm.ApplicationInfo a=app.getPackageManager().getApplicationInfo(source[1],0);
                if(!source[3].equals("3:"+a.uid))continue;
                names.add(a.loadLabel(app.getPackageManager())+" ("+source[1]+") · task "+source[0]);
                choices.add(source);
            }catch(Exception unavailable){}
        }
        if(choices.isEmpty()){notice("No matching original task; reopen the chooser from the original app.");return;}
        new android.app.AlertDialog.Builder(owner).setTitle("Choose the original app")
                .setItems(names.toArray(new String[0]),(dialog,which)->{
                    if(closed||busy||SystemClock.elapsedRealtime()-captured>MAX_ORIGIN_AGE)return;
                    origin=choices.get(which).clone();originLabel=names.get(which);callerPackage=origin[1];
                    confirmSource=true;sourceConfirmed=true;
                    diagnostic+="\nExplicitly selected source task: "+origin[0]+" / "+origin[1];WindowDiagnostics.remember(diagnostic);
                    refresh();choose.accept(mode);
                }).setNegativeButton("Cancel",null).show();
    }
    /** Only a deliberate selection; no link, file grant or private share is
     * forwarded to a launcher which has not declared the matching handler. */
    void openAppOnly(ComponentName target,int mode,Runnable opened){
        if(closed||busy||!SavedAppPairs.selectableLauncher(app,target))return;
        clearSelection();
        if(mode!=NORMAL&&reason(mode,target,true)!=null){notice(reason(mode,target,true));return;}
        Runnable launchSelected=()->{
            if(closed||busy||!SavedAppPairs.activeLauncher(app,target)||DhizukuFreezer.owns(app,target.getPackageName())){notice("App could not be enabled.");return;}
            java.util.function.Function<android.os.Bundle,Boolean> dispatch=options->{
                if(!SavedAppPairs.activeLauncher(app,target))return false;
                try{owner.startActivity(AppLaunch.fromSidebar(target),options);AppLaunch.remember(app,target);return true;}
                catch(RuntimeException unavailable){notice("This app could not be opened.");return false;}
            };
            if(mode==NORMAL){
                // Preserve focus after asynchronous enablement.
                withOwnerFocus(()->open(NORMAL,target,dispatch,opened));
            }else open(mode,target,dispatch,opened);
        };
        Runnable proceed=()->{
            if(closed||busy)return;
            selectedThaw=EnableRuleRun.forLaunch(app,target.getPackageName(),AccessibilityDemand.route(target,null),failures->{
                selectedThaw=null;busy=false;if(closed)return;refresh();
                if(failures==0)launchSelected.run();else EnableRuleRun.showBlocked(owner);
            });
            if(selectedThaw==null)launchSelected.run();
            else{busy=true;refresh();selectedThaw.start();}
        };
        if(!EnableRules.enabled(app,target.getPackageName())){
            busy=true;refresh();
            selectedThaw=EnableRuleRun.forExplicitSplit(app,java.util.Collections.singletonList(target.getPackageName()),failures->{
                selectedThaw=null;busy=false;if(closed)return;refresh();
                if(failures==0)proceed.run();else notice("Selected app could not be enabled with existing authorization.");
            });
            selectedThaw.start();
        }else proceed.run();
    }
    private void withOwnerFocus(Runnable action){
        final long deadline=SystemClock.uptimeMillis()+700L;
        main.post(new Runnable(){
            public void run(){
                if(closed||!(owner instanceof Activity))return;
                Activity activity=(Activity)owner;
                if(activity.isFinishing()||activity.isDestroyed())return;
                if(activity.hasWindowFocus())action.run();
                else if(SystemClock.uptimeMillis()<deadline)main.postDelayed(this,35L);
                else notice("Return to the chooser to open the selected app.");
            }
        });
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
    void clearRows(){clearSelection();buttons.clear();}
    void forgetRows(View parent){
        buttons.removeIf(b->{android.view.ViewParent p=b.popup.getParent();while(p!=null){if(p==parent)return true;p=p.getParent();}return false;});
        if(pendingRow!=null&&!buttons.contains(pendingRow))clearSelection();
    }
    View status(Ui.Palette colors){
        splitStatus=Ui.label(owner,"",12,colors.sub);
        splitStatus.setPadding(0,Ui.dp(owner,3),0,Ui.dp(owner,3));
        splitStatus.setOnClickListener(v->{if(ready&&!busy)showDiagnostics();});
        refreshStatus();return splitStatus;
    }
    private void refreshStatus(){
        if(splitStatus==null)return;
        if(!ready){splitStatus.setText(awaitingSelection?"Preparing selected window… You can cancel or choose another app.":"Checking window support in background. Tap either window icon to choose.");splitStatus.setEnabled(false);}
        else if(splitCapable&&splitProbe!=1){splitStatus.setText("Split route needs recheck: "+splitFailure+". Tap the split icon to try safely, or here for details.");splitStatus.setEnabled(!busy);}
        else if(splitCapable&&!sourceChoices.isEmpty()&&origin==null){splitStatus.setText("Split screen: choose the original app when prompted. Tap for details.");splitStatus.setEnabled(!busy);}
        else if(splitCapable&&origin!=null){splitStatus.setText("Split with "+(originLabel==null?origin[1]:originLabel)+(confirmSource?" · confirm first":"")+". Tap for details.");splitStatus.setEnabled(!busy);}
        else {splitStatus.setText("Split unavailable: "+splitFailure+". Tap for details or retry.");splitStatus.setEnabled(!busy);}
    }
    private void showDiagnostics(){
        if(!(owner instanceof Activity)){WindowDiagnostics.copy(app,diagnostic);notice("Window diagnostics copied. Tap to recheck.");captureSupport();return;}
        new android.app.AlertDialog.Builder(owner).setTitle("Window diagnostics")
                .setMessage(diagnostic)
                .setNeutralButton("Copy diagnostics",(d,w)->{WindowDiagnostics.copy(app,diagnostic);notice("Window diagnostics copied.");})
                .setNegativeButton("Close",null).setPositiveButton("Retry",(d,w)->captureSupport()).show();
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
        // All compatible-app rows, including frozen handlers and searched apps,
        // keep both actions visible and selectable. Check capability on tap,
        // rather than hiding every action while an engine is reconnecting.
        view.setEnabled(!closed&&!busy);view.setAlpha(1f);
    }
    private String reason(int mode,ComponentName target,boolean compatible){
        if(!compatible)return "This app cannot handle the selected content";
        if(closed)return "Chooser closed";
        if(busy)return "Another window request is in progress";
        if(target==null)return "No destination app selected";
        // A single-task browser can ignore NEW_DOCUMENT and reuse its source.
        // Do not move that existing source window under the guise of a second app.
        if(origin!=null&&target.getPackageName().equals(origin[1])||mode==POPUP&&origin==null&&target.getPackageName().equals(callerPackage))
            return "The source and destination are the same app";
        if(mode==POPUP){
            if(!ready)return "Checking window support";
            if(rootPopup)return android.provider.Settings.canDrawOverlays(app)?null:"Managed popup needs EdgeSwitch overlay permission";
            if(!nativePopup||!PlatformSplitPair.exactTarget(target.getPackageName()))return "Native popup support not verified or privileged access unavailable";
            return (origin!=null||!sourceChoices.isEmpty())&&SystemClock.elapsedRealtime()-captured<=MAX_ORIGIN_AGE?null:"Original task unavailable; cannot safely recover a rejected native popup";
        }
        if(!ready)return "Checking window support";
        if(!splitCapable||origin==null&&sourceChoices.isEmpty())return splitFailure;
        if(origin==null&&sourceChoices.stream().noneMatch(s->!target.getPackageName().equals(s[1])))return "No different eligible source task";
        if(SystemClock.elapsedRealtime()-captured>MAX_ORIGIN_AGE)return "Original task expired; reopen the chooser";
        if(!PlatformSplitPair.exactTarget(target.getPackageName()))return "This system or launcher task does not support the exact split route";
        return null;
    }
    boolean can(int mode,ComponentName target,boolean compatible){return mode==NORMAL||reason(mode,target,compatible)==null;}
    /** Complete an explicit owner action. The callback revalidates and opens only
     * the original exact Intent; success reports dispatch, not layout success. */
    boolean open(int mode,ComponentName target,java.util.function.Function<android.os.Bundle,Boolean> launch,Runnable opened){
        if(mode==NORMAL){if(!launch.apply(null))return false;opened.run();return true;}
        String reason=reason(mode,target,true);
        if(reason!=null){notice(reason);return false;}
        if((mode==SPLIT||mode==POPUP&&!rootPopup)&&confirmSource&&!sourceConfirmed)return false;
        final String[] source=origin==null||SystemClock.elapsedRealtime()-captured>MAX_ORIGIN_AGE||confirmSource&&!sourceConfirmed?null:origin.clone();
        // Keep EdgeSwitch managed controls, saved geometry and miniature state whenever
        // the owner already authorized that engine. Never choose OS-only just because
        // Shizuku is also running.
        final boolean root=mode==POPUP&&rootPopup;
        final android.os.Bundle launchOptions=mode==POPUP&&!root?NativePopupOptions.create(owner):null;
        if(mode==POPUP&&!root&&launchOptions==null){notice("Android native popup launch options are unavailable.");return false;}
        if(root&&!FreeformOverlayService.prepare(owner)){notice("Could not prepare the existing popup engine.");return false;}
        busy=true;refresh();
        final java.util.concurrent.atomic.AtomicBoolean actuallyOpened=new java.util.concurrent.atomic.AtomicBoolean();
        final BooleanSupplier dispatch=()->{
            FutureTask<Boolean> action=new FutureTask<>(()->{
                if(closed||owner instanceof Activity&&(((Activity)owner).isFinishing()||((Activity)owner).isDestroyed()||!((Activity)owner).hasWindowFocus()))return false;
                if(!launch.apply(launchOptions))return false;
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
                    else {
                        status=PlatformSplitPair.FAILED;
                        if(dispatched&&source!=null&&ShizukuEnable.windowTaskAccess())try(ShizukuRecents access=new ShizukuRecents(app,"chooser_restore")){
                            int recovery=access.completeExact(source,target,false,3000);
                            if(recovery==PlatformSplitPair.POPUP_RETURNED)status=recovery;
                        }
                    }
                }else try(ShizukuRecents access=new ShizukuRecents(app,"chooser_exact")){
                    boolean originValid=source!=null&&access.validateOrigin(source,35000);
                    if(mode==SPLIT&&originValid&&access.probeSplit(3000)!=1)originValid=false;
                    if(originValid){
                        dispatched=dispatch.getAsBoolean();
                        if(dispatched)status=access.completeExact(originValid?source:null,target,mode==SPLIT,3000);
                    }
                }
            }catch(InterruptedException cancelled){Thread.currentThread().interrupt();}
            catch(RuntimeException ignored){}
            final boolean sent=dispatched||actuallyOpened.get();final int result=status;
            if(result==PlatformSplitPair.OPEN){
                // A chooser geometry result must not mutate the regular panel
                // native compatibility preference or change its working engine.
            }
            main.post(()->{
                WindowDiagnostics.remember(diagnostic+"\nLast request: "+(mode==SPLIT?"split":root?"managed popup":"native popup")+" · dispatched="+sent+" · result="+result);
                busy=false;
                if(!closed)refresh();
                if(result==PlatformSplitPair.OPEN)notice(mode==SPLIT?"Verified: source and destination are side by side.":root?"Opened using EdgeSwitch floating controls.":"Opened using Android native popup.");
                else if(result==PlatformSplitPair.POPUP_RETURNED)notice("Android refused "+(mode==SPLIT?"split screen":"popup")+". Returned to the original app.");
                else if(result==PlatformSplitPair.TARGET_NOT_RESIZABLE)notice("Android marked this app as not resizable. The exact content opened fullscreen, not in popup.");
                else if(sent)notice("Android refused the requested "+(mode==SPLIT?"split":"popup")+". The exact content opened normally; no verified window was created.");
                else notice("Window request could not be verified. Tap split status to retry or copy diagnostics. No unrelated app was opened.");
            });
        },"EdgeSwitch selected exact window request").start();
        return true;
    }
    private void notice(String text){Toast.makeText(app,text,Toast.LENGTH_LONG).show();}
    @Override public void close(){closed=true;++checkGeneration;clearSelection();if(checkTimeout!=null)main.removeCallbacks(checkTimeout);checkTimeout=null;if(capture!=null)capture.interrupt();capture=null;if(selectedThaw!=null)selectedThaw.close();selectedThaw=null;buttons.clear();splitStatus=null;sourceChoices.clear();}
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
