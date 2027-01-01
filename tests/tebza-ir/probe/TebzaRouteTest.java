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
    Context c; UiAutomation ui; boolean real;
    public void onCreate(Bundle b){super.onCreate(b);real=b!=null&&"yes".equals(b.getString("real"));start();}
    private void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private List<SearchAction> entries(){
        return ShortcutSearch.forApp(c,PKG,"Tebza IR fixture");
    }
    private SearchAction byId(List<SearchAction> rows,String id){
        for(SearchAction a:rows)if(id.equals(a.shortcutId()))return a;
        return null;
    }
    private SearchAction catalogId(SidebarService.Catalog catalog,String id){
        if(catalog==null)return null;
        for(SidebarService.Entry row:catalog.items)if(row.action!=null&&id.equals(row.action.shortcutId()))return row.action;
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
    private void checkpoint(String message){Bundle b=new Bundle();b.putString("stream","\nCHECK: "+message+"\n");sendStatus(1,b);}
    private void open(SearchAction a,String exact)throws Exception{openExpected(a,exact,"Exact route: "+exact);}
    private void openExpected(SearchAction a,String exact,String expected)throws Exception{
        require(a!=null,"Missing route "+exact);
        // Use real Android UI activity context, not a forced shell start of the publisher.
        checkpoint("Opening "+exact);
        // Simulate a user who already completed initial setup, so its delayed onboarding cannot steal focus.
        GettingStarted.store(c).edit().putBoolean(GettingStarted.SEEN,true).commit();
        WhatsNew.seen(c);
        c.startActivity(new Intent().setClassName(c.getPackageName(),c.getPackageName()+".MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
        long visible=SystemClock.elapsedRealtime()+15000;
        boolean foreground=false;
        while(SystemClock.elapsedRealtime()<visible){
            if(java.util.Arrays.stream(shell("dumpsys activity activities").split("\\n")).anyMatch(line->(line.contains("mResumedActivity")||line.contains("topResumedActivity"))&&line.contains(c.getPackageName()))){foreground=true;break;}
            AccessibilityNodeInfo node=ui.getRootInActiveWindow();
            if(node!=null&&c.getPackageName().contentEquals(node.getPackageName())){foreground=true;break;}
            SystemClock.sleep(250);
        }
        require(foreground,"EdgeSwitch did not become foreground");
        require(a.open(c),"App rejected exact "+exact);
        long until=SystemClock.elapsedRealtime()+15000;
        while(SystemClock.elapsedRealtime()<until){
            if(contains(ui.getRootInActiveWindow(),expected))return;
            SystemClock.sleep(200);
        }
        throw new AssertionError("Publisher did not display exact "+exact);
    }
    public void onStart(){
        Bundle out=new Bundle();c=getTargetContext();ui=getUiAutomation();
        int code=Activity.RESULT_CANCELED;
        try{
            checkpoint("Reading publisher rows");
            List<SearchAction> rows=entries();
            checkpoint("Read "+rows.size()+" rows");
            if(real){
                long publishedUntil=SystemClock.elapsedRealtime()+15000;
                while(rows.stream().filter(a->PulseLinks.remote(a.packageName,a.shortcutId())).count()!=101
                        && SystemClock.elapsedRealtime()<publishedUntil){
                    SystemClock.sleep(300);rows=entries();
                }
                require(rows.stream().filter(a->PulseLinks.remote(a.packageName,a.shortcutId())).count()==101,
                        "Actual publisher must expose all 100 IR names and one Android TV; got "+rows.stream().filter(a->PulseLinks.remote(a.packageName,a.shortcutId())).count());
                SearchAction ir=byId(rows,"remote-50000"),tv=null;
                for(SearchAction a:rows)if("Bedroom Android TV".equals(a.label)&&a.shortcutId().startsWith("remote-tv-"))tv=a;
                require(ir!=null&&"Samsung Smart".equals(ir.label)&&tv!=null,"Actual publisher omitted named IR or Android TV");
                SearchAction theatre=byId(rows,"remote-50001");
                require(theatre!=null&&"Home Theatre Room".equals(theatre.label),"Actual home theatre missing");
                require("device_art_tv".equals(ir.publisherIcon())&&"device_art_tv".equals(tv.publisherIcon())
                        &&"device_art_theatre".equals(theatre.publisherIcon()),"Actual publisher did not expose the correct device-art metadata");
                ResultAvatars.Picture pictureTv=ResultAvatars.load(c,ir),pictureTheatre=ResultAvatars.load(c,theatre);
                require(pictureTv.bitmap!=null&&pictureTheatre.bitmap!=null&&!pictureTv.bitmap.sameAs(pictureTheatre.bitmap),
                        "Actual TV and home theatre artwork was missing or identical");
                require("device_art_theatre".equals(SavedShortcuts.find(c,theatre.key).publisherIcon()),"Actual artwork wasn't persisted");
                checkpoint("Actual TV, theatre and Android TV icons read from the signed app's drawable resources");
                Map<ActivityInfo,String> launchers=new LinkedHashMap<>();
                Intent launch=c.getPackageManager().getLaunchIntentForPackage(PKG);
                require(launch!=null&&launch.getComponent()!=null,"Actual remote launcher missing");
                ActivityInfo launcher=c.getPackageManager().getActivityInfo(launch.getComponent(),PackageManager.GET_META_DATA);
                launchers.put(launcher,"Tebza IR");
                List<SearchAction> catalog=ShortcutSearch.collect(c,launchers,new CancellationSignal(),true);
                require(byId(catalog,ir.shortcutId())!=null&&byId(catalog,tv.shortcutId())!=null,"Actual shared search catalog missing IR or Android TV");
                SidebarService.Catalog empty=new SidebarService.Catalog(Collections.emptyList(),Collections.emptyMap(),Collections.emptyList(),Collections.emptyList(),false);
                SidebarService.Catalog reopened=SidebarService.refreshRemotePublisherCatalog(c,empty,new CancellationSignal());
                require(catalogId(reopened,ir.shortcutId())!=null&&catalogId(reopened,tv.shortcutId())!=null,"Panel reopen failed to refresh actual IR/TV names into previously empty catalog");
                openExpected(theatre,"pulseir://open/50001","Home Theatre Room");
                openExpected(ir,"pulseir://open/50000","Samsung Smart");
                String tvUri=tv.publicIntent().getDataString();
                openExpected(tv,tvUri,"192.0.2.1");
                out.putString("stream","\nPASS: actual public remote APK saved 100 named IR remotes and Android TV, both visible in shared search and exact foreground launch.\n");
                code=Activity.RESULT_OK;return;
            }
            require(rows.stream().filter(a->PulseLinks.remote(a.packageName,a.shortcutId())).count()==102,"Expected all 100 IR remotes, Android TV and one scene, no dynamic cap");
            require(byId(rows,"remote-99999")==null,"Invalid URI exposed");
            require("Samsung Smart".equals(byId(rows,"remote-50000").label),"Saved exact name lost");
            require(!byId(rows,"remote-50001").label.equals(byId(rows,"remote-50002").label),"Same-name remotes collapsed");
            require(byId(rows,"feature-Haptics")!=null,"Granular setting missing");
            require("Bedroom Android TV".equals(byId(rows,"remote-tv-a1-b2").label),"Saved Android TV missing");
            Map<ActivityInfo,String> launchers=new LinkedHashMap<>();
            ActivityInfo info=c.getPackageManager().getActivityInfo(new ComponentName(PKG,PKG+".Routes"),PackageManager.GET_META_DATA);
            launchers.put(info,"Tebza IR fixture");
            List<SearchAction> catalog=ShortcutSearch.collect(c,launchers,new CancellationSignal(),true);
            require(byId(catalog,"remote-50099")!=null&&byId(catalog,"feature-Haptics")!=null,"Shared search/AI catalog omitted publisher");
            open(byId(catalog,"remote-50000"),"pulseir://open/50000");
            open(byId(catalog,"remote-50099"),"pulseir://open/50099");
            open(byId(catalog,"feature-Haptics"),"pulseir://feature/Haptics");
            open(byId(catalog,"remote-scene-a1"),"pulseir://open/scene-a1");
            open(byId(catalog,"remote-tv-a1-b2"),"pulseir://open/tv-a1-b2");
            checkpoint("Android TV exact route opened");
            c.getContentResolver().call(URI,"rename",null,null);
            require("Lounge Samsung".equals(byId(entries(),"remote-50000").label),"Rename not refreshed");
            List<SidebarService.Entry> oldRows=new ArrayList<>();
            for(SearchAction a:catalog)oldRows.add(new SidebarService.Entry(a));
            SidebarService.Catalog oldCatalog=new SidebarService.Catalog(oldRows,Collections.emptyMap(),Collections.emptyList(),Collections.emptyList(),false);
            SidebarService.Catalog panelRefreshed=SidebarService.refreshRemotePublisherCatalog(c,oldCatalog,new CancellationSignal());
            require(panelRefreshed!=null&&"Lounge Samsung".equals(catalogId(panelRefreshed,"remote-50000").label)&&catalogId(panelRefreshed,"remote-tv-a1-b2")!=null,"On-open publisher refresh did not replace stale remote names");
            require(SidebarService.refreshRemotePublisherCatalog(c,panelRefreshed,new CancellationSignal())==null,
                    "Identical publisher refresh rebuilt the catalog");
            SearchAction cached=SavedShortcuts.find(c,ShortcutSearch.key(PKG,"remote-50000"));
            for(int i=0;i<100;i++){
                SearchAction indexed=SavedShortcuts.find(c,ShortcutSearch.key(PKG,"remote-"+(50000+i)));
                require(indexed!=null,"Indexed shortcut missing "+i);
            }
            checkpoint("Identical publisher refresh skipped catalog rebuild; 100 persisted identities found");
            require(cached!=null,"Missing cached publisher ID");
            require("device_art_theatre".equals(cached.publisherIcon()),"Device art not retained with exact identity");
            require("".equals(byId(catalog,"remote-50004").publisherIcon()),"Untrusted art accepted");
            ResultAvatars.Picture theatre=ResultAvatars.load(c,cached),tvArt=ResultAvatars.load(c,byId(catalog,"remote-tv-a1-b2"));
            require(theatre.bitmap!=null&&tvArt.bitmap!=null&&theatre.bitmap.getPixel(63,63)!=tvArt.bitmap.getPixel(63,63),"Device-specific icon resources not rendered");
            // History's display cap must never truncate the publisher catalogue.
            List<String> previous=new ArrayList<>();previous.add(cached.key);
            for(int i=0;i<989;i++)previous.add("retained-"+i);
            Ui.prefs(c).edit().putInt(RecentLimit.PREF,100).putString("recent",AppOrder.encode(previous)).commit();
            for(int i=0;i<15;i++)AppLaunch.remember(c,"new-recent-"+i);
            List<String> history=AppOrder.decode(Ui.prefs(c).getString("recent",""));
            require(history.size()==1000&&history.indexOf(cached.key)==15&&AppLaunch.recentLimit(Ui.prefs(c))==100,"1000 retained / 100 display");
            for(int i=0;i<100;i++)AppLaunch.remember(c,"new-recent-batch-"+i);
            history=AppOrder.decode(Ui.prefs(c).getString("recent",""));
            require(history.size()==1000&&history.indexOf(cached.key)>=100,"Remote outside visible history");
            SavedShortcuts.failed(c,cached);
            require(SavedShortcuts.suppressed(c,cached),"Fixture did not seed old failure");
            require(byId(entries(),"remote-50000")!=null,"Valid provider could not repair old suppression");
            c.getContentResolver().call(URI,"unavailable",null,null);
            require(!SearchAction.frozen(c,PKG),"Fixture unexpectedly frozen");
            ManualData.releaseSnapshot();
            List<SearchAction> cold=ShortcutSearch.collect(c,launchers,new CancellationSignal(),true);
            require(byId(cold,"remote-50000")!=null&&byId(cold,"remote-tv-a1-b2")!=null,"Cold unavailable publisher discarded remotes");
            require("device_art_theatre".equals(byId(cold,"remote-50000").publisherIcon()),"Cold cache lost exact artwork");
            require(!PulseLinks.confirmedMissing(c,"remote-50000"),"Temporary provider error treated as deletion");
            require(byId(entries(),"remote-50000")!=null,"Unavailable package menu discarded verified remote");
            c.getContentResolver().call(URI,"available",null,null);
            require(byId(ShortcutSearch.collect(c,launchers,new CancellationSignal(),true),"remote-50000")!=null,"Recovery lost remote");
            checkpoint("1000 persistent history, 100 display; cold unavailable provider preserves independent remote catalog and device artwork");
            shell("pm disable-user --user 0 "+PKG);
            long until=SystemClock.elapsedRealtime()+10000;
            while(!SearchAction.frozen(c,PKG)&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(200);
            require(SearchAction.frozen(c,PKG),"App was not frozen");
            require(!cached.open(c),"Tried launch before thaw");
            SearchAction frozenRemote=byId(SavedShortcuts.actions(c,Collections.emptyMap()),"remote-50000");
            require(frozenRemote!=null&&"device_art_theatre".equals(frozenRemote.publisherIcon()),"Frozen cached remote or artwork identity lost");
            require(ResultAvatars.load(c,frozenRemote).bitmap!=null,"Frozen publisher drawable no longer shown");
            shell("pm enable --user 0 "+PKG);
            until=SystemClock.elapsedRealtime()+10000;
            while(SearchAction.frozen(c,PKG)&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(200);
            open(cached,"pulseir://open/50000");
            c.getContentResolver().call(URI,"remove",null,null);
            require(!cached.open(c),"Deleted route launched");
            require(byId(entries(),"remote-50000")==null,"Deleted remote remains visible");
            require(SavedShortcuts.find(c,cached.key)==null,"Deleted cache retained");
            SidebarService.Catalog deleted=SidebarService.refreshRemotePublisherCatalog(c,panelRefreshed,new CancellationSignal());
            require(deleted!=null&&catalogId(deleted,"remote-50000")==null&&catalogId(deleted,"remote-tv-a1-b2")!=null,"On-open publisher refresh retained deleted names or lost Android TV");
            out.putString("stream","\nPASS: 100 named IR remotes, Android TV, scene, setting, duplicate names, exact Android launches, renamed/deleted route, frozen cache and thaw-before-open.\n");
            code=Activity.RESULT_OK;
        }catch(Throwable ex){out.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(ex));}
        finally{try{shell("pm enable --user 0 "+PKG);}catch(Exception ignored){}finish(code,out);}
    }
}
