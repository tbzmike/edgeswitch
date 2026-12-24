package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

public final class HandleActionsActivity extends Activity {
    static final String LABEL="Swipe up actions";
    private AlertDialog menu;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(!unlocked(this)){finish();return;}
        int[] choices=HandleActionsPolicy.selected(config(this));
        if(choices.length<2){finish();return;}
        String[] labels=new String[choices.length];
        for(int i=0;i<choices.length;i++)labels[i]=label(choices[i]);
        menu=new AlertDialog.Builder(this).setTitle(LABEL).setItems(labels,(dialog,i)->{
            int action=choices[i];
            if((config(this)&action)!=0){
                if(HandleActionsPolicy.needsAccessibility(action)){
                    // Screenshot, shade and Recents should target the underlying
                    // screen, not the swipe-up selection dialog.
                    Context app=getApplicationContext();
                    finish();
                    new Handler(Looper.getMainLooper()).postDelayed(()->launch(app,action),300);
                    return;
                }
                launch(this,action);
            }
            finish();
        }).setNegativeButton("Cancel",(d,w)->finish())
                .setOnCancelListener(d->finish()).create();
        menu.show();
    }
    @Override protected void onStop(){
        super.onStop();
        if(!isChangingConfigurations())finish();
    }
    @Override protected void onDestroy(){if(menu!=null)menu.dismiss();super.onDestroy();}
    static boolean unlocked(Context c){
        KeyguardManager locks=c.getSystemService(KeyguardManager.class);
        return ManualData.interactive(c)&&locks!=null&&!locks.isKeyguardLocked();
    }
    static int config(Context c){return HandleActionsPolicy.safe(Ui.prefs(c).getInt(HandleActionsPolicy.PREF,0));}
    static String label(int action){
        switch(action){
            case HandleActionsPolicy.CALCULATOR:return "Calculator";
            case HandleActionsPolicy.SCANNER:return "QR and barcode scanner";
            case HandleActionsPolicy.SEARCH:return "Search phone";
            case HandleActionsPolicy.WIFI:return "Wi-Fi settings";
            case HandleActionsPolicy.BLUETOOTH:return "Bluetooth settings";
            case HandleActionsPolicy.SETTINGS:return "Android settings";
            case HandleActionsPolicy.MEDIA_PLAY_PAUSE:return "Play / pause media";
            case HandleActionsPolicy.MEDIA_NEXT:return "Next track";
            case HandleActionsPolicy.MEDIA_PREVIOUS:return "Previous track";
            case HandleActionsPolicy.VOLUME_UP:return "Media volume up";
            case HandleActionsPolicy.VOLUME_DOWN:return "Media volume down";
            case HandleActionsPolicy.VOLUME_MUTE:return "Mute / unmute media";
            case HandleActionsPolicy.VOLUME_PANEL:return "Volume controls";
            case HandleActionsPolicy.DIALER:return "Phone dialer";
            case HandleActionsPolicy.ALARMS:return "Alarms";
            case HandleActionsPolicy.HOME:return "Home screen";
            case HandleActionsPolicy.RECENTS:return "Android Recents";
            case HandleActionsPolicy.NOTIFICATIONS:return "Notification shade";
            case HandleActionsPolicy.QUICK_SETTINGS:return "Quick settings";
            case HandleActionsPolicy.LOCK_SCREEN:return "Lock screen";
            case HandleActionsPolicy.SCREENSHOT:return "Screenshot";
            case HandleActionsPolicy.TORCH:return "Toggle flashlight";
            case HandleActionsPolicy.INTERNET:return "Internet controls";
            case HandleActionsPolicy.DISPLAY:return "Display settings";
            case HandleActionsPolicy.BATTERY:return "Battery saver settings";
            case HandleActionsPolicy.NFC:return "NFC settings";
            case HandleActionsPolicy.LOCATION:return "Location settings";
            case HandleActionsPolicy.AIRPLANE:return "Airplane mode settings";
            case HandleActionsPolicy.VPN:return "VPN settings";
            case HandleActionsPolicy.MOBILE_NETWORK:return "Mobile network settings";
            default:throw new IllegalArgumentException("Unknown action");
        }
    }
    static void configure(Activity activity){
        int initial=config(activity);
        List<Integer> available=new ArrayList<>();
        for(int action:HandleActionsPolicy.selected(HandleActionsPolicy.ALL)){
            // Preserve previously selected unavailable options so they can be removed.
            if((initial&action)!=0||available(activity,action))available.add(action);
        }
        int[] options=new int[available.size()];
        boolean[] checked=new boolean[options.length];
        String[] labels=new String[options.length];
        for(int i=0;i<options.length;i++){
            options[i]=available.get(i);
            checked[i]=(initial&options[i])!=0;
            labels[i]=label(options[i])+(HandleActionsPolicy.needsAccessibility(options[i])?" (Accessibility)":"");
        }
        new AlertDialog.Builder(activity).setTitle(LABEL)
                .setMultiChoiceItems(labels,checked,(d,i,on)->checked[i]=on)
                .setPositiveButton("Save actions",(d,w)->{
                    int mask=0;
                    for(int i=0;i<options.length;i++)if(checked[i])mask|=options[i];
                    Ui.prefs(activity).edit().putInt(HandleActionsPolicy.PREF,mask).apply();
                    if((mask&HandleActionsPolicy.ACCESSIBILITY)!=0&&!ForegroundEnableService.enabled(activity)){
                        new AlertDialog.Builder(activity).setTitle("Optional Accessibility controls")
                            .setMessage("Android Recents, notifications, Quick settings, lock screen and screenshot need EdgeSwitch app-launch rules enabled in Android Accessibility. EdgeSwitch performs them only after you choose the action. It does not read screen content or capture screenshot files itself.")
                            .setPositiveButton("Accessibility settings",(x,y)->openAccessibility(activity))
                            .setNegativeButton("Later",null).show();
                    }
                }).setNegativeButton("Cancel",null)
                .setNeutralButton("Turn off",(d,w)->Ui.prefs(activity).edit().remove(HandleActionsPolicy.PREF).apply())
                .show();
    }
    private static void openAccessibility(Context c){
        try{c.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
        catch(RuntimeException ignored){fail(c,"Open Android Accessibility settings to enable EdgeSwitch app-launch rules.");}
    }
    private static boolean available(Context c,int action){
        if(action==HandleActionsPolicy.TORCH)
            return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH);
        if(action==HandleActionsPolicy.NFC&&!c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_NFC))return false;
        if(action==HandleActionsPolicy.MOBILE_NETWORK&&!c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY))return false;
        // These are local controls, not external activities.
        if(HandleActionsPolicy.needsAccessibility(action)||mediaKey(action)!=0||volumeDirection(action)!=Integer.MIN_VALUE)return true;
        Intent intent=activityIntent(c,action);
        return intent!=null&&(intent.resolveActivity(c.getPackageManager())!=null
                ||panelFallback(action)!=null&&new Intent(panelFallback(action)).resolveActivity(c.getPackageManager())!=null);
    }
    private static String panelFallback(int action){
        return action==HandleActionsPolicy.VOLUME_PANEL?Settings.ACTION_SOUND_SETTINGS:
                action==HandleActionsPolicy.INTERNET?Settings.ACTION_WIRELESS_SETTINGS:null;
    }
    private static Intent activityIntent(Context c,int action){
        switch(action){
            case 0:return new Intent(c,HandleActionsActivity.class);
            case HandleActionsPolicy.CALCULATOR:return new Intent(c,CalculatorActivity.class);
            case HandleActionsPolicy.SCANNER:return new Intent(c,BarcodeScannerActivity.class);
            case HandleActionsPolicy.SEARCH:return new Intent(c,OpenSearchActivity.class).setAction(OpenSearchActivity.ACTION);
            case HandleActionsPolicy.WIFI:return new Intent(Settings.ACTION_WIFI_SETTINGS);
            case HandleActionsPolicy.BLUETOOTH:return new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
            case HandleActionsPolicy.SETTINGS:return new Intent(Settings.ACTION_SETTINGS);
            case HandleActionsPolicy.VOLUME_PANEL:return new Intent(Build.VERSION.SDK_INT>=29?Settings.Panel.ACTION_VOLUME:Settings.ACTION_SOUND_SETTINGS);
            case HandleActionsPolicy.DIALER:return new Intent(Intent.ACTION_DIAL);
            case HandleActionsPolicy.ALARMS:return new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            case HandleActionsPolicy.HOME:return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            case HandleActionsPolicy.TORCH:return new Intent(c,HandleTorchActivity.class);
            case HandleActionsPolicy.INTERNET:return new Intent(Build.VERSION.SDK_INT>=29?Settings.Panel.ACTION_INTERNET_CONNECTIVITY:Settings.ACTION_WIRELESS_SETTINGS);
            case HandleActionsPolicy.DISPLAY:return new Intent(Settings.ACTION_DISPLAY_SETTINGS);
            case HandleActionsPolicy.BATTERY:return new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS);
            case HandleActionsPolicy.NFC:return new Intent(Settings.ACTION_NFC_SETTINGS);
            case HandleActionsPolicy.LOCATION:return new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
            case HandleActionsPolicy.AIRPLANE:return new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS);
            case HandleActionsPolicy.VPN:return new Intent(Settings.ACTION_VPN_SETTINGS);
            case HandleActionsPolicy.MOBILE_NETWORK:return new Intent(Settings.ACTION_DATA_ROAMING_SETTINGS);
            default:return null;
        }
    }
    private static int mediaKey(int action){
        switch(action){
            case HandleActionsPolicy.MEDIA_PLAY_PAUSE:return KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
            case HandleActionsPolicy.MEDIA_NEXT:return KeyEvent.KEYCODE_MEDIA_NEXT;
            case HandleActionsPolicy.MEDIA_PREVIOUS:return KeyEvent.KEYCODE_MEDIA_PREVIOUS;
            default:return 0;
        }
    }
    private static int volumeDirection(int action){
        switch(action){
            case HandleActionsPolicy.VOLUME_UP:return AudioManager.ADJUST_RAISE;
            case HandleActionsPolicy.VOLUME_DOWN:return AudioManager.ADJUST_LOWER;
            case HandleActionsPolicy.VOLUME_MUTE:return AudioManager.ADJUST_TOGGLE_MUTE;
            default:return Integer.MIN_VALUE;
        }
    }
    private static boolean fail(Context c,String message){
        Toast.makeText(c,message,Toast.LENGTH_SHORT).show();return false;
    }
    static boolean launch(Context c,int action){
        if(!unlocked(c)||action!=0&&(!HandleActionsPolicy.single(action)||(config(c)&action)==0))return false;
        try{
            if(HandleActionsPolicy.needsAccessibility(action)){
                if(ForegroundEnableService.performHandleAction(action))return true;
                if(!ForegroundEnableService.enabled(c))
                    return fail(c,"Enable EdgeSwitch app-launch rules in Android Accessibility to use "+label(action)+".");
                return fail(c,"Android cannot perform "+label(action)+" on this device right now.");
            }
            int media=mediaKey(action),volume=volumeDirection(action);
            if(media!=0||volume!=Integer.MIN_VALUE){
                AudioManager audio=c.getSystemService(AudioManager.class);
                if(audio==null)return fail(c,"Android audio controls are unavailable.");
                if(media!=0){
                    // System media-button routing; no listening, recording or playback by EdgeSwitch.
                    long now=SystemClock.uptimeMillis();
                    audio.dispatchMediaKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_DOWN,media,0));
                    audio.dispatchMediaKeyEvent(new KeyEvent(now,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,media,0));
                }else{
                    if(audio.isVolumeFixed())return fail(c,"Media volume is fixed on this device.");
                    // The explicit Volume controls action opens Android's panel.
                    // A direct gesture must not cover the handle with a volume overlay.
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,volume,0);
                }
                return true;
            }
            if(action!=0&&!available(c,action))return fail(c,label(action)+" is not available on this phone.");
            Intent intent=activityIntent(c,action);
            if(intent==null)return false;
            if(!(c instanceof Activity)||action!=HandleActionsPolicy.SEARCH)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if(action!=HandleActionsPolicy.SEARCH)intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            try{c.startActivity(intent);}
            catch(android.content.ActivityNotFoundException unsupported){
                // Android 10+ panel activities are optional on certain ROMs.
                String fallback=panelFallback(action);
                if(fallback==null)throw unsupported;
                c.startActivity(new Intent(fallback).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
            return true;
        }catch(RuntimeException unavailable){
            return fail(c,action==0?"Could not open swipe up actions.":"Android couldn’t open "+label(action)+".");
        }
    }
}
