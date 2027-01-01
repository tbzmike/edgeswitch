package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Intent;
import android.os.*;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.*;

/** Opaque challenge. Never launches target again or stores credentials. */
public final class AppLockGateActivity extends Activity {
    static final String TOKEN="lock_request";
    private long token;
    private String key;
    private boolean done,started,foreground,resumed;
    // Native credential prompts must not start while the Activity is still transitioning
    // from another task (Android 14 can evict an unfocused native AuthController client).
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable focusedRequest=()->{
        if(!done&&!started&&resumed&&hasWindowFocus()&&key!=null&&!isFinishing()&&!isDestroyed()){
            started=true;request();
        }
    };
    boolean challengeActive(){return !done&&(foreground||(auth!=null&&auth.pending()));}
    private FreezerDeviceAuth auth;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(Build.VERSION.SDK_INT>=31)getWindow().setHideOverlayWindows(true);
        if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false);
        show(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);show(intent);}
    private void show(Intent i){
        main.removeCallbacks(focusedRequest);
        if(auth!=null)auth.destroy();
        started=false;done=false;
        token=i==null?-1:i.getLongExtra(TOKEN,-1);
        key=AppLockService.attach(this,token);
        if(key==null){finishWithoutGrant();return;}
        auth=new FreezerDeviceAuth(this,key);
        Ui.Palette p=AppLockAppearance.palette(this);
        String pkg=key.contains("/")?key.substring(0,key.indexOf('/')):key,label=pkg;
        try{label=getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString();}catch(Exception ignored){}
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);body.setGravity(Gravity.CENTER);
        int pad=Ui.dp(this,28);body.setPadding(pad,pad,pad,pad);body.setBackgroundColor(p.bg);
        TextView title=Ui.label(this,"App Lock",28,p.text);Ui.emphasize(title);title.setGravity(Gravity.CENTER);
        Ui.place(this,body,title,8);
        TextView note=Ui.label(this,label+(key.contains("/")?" · Protected feature":" · Protected app"),17,p.text);note.setGravity(Gravity.CENTER);
        Ui.place(this,body,note,12);
        TextView unlock=Ui.action(this,AppLockPassword.label(this),true,p);
        unlock.setOnClickListener(v->{
            if(resumed&&hasWindowFocus()&&!done){main.removeCallbacks(focusedRequest);started=true;request();}
            else scheduleFocusedRequest();
        });Ui.place(this,body,unlock,18);
        TextView home=Ui.action(this,"Cancel and go Home",false,p);
        home.setOnClickListener(v->cancel());Ui.place(this,body,home,8);
        setContentView(AppLockAppearance.decorate(this,body,p));scheduleFocusedRequest();
    }
    private void scheduleFocusedRequest(){
        main.removeCallbacks(focusedRequest);
        if(!done&&!started&&resumed&&hasWindowFocus()&&key!=null)main.postDelayed(focusedRequest,220);
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)scheduleFocusedRequest();else main.removeCallbacks(focusedRequest);
    }
    @Override protected void onStart(){super.onStart();foreground=true;}
    @Override protected void onStop(){
        if(auth!=null)auth.cancelCustom();foreground=false;super.onStop();}
    @Override protected void onResume(){super.onResume();resumed=true;scheduleFocusedRequest();}
    @Override protected void onPause(){resumed=false;main.removeCallbacks(focusedRequest);super.onPause();}
    private void request(){
        if(done||!resumed||!hasWindowFocus()||key==null||auth==null||auth.pending())return;
        if(!AppLockConfig.secure(this)){cancel();return;}
        auth.start("Unlock protected app",ok->{
            if(done)return;
            if(ok&&AppLockService.authorize(this,token)){done=true;finishAndRemoveTask();}
            else cancel();
        });
    }
    @Override public void onBackPressed(){cancel();}
    private void cancel(){
        if(done)return;
        done=true;main.removeCallbacks(focusedRequest);
        if(!AppLockService.cancel(this,token))finishAndRemoveTask();
    }
    void finishCancelled(){
        done=true;main.removeCallbacks(focusedRequest);if(auth!=null)auth.destroy();finishAndRemoveTask();
    }
    void retryCancelled(long retry){
        Intent intent=new Intent(this,AppLockGateActivity.class).putExtra(TOKEN,retry);
        setIntent(intent);show(intent);
    }
    void finishWithoutGrant(){
        if(done)return;
        done=true;main.removeCallbacks(focusedRequest);if(auth!=null)auth.destroy();finishAndRemoveTask();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(auth!=null)auth.result(request,result);
    }
    @Override protected void onDestroy(){
        main.removeCallbacks(focusedRequest);
        if(!done)AppLockService.cancel(this,token);
        if(auth!=null)auth.destroy();super.onDestroy();
    }
}
