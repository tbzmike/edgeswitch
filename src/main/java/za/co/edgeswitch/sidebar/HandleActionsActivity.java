package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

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
            if((config(this)&choices[i])!=0)launch(this,choices[i]);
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
    private static String label(int action){
        switch(action){
            case HandleActionsPolicy.CALCULATOR:return "Calculator";
            case HandleActionsPolicy.SCANNER:return "QR and barcode scanner";
            case HandleActionsPolicy.SEARCH:return "Search phone";
            case HandleActionsPolicy.WIFI:return "Wi-Fi settings";
            case HandleActionsPolicy.BLUETOOTH:return "Bluetooth settings";
            case HandleActionsPolicy.SETTINGS:return "Android settings";
            default:throw new IllegalArgumentException("Unknown action");
        }
    }
    static void configure(Activity activity){
        int initial=config(activity);
        int[] options=HandleActionsPolicy.selected(HandleActionsPolicy.CALCULATOR|HandleActionsPolicy.SCANNER
                |HandleActionsPolicy.SEARCH|HandleActionsPolicy.WIFI|HandleActionsPolicy.BLUETOOTH|HandleActionsPolicy.SETTINGS);
        boolean[] checked=new boolean[options.length];
        String[] labels=new String[options.length];
        for(int i=0;i<options.length;i++){
            checked[i]=(initial&options[i])!=0;
            labels[i]=label(options[i]);
        }
        new AlertDialog.Builder(activity).setTitle(LABEL)
                .setMultiChoiceItems(labels,checked,(d,i,on)->checked[i]=on)
                .setPositiveButton("Save actions",(d,w)->{
                    int mask=0;
                    for(int i=0;i<options.length;i++)if(checked[i])mask|=options[i];
                    Ui.prefs(activity).edit().putInt(HandleActionsPolicy.PREF,mask).apply();
                }).setNegativeButton("Cancel",null)
                .setNeutralButton("Turn off",(d,w)->Ui.prefs(activity).edit().remove(HandleActionsPolicy.PREF).apply())
                .show();
    }
    static boolean launch(Context c,int action){
        if(!unlocked(c))return false;
        Intent intent;
        switch(action){
            case 0:intent=new Intent(c,HandleActionsActivity.class);break;
            case HandleActionsPolicy.CALCULATOR:intent=new Intent(c,CalculatorActivity.class);break;
            case HandleActionsPolicy.SCANNER:intent=new Intent(c,BarcodeScannerActivity.class);break;
            case HandleActionsPolicy.SEARCH:
                intent=new Intent(c,OpenSearchActivity.class).setAction(OpenSearchActivity.ACTION);break;
            case HandleActionsPolicy.WIFI:intent=new Intent(Settings.ACTION_WIFI_SETTINGS);break;
            case HandleActionsPolicy.BLUETOOTH:intent=new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);break;
            case HandleActionsPolicy.SETTINGS:intent=new Intent(Settings.ACTION_SETTINGS);break;
            default:return false;
        }
        try {
            if(!(c instanceof Activity)||action!=HandleActionsPolicy.SEARCH)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if(action!=HandleActionsPolicy.SEARCH)intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            c.startActivity(intent);
            return true;
        }catch(RuntimeException unavailable){
            Toast.makeText(c,action==0?"Could not open swipe up actions.":"Android couldn’t open "+label(action)+".",Toast.LENGTH_SHORT).show();
            return false;
        }
    }
}
