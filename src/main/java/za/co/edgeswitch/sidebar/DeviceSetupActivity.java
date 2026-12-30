package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.security.MessageDigest;
import java.util.List;
import rikka.shizuku.Shizuku;

/** On-demand device capability checks, with an explicit Shizuku setup action. */
public final class DeviceSetupActivity extends Activity {
    static final String NEXT_RELEASE="https://github.com/rushiranpise/Shizuku-Next/releases/latest";
    private static final String MANAGER="moe.shizuku.privileged.api";
    private static final String NEXT_SIGNER="06360bb800d1a117c3a22c91a58e638bcd37281cb4d644fcfac5d7238c654293";
    private static final int GRANT=841;
    private TextView manager, capabilities, grant, rescan, completed, online, testSplit, confirmSplit;
    private android.widget.ProgressBar progress;
    private int scanCount;
    private long scanStarted;
    private int pendingChecks, scanGeneration;
    private boolean entered, lastShizukuAllowed;
    private final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    static Intent rescanIntent(Context c){return new Intent(c,DeviceSetupActivity.class).putExtra("explicit_rescan",true);}
    private final Shizuku.OnRequestPermissionResultListener permission=(request,outcome)->{
        if(request==GRANT&&!isDestroyed()&&!isFinishing())runOnUiThread(()->scan(true));
    };
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        Ui.Palette colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(colors.bg);
        scroll.setFitsSystemWindows(true);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,20);body.setPadding(pad,pad,pad,pad);
        scroll.setOnApplyWindowInsetsListener((view,insets)->{
            if(Build.VERSION.SDK_INT>=30){
                android.graphics.Insets safe=insets.getInsets(android.view.WindowInsets.Type.systemBars()
                        |android.view.WindowInsets.Type.displayCutout());
                body.setPadding(pad+safe.left,pad+safe.top,pad+safe.right,pad+safe.bottom);
            }
            return insets;
        });
        scroll.addView(body);
        TextView title=Ui.label(this,"Set up EdgeSwitch",29,colors.text);
        title.setAccessibilityHeading(true);Ui.emphasize(title);Ui.place(this,body,title,0);
        if(EmbeddedEngineEntry.included()){
            Ui.place(this,body,Ui.label(this,"Built-in privileged engine",20,colors.text),10);
            Ui.place(this,body,Ui.label(this,"Pair with Android Wireless debugging or start with root. Other Shizuku apps can use the optional compatibility companion and must approve access individually.",14,colors.sub),6);
            TextView engine=Ui.action(this,"Open built-in engine",false,colors);
            engine.setOnClickListener(v->EmbeddedEngineEntry.open(this));
            Ui.place(this,body,engine,10);
        }
        Ui.place(this,body,Ui.label(this,EmbeddedEngineEntry.included()?"External Shizuku":"Shizuku first",20,colors.text),10);
        manager=Ui.label(this,"Checking Shizuku…",15,colors.sub);Ui.place(this,body,manager,6);
        TextView download=Ui.action(this,"Download Shizuku Next on GitHub",true,colors);
        download.setOnClickListener(v->download());Ui.place(this,body,download,10);
        Ui.place(this,body,Ui.label(this,
                "1. Install Shizuku Next from GitHub. It shares an app ID with regular Shizuku, so it can’t install over a differently signed copy. Keep your existing manager if you prefer.\n"
                +"2. In phone Settings, turn on Developer options and Wireless debugging. In Shizuku Next, follow Pair, then Start. A reboot may require starting it again.\n"
                +"3. Return here and tap Rescan device features, then grant EdgeSwitch access if asked.",14,colors.sub),10);
        grant=Ui.action(this,"Grant EdgeSwitch Shizuku access",false,colors);
        grant.setOnClickListener(v->{
            try{if(Shizuku.pingBinder()&&!ShizukuEnable.allowed())Shizuku.requestPermission(GRANT);}
            catch(RuntimeException unavailable){note("Start Shizuku Next, then check again.");}
        });Ui.place(this,body,grant,8);
        rescan=Ui.action(this,"Rescan device features",false,colors);
        rescan.setOnClickListener(v->scan(true));Ui.place(this,body,rescan,8);
        progress=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(android.view.View.GONE);
        Ui.place(this,body,progress,4);
        completed=Ui.label(this,"",13,colors.sub);Ui.place(this,body,completed,4);
        Ui.place(this,body,Ui.label(this,"Available on this phone",20,colors.text),12);
        capabilities=Ui.label(this,"Checking Android features…",14,colors.sub);
        Ui.place(this,body,capabilities,6);
        testSplit=Ui.action(this,"Test split screen",false,colors);
        testSplit.setOnClickListener(v->startActivity(PopupLaunchActivity.splitTest(this)));
        Ui.place(this,body,testSplit,10);
        TextView windowDiagnostics=Ui.action(this,"Copy window diagnostics",false,colors);
        windowDiagnostics.setOnClickListener(v->{WindowDiagnostics.copy(this,WindowDiagnostics.latest(this));Toast.makeText(this,"Window diagnostics copied.",Toast.LENGTH_SHORT).show();});
        Ui.place(this,body,windowDiagnostics,10);
        confirmSplit=Ui.action(this,"Confirm split screen works on this phone",false,colors);
        confirmSplit.setOnClickListener(v->{
            if(WindowControls.userConfirmedSplit(this)){
                WindowControls.confirmDeviceSplit(this,false);
                render();
                return;
            }
            new AlertDialog.Builder(this).setTitle("Confirm split-screen support")
                    .setMessage("Have you opened two apps side by side using this phone’s own split-screen controls?")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Yes, it works",(dialog,button)->{
                        WindowControls.confirmDeviceSplit(this,true);
                        render();
                    }).show();
        });
        Ui.place(this,body,confirmSplit,10);
        online=Ui.action(this,"Look up split-screen support online",false,colors);
        online.setOnClickListener(v->openOnline(supportUrl(),"Check device support"));
        Ui.place(this,body,online,10);
        TextView done=Ui.action(this,"Continue to EdgeSwitch",true,colors);
        done.setOnClickListener(v->finish());Ui.place(this,body,done,12);
        setContentView(scroll);
        Shizuku.addRequestPermissionResultListener(permission);
    }
    @Override protected void onResume(){
        super.onResume();
        boolean explicit=getIntent().getBooleanExtra("explicit_rescan",false);
        if(explicit)getIntent().removeExtra("explicit_rescan");
        scan(explicit||!entered||lastShizukuAllowed!=ShizukuEnable.allowed());
        entered=true;
    }
    @Override protected void onDestroy(){Shizuku.removeRequestPermissionResultListener(permission);super.onDestroy();}
    private void scan(boolean force){
        boolean running=false;
        try{running=Shizuku.pingBinder();}catch(RuntimeException ignored){}
        boolean allowed=ShizukuEnable.allowed();
        lastShizukuAllowed=allowed;
        String installed=managerName();
        manager.setText(installed+(allowed?" · connected to EdgeSwitch":running?" · grant EdgeSwitch access":" · not connected"));
        grant.setVisibility(running&&!allowed?android.view.View.VISIBLE:android.view.View.GONE);
        if(pendingChecks!=0){render();return;}
        if(!force){render();return;}
        WindowControls.resetReadOnlyProbes();
        scanCount++;
        scanStarted=android.os.SystemClock.uptimeMillis();
        rescan.setEnabled(false);
        progress.setVisibility(android.view.View.VISIBLE);
        completed.setText("Checking device features…");
        render();
        int token=++scanGeneration;
        boolean pixel=NativeSplitRequest.compatible(this);
        boolean shell=allowed&&WindowControls.canCheckSplit();
        pendingChecks=Math.max(1,(pixel?1:0)+(shell?1:0));
        if(!pixel&&!shell){onCheck(token);return;}
        if(pixel)NativeSplitRequest.probe(this,main,result->{
            if(isFinishing()||isDestroyed()||token!=scanGeneration)return;
            WindowControls.rememberPixel(result==NativeSplitRequest.APP_CHANGED);
            onCheck(token);
        });
        if(shell)new Thread(()->{
            int result=-1;
            try(ShizukuRecents access=new ShizukuRecents(this,"setupcheck")){
                result=access.probeSplit(2500);
            }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            final int checked=result;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||token!=scanGeneration)return;
                WindowControls.rememberSplit(checked);
                onCheck(token);
            });
        },"EdgeSwitch device capability check").start();
    }
    private void onCheck(int token){
        if(token!=scanGeneration||--pendingChecks!=0)return;
        pendingChecks=1;
        main.postDelayed(()->{
            if(isFinishing()||isDestroyed()||token!=scanGeneration)return;
            pendingChecks=0;
            finishedScan();
        },Math.max(0,600-(android.os.SystemClock.uptimeMillis()-scanStarted)));
    }
    private void finishedScan(){
        long now=System.currentTimeMillis();
        Ui.prefs(this).edit().putLong(WindowControls.LAST_SCAN,now).apply();
        rescan.setEnabled(true);
        progress.setVisibility(android.view.View.GONE);
        completed.setText("Scan "+scanCount+" complete · "+java.text.DateFormat.getTimeInstance(
                java.text.DateFormat.MEDIUM).format(new java.util.Date(now)));
        render();
    }
    private String managerName(){
        if(EmbeddedShizukuProvider.isEmbedded())return "Built-in privileged engine";
        try{
            PackageInfo info=getPackageManager().getPackageInfo(MANAGER,PackageManager.GET_SIGNING_CERTIFICATES);
            Signature[] certificates=info.signingInfo==null?new Signature[0]:info.signingInfo.getApkContentsSigners();
            for(Signature cert:certificates){
                byte[] digest=MessageDigest.getInstance("SHA-256").digest(cert.toByteArray());
                StringBuilder hex=new StringBuilder();
                for(byte b:digest)hex.append(Integer.toHexString((b&255)|256).substring(1));
                if(NEXT_SIGNER.contentEquals(hex))return "Shizuku Next";
            }
            return "Shizuku-compatible manager";
        }catch(PackageManager.NameNotFoundException absent){return "No Shizuku manager installed";}
        catch(Exception unavailable){return "Shizuku manager signature could not be checked";}
    }
    private void render(){
        DevicePolicyManager dpm=getSystemService(DevicePolicyManager.class);
        boolean dhizuku=dpm!=null&&dpm.isDeviceOwnerApp(DhizukuFreezer.MANAGER);
        boolean supported=WindowControls.splitSupported(this);
        online.setVisibility(supported?android.view.View.GONE:android.view.View.VISIBLE);
        testSplit.setVisibility(WindowControls.canCheckSplit()?android.view.View.VISIBLE:android.view.View.GONE);
        boolean confirmed=WindowControls.userConfirmedSplit(this);
        confirmSplit.setVisibility((!supported||confirmed)&&Build.VERSION.SDK_INT>=24
                ?android.view.View.VISIBLE:android.view.View.GONE);
        confirmSplit.setText(confirmed?"Forget my split-screen confirmation":"Confirm split screen works on this phone");
        capabilities.setText(
                "Sidebar overlay: "+(Settings.canDrawOverlays(this)?"Allowed":"Needs Android overlay permission")
                +"\nSplit screen: "+WindowControls.splitSummary(this)
                +"\nNative pop-up: "+(WindowControls.popup(this)?"Verified":"Not verified; button hidden")
                +"\nApp Usage: "+(AndroidUsageSnapshot.allowed(this)?"Usage Access granted":"Needs Usage Access")
                +"\nNotification capture: "+(LiveNotificationArchive.granted(this)?"Access granted":"Optional Notification Access")
                +"\nDhizuku freezer: "+(dhizuku?"Device owner detected":"Dhizuku isn’t device owner")
                +"\nHome shortcuts: "+(pinSupported()?"Launcher supports pinning":"Launcher doesn’t confirm pinning"));
    }
    private boolean pinSupported(){
        try{
            android.content.pm.ShortcutManager m=getSystemService(android.content.pm.ShortcutManager.class);
            return m!=null&&m.isRequestPinShortcutSupported();
        }catch(RuntimeException unavailable){return false;}
    }
    private String supportUrl(){
        String model=Build.MODEL==null?"":Build.MODEL;
        String maker=Build.MANUFACTURER==null?"":Build.MANUFACTURER;
        if("HONOR".equalsIgnoreCase(maker)&&(model.equalsIgnoreCase("LAB-LX1")||
                model.equalsIgnoreCase("LAB-LX2")||model.equalsIgnoreCase("HONOR X7e")))
            return "https://www.honor.com/sa-en/phones/honor-x7e/spec/";
        return "https://www.google.com/search?q="+Uri.encode(maker+" "+model+" Android "+Build.VERSION.RELEASE+" split-screen official support");
    }
    private void download(){openOnline(NEXT_RELEASE,"Open Shizuku Next download page");}
    private void openOnline(String url,String title){
        new Thread(()->{
            List<WebSearch.Browser> browsers=WebSearch.browsers(this);
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                ResolveInfo preferred=getPackageManager().resolveActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))
                        .addCategory(Intent.CATEGORY_BROWSABLE),PackageManager.MATCH_DEFAULT_ONLY);
                String pkg=preferred==null||preferred.activityInfo==null?null:preferred.activityInfo.packageName;
                for(WebSearch.Browser b:browsers)if(b.pkg.equals(pkg)&&open(b,url))return;
                if(browsers.size()==1&&open(browsers.get(0),url))return;
                if(browsers.isEmpty()){note("Install or enable a browser to continue.");return;}
                String[] names=new String[browsers.size()];
                for(int i=0;i<names.length;i++)names[i]=browsers.get(i).label;
                new AlertDialog.Builder(this).setTitle(title)
                        .setItems(names,(d,w)->{if(!open(browsers.get(w),url))note("Couldn’t open that browser.");})
                        .setNegativeButton("Cancel",null).show();
            });
        },"EdgeSwitch GitHub browser choice").start();
    }
    private boolean open(WebSearch.Browser b,String url){return WebSearch.openBrowser(this,url,b.pkg,true);}
    private void note(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
