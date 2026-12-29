package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Opaque private activity; only the Android OS receives authentication credentials. */
public final class AppLockPreflightActivity extends Activity {
    private AppLockController.Request request;
    private FreezerDeviceAuth auth;
    private boolean started,receiverRegistered,completed;
    private final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable expiry=this::cancel;
    private final BroadcastReceiver screenOff=new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent i){cancel();}
    };
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(Build.VERSION.SDK_INT>=31)getWindow().setHideOverlayWindows(true);
        request=state==null?AppLockController.attach(getIntent().getStringExtra("app_lock_request")):null;
        if(request==null){finish();return;}
        if(Build.VERSION.SDK_INT>=33)registerReceiver(screenOff,new IntentFilter(Intent.ACTION_SCREEN_OFF),Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screenOff,new IntentFilter(Intent.ACTION_SCREEN_OFF));
        receiverRegistered=true;
        Ui.Palette p=new Ui.Palette(this);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setBackgroundColor(p.bg);body.setFitsSystemWindows(true);
        int pad=Ui.dp(this,24);body.setPadding(pad,pad,pad,pad);
        Ui.place(this,body,Ui.label(this,"App Lock",24,p.text),8);
        Ui.place(this,body,Ui.label(this,"Authenticate to open the protected destination.",16,p.sub),8);
        TextView close=Ui.action(this,"Cancel",false,p);
        close.setOnClickListener(v->cancel());Ui.place(this,body,close,8);
        setContentView(body);
        auth=new FreezerDeviceAuth(this,request.key);
        main.postDelayed(expiry,Math.max(1,request.deadline-android.os.SystemClock.elapsedRealtime()));
    }
    @Override protected void onPostResume() {
        super.onPostResume();
        if(started||request==null||isFinishing())return;
        started=true;
        if(!auth.ready()){cancel();return;}
        auth.start("Unlock protected app",ok->{
            if(completed||isFinishing()||isDestroyed())return;
            completed=true;
            AppLockController.complete(request,ok);
            finish();
        });
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(auth!=null)auth.result(code,result);
    }
    @Override public void onBackPressed(){cancel();}
    private void cancel(){
        if(!completed){completed=true;AppLockController.complete(request,false);}
        finish();
    }
    @Override protected void onDestroy(){
        main.removeCallbacks(expiry);
        if(auth!=null)auth.destroy();
        if(receiverRegistered)unregisterReceiver(screenOff);
        if(!completed)AppLockController.complete(request,false);
        super.onDestroy();
    }
}
