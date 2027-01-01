package za.co.edgeswitch.tebza.producer;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.webkit.WebView;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Only creates synthetic remotes inside the disposable emulator's actual publisher WebView. */
public class SeedTest extends Instrumentation {
    public void onCreate(Bundle b){super.onCreate(b);start();}
    static WebView web(View v){
        if(v instanceof WebView)return (WebView)v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            WebView w=web(((ViewGroup)v).getChildAt(i));if(w!=null)return w;
        }
        return null;
    }
    private String evaluate(WebView w,String js)throws Exception{
        CountDownLatch ready=new CountDownLatch(1);AtomicReference<String> response=new AtomicReference<>();
        runOnMainSync(()->w.evaluateJavascript(js,x->{response.set(x);ready.countDown();}));
        if(!ready.await(12,TimeUnit.SECONDS))throw new AssertionError("Publisher JavaScript timed out");
        return response.get();
    }
    public void onStart(){
        Bundle out=new Bundle();int code=Activity.RESULT_CANCELED;
        try{
            Context c=getTargetContext();
            AtomicReference<Activity> resumed=new AtomicReference<>();CountDownLatch ready=new CountDownLatch(1);
            Application app=(Application)c.getApplicationContext();
            app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks(){
              public void onActivityCreated(Activity a,Bundle b){}
              public void onActivityStarted(Activity a){}
              public void onActivityResumed(Activity a){if(a.getClass().getName().endsWith(".Main")){resumed.set(a);ready.countDown();}}
              public void onActivityPaused(Activity a){}
              public void onActivityStopped(Activity a){}
              public void onActivitySaveInstanceState(Activity a,Bundle b){}
              public void onActivityDestroyed(Activity a){}
            });
            c.startActivity(new Intent().setClassName(c.getPackageName(),c.getPackageName()+".Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if(!ready.await(20,TimeUnit.SECONDS))throw new AssertionError("Publisher Activity not resumed");
            AtomicReference<WebView> w=new AtomicReference<>();
            runOnMainSync(()->w.set(web(resumed.get().getWindow().getDecorView())));
            if(w.get()==null)throw new AssertionError("Publisher WebView missing");
            long until=SystemClock.elapsedRealtime()+20000;
            while(!"true".equals(evaluate(w.get(),"typeof save==='function' && typeof tvSave==='function'"))){
                if(SystemClock.elapsedRealtime()>until)throw new AssertionError("Publisher JavaScript not ready");
                SystemClock.sleep(400);
            }
            String answer=evaluate(w.get(),"(function(){for(let i=0;i<100;i++){devices[String(50000+i)]={profile:i===1?14606:1785,name:i===0?'Samsung Smart':i===1?'Home Theatre Room':'IR Remote '+i,type:i===1?'Home theatre':'Smart TV',room:'',brand:'Samsung',model:i===1?'Samsung Home Theatre':'Samsung Smart Remote'};}save();tvName='Android TV';tvMode='wifi';tvAddress='192.0.2.1';tvIP=tvAddress;tvRoom='Bedroom Android TV';live=true;tvPage();document.querySelector('#tvroom').value='Bedroom Android TV';tvSave();live=false;return Object.keys(devices).length===100&&state.tvs.filter(t=>t.name==='Bedroom Android TV').length===1;})()");
            if(!"true".equals(answer))throw new AssertionError("IR/TV persistence failed: "+answer);
            // Let the WebView and native publisher persist the final TV row before
            // Android terminates instrumentation. Do not count a transient JS-only row.
            SystemClock.sleep(1500);
            String saved=evaluate(w.get(),"(function(){const s=JSON.parse(localStorage.pulse);return Object.keys(s.devices||{}).length===100 && s.tvs.some(t=>t.name==='Bedroom Android TV' && t.key);})()");
            if(!"true".equals(saved))throw new AssertionError("Saved IR/TV state not persisted: "+saved);
            out.putString("stream","\nPASS: actual public remote application saved 100 IR remotes and named Android TV via its WebView publisher.\n");
            code=Activity.RESULT_OK;
        }catch(Throwable e){out.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));}
        finish(code,out);
    }
}
