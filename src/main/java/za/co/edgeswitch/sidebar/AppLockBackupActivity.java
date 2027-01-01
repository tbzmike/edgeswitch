package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Explicit, device-authenticated SAF export/import of portable protection rules only. */
public final class AppLockBackupActivity extends Activity {
    private static final int SAVE = 459, OPEN = 460;
    private static final int MAX_BYTES = 256 * 1024, MAX_RULES = 3000;
    private final FreezerDeviceAuth auth = new FreezerDeviceAuth(this,true);
    private boolean busy;
    private TextView save, open;
    private static final String SCOPE = "This backup contains only protected app package and activity names and their authentication/relock choices. It is not encrypted; choose a private location. It never contains screen text, chat identifiers, credentials, biometric information, trusted locations, unlock sessions or security history. Screen-specific rules and trusted contexts must be set up again. Restoring merges valid rules for installed apps without changing your current master switch or mode.";

    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        Ui.Palette palette = new Ui.Palette(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setBackgroundColor(palette.bg);
        int pad=Ui.dp(this,22);
        body.setPadding(pad,pad,pad,pad);
        scroll.addView(body);
        Ui.place(this,body,Ui.label(this,"App Lock backup & restore",26,palette.text),8);
        Ui.place(this,body,Ui.label(this,SCOPE,15,palette.sub),12);
        save=Ui.action(this,"Export protection rules",true,palette);
        open=Ui.action(this,"Restore protection rules",false,palette);
        save.setOnClickListener(v->auth.start("Authenticate to export App Lock rules",ok->{if(ok) choose(SAVE);}));
        open.setOnClickListener(v->auth.start("Authenticate to restore App Lock rules",ok->{if(ok) choose(OPEN);}));
        Ui.place(this,body,save,12); Ui.place(this,body,open,8);
        setContentView(scroll);
    }

    @Override protected void onStop(){auth.cancelCustom();super.onStop();}

    private void choose(int request) {
        if(busy||isFinishing()||isDestroyed()) return;
        Intent intent=new Intent(request==SAVE?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(request==SAVE?"application/json":"*/*");
        if(request==SAVE)intent.putExtra(Intent.EXTRA_TITLE,"EdgeSwitch-AppLock-rules.json");
        try{startActivityForResult(intent,request);}catch(RuntimeException e){toast("Android document picker unavailable.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        auth.result(request,result);
        if((request!=SAVE&&request!=OPEN)||result!=RESULT_OK||data==null||busy)return;
        Uri uri=data.getData();
        if(uri==null||!"content".equals(uri.getScheme())){toast("Select a local document using the document picker.");return;}
        // A picker may stay open indefinitely; authenticate again before accessing its URI.
        auth.start(request==SAVE?"Confirm export of App Lock rules":"Confirm reading App Lock rules",ok->{
            if(ok){if(request==SAVE)write(uri);else read(uri);}
        });
    }

    private static JSONArray ordered(Set<String> values) {
        JSONArray result=new JSONArray();
        for(String value:new TreeSet<>(values)) result.put(value);
        return result;
    }
    private void write(Uri uri) {
        setBusy(true);
        Context app=getApplicationContext();
        new Thread(()->{
            boolean ok=false;
            try {
                Set<String> apps=AppLockConfig.apps(app),features=AppLockConfig.features(app);
                Set<String> keys=new TreeSet<>(apps);keys.addAll(features);
                JSONArray options=new JSONArray();
                for(String key:keys) options.put(new JSONObject().put("key",key)
                        .put("auth",AppLockConfig.authMode(app,key)).put("relock",AppLockConfig.relockSeconds(app,key)));
                JSONObject doc=new JSONObject().put("format","edgeswitch-applock-rules").put("schema",1)
                        .put("apps",ordered(apps)).put("activities",ordered(features)).put("options",options);
                byte[] bytes=doc.toString(2).getBytes(StandardCharsets.UTF_8);
                if(bytes.length<=MAX_BYTES)try(OutputStream out=app.getContentResolver().openOutputStream(uri,"wt")){
                    if(out!=null){out.write(bytes);ok=true;}
                }
            }catch(Exception e){/* no private URI/content in logs */}
            final boolean done=ok;
            runOnUiThread(()->{if(alive()){setBusy(false);toast(done?"Protection rules saved.":"Unable to save backup.");}});
        },"EdgeSwitch-rule-export").start();
    }

    private static Set<String> strings(JSONObject doc,String name) throws Exception {
        JSONArray array=doc.getJSONArray(name);
        if(array.length()>MAX_RULES)throw new IllegalArgumentException("too many rules");
        Set<String> out=new HashSet<>();
        for(int i=0;i<array.length();i++){
            Object value=array.get(i);
            if(!(value instanceof String))throw new IllegalArgumentException("invalid rule");
            String text=(String)value;
            if(text.isEmpty()||text.length()>512)throw new IllegalArgumentException("invalid rule");
            out.add(text);
        }
        return out;
    }
    private static byte[] bounded(InputStream in)throws Exception{
        if(in==null)throw new IllegalArgumentException("unreadable file");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] chunk=new byte[8192];
        for(int n;(n=in.read(chunk))!=-1;){if(out.size()+n>MAX_BYTES)throw new IllegalArgumentException("too large");out.write(chunk,0,n);}
        return out.toByteArray();
    }
    private static Map<String,int[]> options(JSONObject doc,Set<String> apps,Set<String> features)throws Exception{
        Map<String,int[]> result=new HashMap<>();
        JSONArray array=doc.optJSONArray("options");
        if(array==null)return result;
        if(array.length()>MAX_RULES*2)throw new IllegalArgumentException("too many options");
        for(int i=0;i<array.length();i++){
            JSONObject item=array.getJSONObject(i);String key=item.getString("key");
            int auth=item.getInt("auth"),timeout=item.getInt("relock");
            if((!apps.contains(key)&&!features.contains(key))||auth<0||auth>2
                    ||!(timeout==0||timeout==30||timeout==60||timeout==300))throw new IllegalArgumentException("invalid options");
            result.put(key,new int[]{auth,timeout});
        }
        return result;
    }
    private void read(Uri uri) {
        setBusy(true);
        Context app=getApplicationContext();
        new Thread(()->{
            Set<String> apps=null,features=null; Map<String,int[]> options=null;
            try(InputStream in=app.getContentResolver().openInputStream(uri)){
                JSONObject doc=new JSONObject(new String(bounded(in),StandardCharsets.UTF_8));
                if(!"edgeswitch-applock-rules".equals(doc.getString("format"))||doc.getInt("schema")!=1)throw new IllegalArgumentException("format");
                apps=strings(doc,"apps");features=strings(doc,"activities");options=options(doc,apps,features);
            }catch(Exception ignored){apps=null;features=null;options=null;}
            final Set<String> a=apps,f=features; final Map<String,int[]> o=options;
            runOnUiThread(()->{
                if(!alive())return;
                setBusy(false);
                if(a==null||f==null||o==null){toast("Unsupported or damaged App Lock rules backup.");return;}
                new AlertDialog.Builder(this).setTitle("Merge protection rules?")
                    .setMessage(a.size()+" app rules and "+f.size()+" activity rules were found. Only eligible installed apps and valid declared activities will be restored. Existing rules and master/mode settings will be preserved.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Authenticate & restore",(d,w)->
                        auth.start("Authenticate to restore protections",ok->{if(ok) merge(a,f,o);}))
                    .show();
            });
        },"EdgeSwitch-rule-import").start();
    }

    private void merge(Set<String> apps,Set<String> features,Map<String,int[]> options){
        if(!alive()||busy)return;
        setBusy(true);
        // Validate identities in one worker, then merge the current prefs without replacing the master or mode.
        Context app=getApplicationContext();
        new Thread(()->{
            Set<String> excluded=AppLockConfig.excluded(app),validApps=new HashSet<>(),validFeatures=new HashSet<>();
            for(String pkg:apps)if(AppLockConfig.eligible(app,pkg,excluded))validApps.add(pkg);
            for(String entry:features){
                int pos=entry.indexOf('/');
                if(pos>0&&pos==entry.lastIndexOf('/')&&entry.equals(AppLockPolicy.feature(entry.substring(0,pos),entry.substring(pos+1)))&&AppLockConfig.eligible(app,entry.substring(0,pos),excluded)
                        &&AppLockConfig.declared(app,entry.substring(0,pos),entry.substring(pos+1)))validFeatures.add(entry);
            }
            runOnUiThread(()->{
                if(!alive())return;
                if(!auth.ready()){setBusy(false);toast("Phone locked; authenticate again.");return;}
                Set<String> mergedApps=AppLockConfig.apps(this),mergedFeatures=AppLockConfig.features(this);
                int old=mergedApps.size()+mergedFeatures.size();
                Set<String> newlyAdded=new HashSet<>(validApps);newlyAdded.removeAll(mergedApps);
                Set<String> newFeatures=new HashSet<>(validFeatures);newFeatures.removeAll(mergedFeatures);newlyAdded.addAll(newFeatures);
                mergedApps.addAll(validApps);mergedFeatures.addAll(validFeatures);
                if(mergedApps.size()>MAX_RULES||mergedFeatures.size()>MAX_RULES){setBusy(false);toast("Too many protection rules; import cancelled.");return;}
                android.content.SharedPreferences.Editor editor=AppLockConfig.prefs(this).edit()
                        .putStringSet(AppLockConfig.APPS,mergedApps).putStringSet(AppLockConfig.FEATURES,mergedFeatures);
                for(String key:newlyAdded){
                    int[] choice=options.get(key);
                    if(choice!=null)editor.putInt("auth:"+key,choice[0]).putInt("relock:"+key,choice[1]);
                }
                editor.apply();
                setBusy(false);
                toast((mergedApps.size()+mergedFeatures.size()-old)+" new protection rules merged.");
            });
        },"EdgeSwitch-rule-validate").start();
    }

    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private void setBusy(boolean value){busy=value;save.setEnabled(!value);open.setEnabled(!value);}
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    @Override protected void onDestroy(){auth.destroy();super.onDestroy();}
}
