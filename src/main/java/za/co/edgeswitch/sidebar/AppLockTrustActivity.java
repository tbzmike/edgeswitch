package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/** Non-exported, owner-authenticated trust configuration. No location collection outside this page. */
public final class AppLockTrustActivity extends Activity {
    private static final int LOC_PERMISSION=771, BT_PERMISSION=772;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final FreezerDeviceAuth auth=new FreezerDeviceAuth(this,true);
    private boolean unlocked,permissionPending,visible;
    private CancellationSignal position;
    private Ui.Palette colors;
    private LinearLayout body;

    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        draw();
    }
    @Override protected void onResume(){
        super.onResume();visible=true;
        if(unlocked&&!AppLockTrust.secure(this))unlocked=false;
        if(!isFinishing())draw();
    }
    @Override protected void onPause(){visible=false;super.onPause();}
    @Override protected void onStop(){
        if(auth!=null)auth.cancelCustom();
        cancelPosition();if(!auth.pending())unlocked=false;
        super.onStop();
    }
    @Override protected void onDestroy(){
        cancelPosition();auth.destroy();main.removeCallbacksAndMessages(null);super.onDestroy();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);auth.result(request,result);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);permissionPending=false;
        if(request==LOC_PERMISSION&&!AppLockTrust.locationPermitted(this))toast("Precise location permission is needed to verify Wi-Fi identity or position. App Lock will stay locked.");
        if(request==BT_PERMISSION&&!AppLockTrust.btPermitted(this))toast("Nearby device permission is needed to verify a connected Bluetooth device.");
        if(unlocked)draw();
    }
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    private boolean allowed(){return unlocked&&visible&&AppLockTrust.secure(this);}
    private void unlock(){auth.start("Unlock trusted App Lock settings",ok->{if(!isFinishing()&&!isDestroyed()&&ok){unlocked=true;draw();}});}
    private void info(String text){Ui.place(this,body,Ui.label(this,text,14,colors.sub),8);}
    private void heading(String text){
        TextView title=Ui.label(this,text,19,colors.text);Ui.emphasize(title);Ui.place(this,body,title,18);
    }
    private void button(String label,boolean primary,Runnable action){
        TextView b=Ui.action(this,label,primary,colors);b.setOnClickListener(v->action.run());Ui.place(this,body,b,8);
    }
    private void draw(){
        colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,18);body.setPadding(pad,pad,pad,pad);body.setBackgroundColor(colors.surface);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());
            body.setPadding(pad+bars.left,pad+bars.top,pad+bars.right,pad+bars.bottom);return insets;
        });
        scroll.addView(body);setContentView(scroll);
        heading("Trusted devices and locations");
        if(!unlocked){
            info(AppLockPassword.configured(this)?"Enter your separate App Lock password before viewing or changing trusted contexts.":"Authenticate with the phone’s screen lock before viewing or changing trusted contexts.");
            button("Unlock trusted settings",true,this::unlock);
            button("Back",false,this::finish);return;
        }
        AppLockTrust.Rules rules=AppLockTrust.rules(this);
        info("Optional convenience, not biometric proof. Any saved trusted context can bypass a protected screen’s prompt while the phone is unlocked. Network identity and location are not strong proof of the owner. Leave this off for sensitive apps; relocking normally remains safer.");
        Switch enabled=new Switch(this);enabled.setText("Enable trusted context unlocking");enabled.setTextColor(colors.text);
        enabled.setChecked(AppLockTrust.enabled(this));enabled.setOnCheckedChangeListener((v,on)->{
            if(!allowed()){draw();return;}
            if(on&&!rules.nonempty()){toast("Choose at least one trusted context first.");draw();return;}
            if(on){
                new AlertDialog.Builder(this).setTitle("Allow automatic unlocking?")
                    .setMessage("A person holding your unlocked device can access protected apps while a selected context is trusted. This never unlocks App Lock settings. Enable only on devices and places you control.")
                    .setNegativeButton("Cancel",(d,w)->draw()).setOnCancelListener(d->draw())
                    .setPositiveButton("Enable",(d,w)->save(true,AppLockTrust.rules(this))).show();
            }else save(false,AppLockTrust.rules(this));
        });Ui.place(this,body,enabled,12);
        heading("Trusted Wi-Fi");
        info("Android 12+ only. A validated, active Wi-Fi connection must have the same network name, access point address and authenticated security type. Open, guest, captive-portal, VPN-default or unavailable identities fail locked. Mesh access points must be saved separately. Precise location permission is required by Android to read Wi-Fi identity.");
        button("Add current Wi-Fi connection",false,this::addWifi);
        for(String id:rules.wifi){
            String label=AppLockTrustPolicy.wifiLabel(id);
            button("Remove · "+label,false,()->confirmRemove("Remove trusted Wi-Fi?",()->{
                AppLockTrust.Rules r=AppLockTrust.rules(this);LinkedHashSet<String> w=new LinkedHashSet<>(r.wifi);w.remove(id);
                save(AppLockTrust.enabled(this),new AppLockTrust.Rules(w,r.bluetooth,r.place));
            }));
        }
        heading("Trusted Bluetooth");
        info("Select paired devices. Only a currently connected, still bonded audio/headset profile can bypass authentication; a saved pairing alone is not enough. Other Bluetooth profiles are not treated as proof of connection. Connection loss rechecks the active protected screen.");
        button("Choose paired Bluetooth devices",false,this::chooseBluetooth);
        for(Map.Entry<String,String> item:rules.bluetooth.entrySet()){
            button("Remove · "+item.getValue()+" ("+item.getKey()+")",false,()->confirmRemove("Remove trusted Bluetooth device?",()->{
                AppLockTrust.Rules r=AppLockTrust.rules(this);LinkedHashMap<String,String> b=new LinkedHashMap<>(r.bluetooth);b.remove(item.getKey());
                save(AppLockTrust.enabled(this),new AppLockTrust.Rules(r.wifi,b,r.place));
            }));
        }
        heading("Trusted location · limited");
        info("No background location tracking. The optional rule uses a fresh, accurate, non-mock location already available to Android. If the system cannot provide it while checking a protected screen, authentication is required. A location reading expires after 15 seconds; location is not strong proof of identity.");
        if(rules.place!=null){
            info("One trusted area saved · radius "+rules.place.radius+" m");
            button("Remove trusted location",false,()->confirmRemove("Remove trusted location?",()->{
                AppLockTrust.Rules r=AppLockTrust.rules(this);save(AppLockTrust.enabled(this),new AppLockTrust.Rules(r.wifi,r.bluetooth,null));
            }));
        }
        button("Set trusted location using current position",false,this::addLocation);
        heading("Privacy");
        info("Trust rules are encrypted locally with an Android Keystore key. No credentials, biometrics, location history or network identifiers are uploaded. Trust configuration is kept out of ordinary app backups.");
        button("Clear all trusted contexts",false,()->confirmRemove("Clear all trusted contexts?",()->{
            if(allowed()&&AppLockTrust.clear(this)){toast("Trusted contexts cleared.");draw();}
        }));
        button("Back",false,this::finish);
    }
    private void confirmRemove(String title,Runnable action){
        if(!allowed())return;
        new AlertDialog.Builder(this).setTitle(title).setMessage("Protected apps will no longer trust this context.")
                .setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{if(allowed())action.run();}).show();
    }
    private void save(boolean on,AppLockTrust.Rules r){
        if(!allowed())return;
        if(AppLockTrust.save(this,on,r))toast("Trust settings saved.");
        else toast("Unable to save secure trust settings. Previous rules are unchanged.");
        draw();
    }
    private boolean ensureLocation(){
        if(AppLockTrust.locationPermitted(this))return true;
        if(allowed()){permissionPending=true;requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},LOC_PERMISSION);}
        return false;
    }
    private void addWifi(){
        if(!allowed())return;
        if(Build.VERSION.SDK_INT<31){toast("Current Wi-Fi security type cannot be verified on Android 11. Wi-Fi trust is unavailable.");return;}
        if(!ensureLocation())return;
        String id=AppLockTrust.connectedWifi(this);
        if(id==null){toast("No verified active secure Wi-Fi identity. Connect to your chosen Wi-Fi and ensure Android location is enabled.");return;}
        new AlertDialog.Builder(this).setTitle("Trust this Wi-Fi access point?")
                .setMessage(AppLockTrustPolicy.wifiLabel(id)+"\n\nTrust is only checked on active, authenticated connections. Network identity can still be spoofed.")
                .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
            if(!allowed()||!id.equals(AppLockTrust.connectedWifi(this))){toast("The connection changed; try again.");return;}
            AppLockTrust.Rules r=AppLockTrust.rules(this);LinkedHashSet<String> networks=new LinkedHashSet<>(r.wifi);networks.add(id);
            save(AppLockTrust.enabled(this),new AppLockTrust.Rules(networks,r.bluetooth,r.place));
        }).show();
    }
    private void chooseBluetooth(){
        if(!allowed())return;
        if(!AppLockTrust.btPermitted(this)){
            if(Build.VERSION.SDK_INT>=31){permissionPending=true;requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},BT_PERMISSION);}return;
        }
        Map<String,String> devices=AppLockTrust.bonded(this);
        if(devices.isEmpty()){toast("No paired Bluetooth devices found. Pair the desired device in Android settings.");return;}
        AppLockTrust.Rules r=AppLockTrust.rules(this);
        ArrayList<String> ids=new ArrayList<>(devices.keySet());
        String[] labels=new String[ids.size()];boolean[] checked=new boolean[ids.size()];
        for(int i=0;i<ids.size();i++){String id=ids.get(i);labels[i]=devices.get(id)+" ("+id+")";checked[i]=r.bluetooth.containsKey(id);}
        new AlertDialog.Builder(this).setTitle("Trust selected paired devices")
                .setMultiChoiceItems(labels,checked,(d,i,on)->checked[i]=on).setNegativeButton("Cancel",null)
                .setPositiveButton("Save",(d,w)->{
            if(!allowed())return;
            AppLockTrust.Rules prior=AppLockTrust.rules(this);LinkedHashMap<String,String> selected=new LinkedHashMap<>(prior.bluetooth);
            Map<String,String> live=AppLockTrust.bonded(this);
            for(int i=0;i<ids.size();i++){String id=ids.get(i);if(checked[i]&&live.containsKey(id))selected.put(id,live.get(id));else selected.remove(id);}
            save(AppLockTrust.enabled(this),new AppLockTrust.Rules(prior.wifi,selected,prior.place));
        }).show();
    }
    private void cancelPosition(){
        CancellationSignal p=position;position=null;if(p!=null)p.cancel();
    }
    private void addLocation(){
        if(!allowed()||!ensureLocation())return;
        Location fix=AppLockTrust.currentCachedLocation(this);
        if(fix!=null){chooseRadius(fix);return;}
        LocationManager lm=getSystemService(LocationManager.class);
        if(lm==null||!lm.isLocationEnabled()){toast("Enable Android location first.");return;}
        // A single explicit foreground request to configure the rule, not ongoing location work.
        String provider=lm.isProviderEnabled(LocationManager.GPS_PROVIDER)?LocationManager.GPS_PROVIDER:LocationManager.NETWORK_PROVIDER;
        cancelPosition();CancellationSignal attempt=new CancellationSignal();position=attempt;
        toast("Requesting one current location. Keep this settings screen open.");
        try{
            lm.getCurrentLocation(provider,attempt,getMainExecutor(),l->{
                if(position!=attempt)return;
                position=null;
                if(!allowed())return;
                Location now=AppLockTrust.validLocation(l);
                if(now==null){toast("No fresh, sufficiently accurate position. Try outdoors or use a trusted network.");return;}
                chooseRadius(now);
            });
            main.postDelayed(()->{
                if(position==attempt){cancelPosition();if(allowed())toast("Location verification timed out. No rule was created.");}
            },15_000);
        }catch(RuntimeException unavailable){cancelPosition();toast("Location is unavailable.");}
    }
    private void chooseRadius(Location fix){
        if(!allowed()||AppLockTrust.validLocation(fix)==null)return;
        int[] values={75,100,200,500,1000,5000};String[] choices={"75 m","100 m","200 m","500 m","1 km","5 km"};
        int[] selected={1};
        new AlertDialog.Builder(this).setTitle("Choose trusted area radius")
                .setSingleChoiceItems(choices,selected[0],(d,i)->selected[0]=i)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
                    if(!allowed())return;
                    if(AppLockTrust.validLocation(fix)==null){toast("The position has expired. Request it again.");return;}
                    AppLockTrust.Rules r=AppLockTrust.rules(this);
                    save(AppLockTrust.enabled(this),new AppLockTrust.Rules(r.wifi,r.bluetooth,new AppLockTrust.Place(fix.getLatitude(),fix.getLongitude(),values[selected[0]])));
                }).show();
    }
}
