package za.co.edgeswitch.sidebar;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class TebzaRouteTest extends Instrumentation {
    static final String PKG="za.co.tbzmike.pulseir";
    static final Uri URI=Uri.parse("content://"+PKG+".links/items");
    Context c; UiAutomation ui;
    public void onCreate(Bundle b){super.onCreate(b);start();}
    private void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private List<SearchAction> entries(){
        return ShortcutSearch.forApp(c,PKG,"Tebza IR fixture");
    }
    private SearchAction byId(List<SearchAction> rows,String id){
        for(SearchAction a:rows)if(id.equals(a.shortcutId()))return a;
        return null;
    }
    private String shell(String cmd)throws Exception{
        try(ParcelFileDescriptor p=ui.executeShellCommand(cmd);InputStream in=new FileInputStream(p.getFileDescriptor());ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int n;while((n=in.read(b))>=0)out.write(b,0,n);
            return out.toString("UTF-8");
        }
    }
    private boolean contains(AccessibilityNodeInfo n,String text){
        if(n==null)return false;
        if(String.valueOf(n.getText()).contains(text))return true;
        for(int i=0;i<n.getChildCount();i++)if(contains(n.getChild(i),text))return true;
        return false;
    }
    private void open(SearchAction a,String exact)throws Exception{
        require(a!=null,"Missing route "+exact);
        // Use real Android UI activity context, not a forced shell start of the publisher.
        Activity screen=startActivitySync(new Intent().setClassName(c.getPackageName(),c.getPackageName()+".MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        AtomicBoolean opened=new AtomicBoolean();
        runOnMainSync(()->opened.set(a.open(screen)));
        require(opened.get(),"App rejected exact "+exact);
        long until=SystemClock.elapsedRealtime()+15000;
        while(SystemClock.elapsedRealtime()<until){
            if(contains(ui.getRootInActiveWindow(),"Exact route: "+exact))return;
            SystemClock.sleep(200);
        }
        throw new AssertionError("Publisher did not display exact "+exact);
    }
    public void onStart(){
        Bundle out=new Bundle();c=getTargetContext();ui=getUiAutomation();
        int code=Activity.RESULT_CANCELED;
        try{
            List<SearchAction> rows=entries();
            require(rows.stream().filter(a->PulseLinks.remote(a.packageName,a.shortcutId())).count()==101,"Expected all 100 remotes and one scene, no dynamic cap");
            require(byId(rows,"remote-99999")==null,"Invalid URI exposed");
            require("Samsung Smart".equals(byId(rows,"remote-50000").label),"Saved exact name lost");
            require(!byId(rows,"remote-50001").label.equals(byId(rows,"remote-50002").label),"Same-name remotes collapsed");
            require(byId(rows,"feature-Haptics")!=null,"Granular setting missing");
            Map<ActivityInfo,String> launchers=new LinkedHashMap<>();
            ActivityInfo info=c.getPackageManager().getActivityInfo(new ComponentName(PKG,PKG+".Routes"),PackageManager.GET_META_DATA);
            launchers.put(info,"Tebza IR fixture");
            List<SearchAction> catalog=ShortcutSearch.collect(c,launchers,new CancellationSignal(),true);
            require(byId(catalog,"remote-50099")!=null&&byId(catalog,"feature-Haptics")!=null,"Shared search/AI catalog omitted publisher");
            open(byId(catalog,"remote-50000"),"pulseir://open/50000");
            open(byId(catalog,"remote-50099"),"pulseir://open/50099");
            open(byId(catalog,"feature-Haptics"),"pulseir://feature/Haptics");
            open(byId(catalog,"remote-scene-a1"),"pulseir://open/scene-a1");
            c.getContentResolver().call(URI,"rename",null,null);
            require("Lounge Samsung".equals(byId(entries(),"remote-50000").label),"Rename not refreshed");
            SearchAction cached=SavedShortcuts.find(c,ShortcutSearch.key(PKG,"remote-50000"));
            require(cached!=null,"Missing cached publisher ID");
            shell("pm disable-user --user 0 "+PKG);
            long until=SystemClock.elapsedRealtime()+10000;
            while(!SearchAction.frozen(c,PKG)&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(200);
            require(SearchAction.frozen(c,PKG),"App was not frozen");
            require(!cached.open(c),"Tried launch before thaw");
            require(byId(SavedShortcuts.actions(c,Collections.emptyMap()),"remote-50000")!=null,"Frozen cached remote lost");
            shell("pm enable --user 0 "+PKG);
            until=SystemClock.elapsedRealtime()+10000;
            while(SearchAction.frozen(c,PKG)&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(200);
            open(cached,"pulseir://open/50000");
            c.getContentResolver().call(URI,"remove",null,null);
            require(!cached.open(c),"Deleted route launched");
            require(byId(entries(),"remote-50000")==null,"Deleted remote remains visible");
            require(SavedShortcuts.find(c,cached.key)==null,"Deleted cache retained");
            out.putString("stream","\nPASS: 100 named remotes, scene, setting, duplicate names, exact Android launches, renamed/deleted route, frozen cache and thaw-before-open.\n");
            code=Activity.RESULT_OK;
        }catch(Throwable ex){out.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(ex));}
        finally{try{shell("pm enable --user 0 "+PKG);}catch(Exception ignored){}finish(code,out);}
    }
}
