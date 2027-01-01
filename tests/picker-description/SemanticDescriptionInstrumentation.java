package za.co.edgeswitch.sidebar;

import android.app.*;
import android.content.Intent;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.widget.*;
import android.content.Context;
import java.io.*;
import java.util.*;

/** Seeds synthetic descriptions and verified model bytes, then exercises real Settings index build. */
public final class SemanticDescriptionInstrumentation extends Instrumentation {
    private String mode;
    @Override public void onCreate(Bundle args){super.onCreate(args);mode=args==null?"setup":args.getString("mode","setup");start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        Activity activity=null;
        try{
            Context app=getTargetContext();
            if("ai-refresh".equals(mode)){
                verifyAiRefresh(app);
                result.putString("stream","PASS: actual AI long press starts background catalog + semantic + HNSW refresh; notification pause/resume/stop survives panel dismissal; all previous index bytes survive Stop; offline refresh installs all three new indexes, dedicated refresh includes real app shortcuts without model rebuild, and Smart Semantic indexes the published shortcut.\n");
                finish(Activity.RESULT_OK,result);return;
            }
            if(!"setup".equals(mode)){
                int panel="simple".equals(mode)?PanelModes.SIMPLE:"compact".equals(mode)?PanelModes.COMPACT:PanelModes.FULL;
                android.content.SharedPreferences.Editor edit=Ui.prefs(app).edit();
                PanelModes.write(edit,panel);edit.commit();
                result.putString("stream","PASS: selected "+mode+" panel\n");finish(Activity.RESULT_OK,result);return;
            }
            if(Ui.prefs(app).getBoolean(SemanticModels.ENABLE,false)||Ui.prefs(app).getBoolean(SemanticModels.FEATURES,false)||Ui.prefs(app).getBoolean(SemanticModels.TAGS,false))throw new AssertionError("Semantic is not off by default");
            SemanticModels files=new SemanticModels(app);
            if(!files.model().getParentFile().mkdirs()&&!files.model().getParentFile().isDirectory())throw new IOException("Cannot create model dir");
            copy("model.onnx",files.model());copy("vocab.txt",files.vocabulary());files.verify();
            // Tags and phone features must be indexable without downloaded descriptions.
            SidebarService.Entry reader=null;
            for(SidebarService.Entry e:SidebarService.buildCatalog(app,false).items)
                if(e.name!=null&&"za.co.edgeswitch.filehandler".equals(e.name.getPackageName())){reader=e;break;}
            if(reader==null)throw new AssertionError("Missing fixture reader launcher");
            new Tags(app).add(reader.key,Collections.singletonList("automobile repair and maintenance"));
            activity=startActivitySync(new Intent(app,SemanticSetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            final Activity phoneSetup=activity;
            java.lang.reflect.Field phoneButton=SemanticSetupActivity.class.getDeclaredField("buildPhone");phoneButton.setAccessible(true);
            java.lang.reflect.Field phoneState=SemanticSetupActivity.class.getDeclaredField("status");phoneState.setAccessible(true);
            runOnMainSync(()->{try{((TextView)phoneButton.get(phoneSetup)).performClick();}catch(Exception ex){throw new AssertionError(ex);}});
            long phoneEnd=android.os.SystemClock.elapsedRealtime()+180000;String[] phoneText={""};
            while(android.os.SystemClock.elapsedRealtime()<phoneEnd){
                runOnMainSync(()->{try{phoneText[0]=((TextView)phoneState.get(phoneSetup)).getText().toString();}catch(Exception ex){throw new AssertionError(ex);}});
                if(phoneText[0].startsWith("Ready:"))break;
                if(phoneText[0].startsWith("Could not"))throw new AssertionError(phoneText[0]);
                Thread.sleep(400);
            }
            if(!phoneText[0].startsWith("Ready:"))throw new AssertionError("Phone index setup timed out: "+phoneText[0]);
            if(files.indexed()||!SemanticCache.read(files.features()).containsKey("settings:bluetooth")||
                    !SemanticCache.read(files.tags()).containsKey("automobile repair and maintenance"))throw new AssertionError("Phone indexes not independent or incomplete");
            java.lang.reflect.Field phoneToggle=SemanticSetupActivity.class.getDeclaredField("phoneEnabled");phoneToggle.setAccessible(true);
            java.lang.reflect.Field tagToggle=SemanticSetupActivity.class.getDeclaredField("tagsEnabled");tagToggle.setAccessible(true);
            runOnMainSync(()->{try{((Switch)phoneToggle.get(phoneSetup)).setChecked(true);((Switch)tagToggle.get(phoneSetup)).setChecked(true);}catch(Exception ex){throw new AssertionError(ex);}});
            if(!files.featuresUsable(app)||!files.tagsUsable(app)||files.usable(app))throw new AssertionError("Independent scope toggles failed");
            Ui.prefs(app).edit().putString(SemanticModels.MODE,"HNSW").commit();
            runOnMainSync(phoneSetup::finish);
            waitForIdleSync();activity=null;
            // Open the updated help and verify the searchable tutorial content.
            Activity help=startActivitySync(new Intent(app,FeatureHelpActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(()->{android.widget.EditText query=findEdit(help.getWindow().getDecorView());if(query==null)throw new AssertionError("Help search missing");query.setText("semantic search");});
            waitForIdleSync();
            runOnMainSync(()->{if(!hasText(help.getWindow().getDecorView(),"Smart semantic search and HNSW"))throw new AssertionError("Updated help missing");help.finish();});
            waitForIdleSync();
            AppDescriptions db=AppDescriptions.get(app);
            db.save("za.co.edgeswitch.filehandler","Scan paper documents with your phone camera. Convert photos into PDF documents, digitize receipts and extract text from scanned paperwork.","Fixture");
            db.save("za.co.edgeswitch.testfixture","Test fixtures for app launch and shortcuts. A collection of developer tools.","Fixture");
            activity=startActivitySync(new Intent(app,SemanticSetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            final Activity setup=activity;
            java.lang.reflect.Field button=SemanticSetupActivity.class.getDeclaredField("build");button.setAccessible(true);
            java.lang.reflect.Field state=SemanticSetupActivity.class.getDeclaredField("status");state.setAccessible(true);
            runOnMainSync(()->{try{((TextView)button.get(setup)).performClick();}catch(Exception ex){throw new AssertionError(ex);}});
            long end=android.os.SystemClock.elapsedRealtime()+120000;String[] text={""};
            while(android.os.SystemClock.elapsedRealtime()<end){
                runOnMainSync(()->{try{text[0]=((TextView)state.get(setup)).getText().toString();}catch(Exception ex){throw new AssertionError(ex);}});
                if(text[0].startsWith("Ready:"))break;
                if(text[0].startsWith("Could not"))throw new AssertionError(text[0]);
                Thread.sleep(400);
            }
            if(!text[0].startsWith("Ready:"))throw new AssertionError("Index setup timed out: "+text[0]);
            if(SemanticCache.read(files.index()).size()!=2)throw new AssertionError("Index doesn't contain the two fixtures");
            java.lang.reflect.Field toggle=SemanticSetupActivity.class.getDeclaredField("enabled");toggle.setAccessible(true);
            runOnMainSync(()->{try{((Switch)toggle.get(setup)).setChecked(true);}catch(Exception ex){throw new AssertionError(ex);}});
            if(!Ui.prefs(app).getBoolean(SemanticModels.ENABLE,false))throw new AssertionError("Toggle didn't enable semantic search");
            // Real worker lifecycle: disable every scope, verify no model or HNSW resources load;
            // then enable phone search, execute an actual query, and verify idle release.
            verifyLifecycle(app);
            result.putString("stream","PASS: lifecycle: off scopes never load resources; exact graph stays unloaded; HNSW resources release on idle and close\nPASS: Android ONNX model verifies, index is built through Settings, saved vectors ready, toggle enabled\nPASS: independent phone features and tags built without descriptions; HNSW selected; updated Help searchable\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){result.putString("stream",failure.toString());finish(Activity.RESULT_CANCELED,result);}
        finally{if(activity!=null){final Activity a=activity;runOnMainSync(a::finish);}}
    }
    private void verifyAiRefresh(Context app)throws Exception{
        // The script disables emulator Wi-Fi and mobile data to verify the
        // offline route without relying on third-party store availability.
        android.net.ConnectivityManager cm=app.getSystemService(android.net.ConnectivityManager.class);
        android.net.NetworkCapabilities caps=cm.getNetworkCapabilities(cm.getActiveNetwork());
        if(caps!=null&&caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            throw new AssertionError("Expected offline emulator");
        SemanticModels files=new SemanticModels(app);files.verify();
        File[] indexes={files.index(),files.features(),files.tags()};
        byte[][] previous=new byte[indexes.length][];
        for(int i=0;i<indexes.length;i++)previous[i]=java.nio.file.Files.readAllBytes(indexes[i].toPath());
        // Start with deliberately absent all-app descriptions in the existing
        // fixture index. The next full scan must build all app names and actual features.
        Ui.prefs(app).edit().putBoolean(SemanticModels.PANEL,false).commit();
        android.content.SharedPreferences.Editor edit=Ui.prefs(app).edit();
        PanelModes.write(edit,PanelModes.FULL);edit.commit();
        // Verify the real Settings button and all three panel controls with no
        // semantic rebuild; each must refresh the actual published shortcut.
        final String published="shortcut:za.co.edgeswitch.testfixture:fixture-vault";
        Activity settings=startActivitySync(new Intent(app,MainActivity.class)
                .putExtra(WhatsNew.DESTINATION,"Refresh app shortcuts").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        waitForIdleSync();
        final ManualData.Snapshot settingsBefore=ManualData.current;
        runOnMainSync(()->{
            TextView button=findTextView(settings.getWindow().getDecorView(),"Refresh app shortcuts");
            if(button==null||!button.isClickable())throw new AssertionError("Settings refresh control missing");
            button.performClick();
        });
        awaitShortcutRefresh(settingsBefore,published);
        runOnMainSync(settings::finish);waitForIdleSync();
        for(int panelMode:new int[]{PanelModes.FULL,PanelModes.COMPACT,PanelModes.SIMPLE}){
            android.content.SharedPreferences.Editor layout=Ui.prefs(app).edit();
            PanelModes.write(layout,panelMode);layout.commit();
            openAiPanel(app);
            final ManualData.Snapshot old=ManualData.current;
            String visibility=PanelPreferences.showAppShortcuts(Ui.prefs(app))?"Hide app shortcuts":"Show app shortcuts";
            clickPanel(visibility,true);
            awaitShortcutRefresh(old,published);
            closeAiPanel();
        }
        for(int i=0;i<indexes.length;i++)if(!Arrays.equals(previous[i],java.nio.file.Files.readAllBytes(indexes[i].toPath())))
            throw new AssertionError("Dedicated shortcut refresh unexpectedly rebuilt semantic data");
        android.content.SharedPreferences.Editor full=Ui.prefs(app).edit();
        PanelModes.write(full,PanelModes.FULL);full.commit();
        openAiPanel(app);
        clickPanel("AI",true);
        assertNoticeAction(app,"Pause").actionIntent.send();
        assertNoticeAction(app,"Resume");
        closeAiPanel();
        // The AI job is independent of the panel; invoke the exact PendingIntents
        // carried by the Android notifications, not service methods or faked state.
        assertNoticeAction(app,"Resume").actionIntent.send();
        assertNoticeAction(app,"Pause").actionIntent.send();
        assertNoticeAction(app,"Resume");
        assertNoticeAction(app,"Stop").actionIntent.send();
        awaitNotice(app,SemanticRefreshService.RESULT_ID,"AI index refresh ended",30000);
        for(int i=0;i<indexes.length;i++)if(!Arrays.equals(previous[i],java.nio.file.Files.readAllBytes(indexes[i].toPath())))
            throw new AssertionError("Stop replaced a previous index: "+indexes[i]);
        if(SemanticModels.panelEnabled(app))throw new AssertionError("Explicit refresh turned AI search on");
        openAiPanel(app);clickPanel("AI",true);
        assertNoticeAction(app,"Pause");
        closeAiPanel();
        Notification done=awaitNotice(app,SemanticRefreshService.RESULT_ID,"AI index refresh complete",480000);
        if(!String.valueOf(done.extras.getCharSequence(Notification.EXTRA_TEXT)).startsWith("100%"))
            throw new AssertionError("Completion did not show exact 100%");
        if(SemanticModels.panelEnabled(app))throw new AssertionError("Background rebuild enabled optional meaning search");
        SemanticCache.Loaded apps=SemanticCache.load(files.index()),features=SemanticCache.load(files.features()),tags=SemanticCache.load(files.tags());
        if(apps.rows.size()<=2||!apps.rows.containsKey("za.co.edgeswitch.filehandler")||!apps.index.graphLoaded())
            throw new AssertionError("Refreshed full app catalog missing frozen fixture or HNSW");
        if(!features.rows.containsKey("settings:bluetooth")||!features.rows.containsKey(published)||!features.index.graphLoaded())
            throw new AssertionError("Refreshed system features/published shortcut/HNSW missing");
        if(!tags.rows.containsKey("automobile repair and maintenance")||!tags.index.graphLoaded())
            throw new AssertionError("Refreshed tags/HNSW missing");
        if(SemanticRefreshService.busy())throw new AssertionError("Worker stayed active after completion");
    }
    private void awaitShortcutRefresh(ManualData.Snapshot old,String published)throws Exception{
        long end=android.os.SystemClock.elapsedRealtime()+30000;
        while(android.os.SystemClock.elapsedRealtime()<end){
            ManualData.Snapshot snapshot=ManualData.current;
            if(snapshot!=old&&snapshot.catalog!=null&&snapshot.catalog.items.stream().anyMatch(row->published.equals(row.key)))return;
            Thread.sleep(100);
        }
        throw new AssertionError("Shortcut refresh did not discover actual published fixture");
    }
    private static TextView findTextView(android.view.View v,String text){
        if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return (TextView)v;
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){TextView found=findTextView(g.getChildAt(i),text);if(found!=null)return found;}
        }
        return null;
    }
    private void openAiPanel(Context app){
        startActivitySync(new Intent(app,OpenSearchActivity.class).setAction(OpenSearchActivity.ACTION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        awaitPanel("AI");
    }
    private void closeAiPanel(){
        Context app=getTargetContext();
        int id=app.getResources().getIdentifier("sidebar_close_panel","string",app.getPackageName());
        if(id==0)throw new AssertionError("Close control accessibility label missing");
        clickPanel(app.getString(id),false);
    }
    private void awaitPanel(String label){
        long deadline=android.os.SystemClock.elapsedRealtime()+25000;
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            boolean[] found={false};
            runOnMainSync(()->found[0]=panelControl(label)!=null);
            if(found[0])return;
            android.os.SystemClock.sleep(100);
        }
        throw new AssertionError("Panel control unavailable "+label);
    }
    private void clickPanel(String label,boolean hold){
        awaitPanel(label);
        runOnMainSync(()->{
            android.view.View button=panelControl(label);
            if(button==null||!(hold?button.performLongClick():button.performClick()))
                throw new AssertionError("Cannot trigger panel control "+label);
        });
    }
    private android.view.View panelControl(String label){
        for(android.view.View window:android.view.inspector.WindowInspector.getGlobalWindowViews()){
            android.view.View result=findPanelControl(window,label);if(result!=null)return result;
        }
        return null;
    }
    private static android.view.View findPanelControl(android.view.View v,String label){
        if(v instanceof TextView&&v.isShown()&&v.isClickable()&&v.isEnabled()&&(label.contentEquals(((TextView)v).getText())||label.equals(String.valueOf(v.getContentDescription()))))return v;
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){
                android.view.View found=findPanelControl(group.getChildAt(i),label);if(found!=null)return found;
            }
        }
        return null;
    }
    private Notification.Action assertNoticeAction(Context c,String label)throws Exception{
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        long deadline=android.os.SystemClock.elapsedRealtime()+25000;
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            for(android.service.notification.StatusBarNotification item:nm.getActiveNotifications()){
                Notification n=item.getNotification();
                if(item.getId()!=SemanticRefreshService.NOTIFICATION_ID||n.actions==null)continue;
                for(Notification.Action action:n.actions)if(label.contentEquals(action.title)){
                    int progress=n.extras.getInt(Notification.EXTRA_PROGRESS,-1);
                    if(progress<0||progress>=100||n.extras.getInt(Notification.EXTRA_PROGRESS_MAX)!=100)
                        throw new AssertionError("Missing counted progress");
                    return action;
                }
            }
            android.os.SystemClock.sleep(40);
        }
        throw new AssertionError("Notification "+label+" unavailable");
    }
    private Notification awaitNotice(Context c,int id,String title,long timeout)throws Exception{
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        long deadline=android.os.SystemClock.elapsedRealtime()+timeout;
        String last="";
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            for(android.service.notification.StatusBarNotification item:nm.getActiveNotifications()){
                Notification notification=item.getNotification();
                if(item.getId()==id){
                    last=String.valueOf(notification.extras.getCharSequence(Notification.EXTRA_TEXT));
                    if(title.contentEquals(notification.extras.getCharSequence(Notification.EXTRA_TITLE)))return notification;
                    if(title.equals("AI index refresh complete")&&"AI index refresh ended".contentEquals(notification.extras.getCharSequence(Notification.EXTRA_TITLE)))
                        throw new AssertionError(last);
                }
            }
            android.os.SystemClock.sleep(100);
        }
        throw new AssertionError("Missing "+title+": "+last);
    }
    private void verifyLifecycle(Context app)throws Exception{
        android.content.SharedPreferences prefs=Ui.prefs(app);
        android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
        prefs.edit().putBoolean(SemanticModels.ENABLE,false).putBoolean(SemanticModels.FEATURES,false).putBoolean(SemanticModels.TAGS,false).commit();
        SemanticSearchSession session=new SemanticSearchSession(app,main);
        try{
            awaitQuery(session,"disabled","connect wireless earbuds",true,true,true);
            if(resource(session,"encoder")!=null||resource(session,"index")!=null||resource(session,"features")!=null||resource(session,"tags")!=null)
                throw new AssertionError("Disabled semantics loaded resources");
            prefs.edit().putBoolean(SemanticModels.FEATURES,true).putString(SemanticModels.MODE,"Exact").commit();
            awaitQuery(session,"exact","connect wireless earbuds",false,true,false);
            SemanticVectorIndex features=(SemanticVectorIndex)resource(session,"features");
            if(features==null||features.graphLoaded()||resource(session,"index")!=null||resource(session,"tags")!=null)
                throw new AssertionError("Exact or inactive scope loaded HNSW/other index");
        }finally{session.close();}
        awaitReleased(session,true);
        prefs.edit().putString(SemanticModels.MODE,"HNSW").putBoolean(SemanticModels.TAGS,true).commit();
        SemanticSearchSession graph=new SemanticSearchSession(app,main);
        try{
            awaitQuery(graph,"graph","connect wireless earbuds",false,true,true);
            SemanticVectorIndex features=(SemanticVectorIndex)resource(graph,"features");
            if(features==null||!features.graphLoaded()||resource(graph,"encoder")==null||resource(graph,"index")!=null)
                throw new AssertionError("HNSW scope not correctly loaded");
            awaitReleased(graph,false);
        }finally{graph.close();}
        awaitReleased(graph,true);
        prefs.edit().putBoolean(SemanticModels.ENABLE,true).putBoolean(SemanticModels.FEATURES,true).putBoolean(SemanticModels.TAGS,true).putString(SemanticModels.MODE,"HNSW").commit();
    }
    private List<String> awaitQuery(SemanticSearchSession session,String id,String query,boolean app,boolean phone,boolean tags)throws Exception{
        java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<List<String>> found=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->session.requestPanel(id,query,app,phone,tags,results->{found.set(results);done.countDown();}));
        if(!done.await(30,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("Semantic query timed out");
        List<String> results=found.get();
        if("disabled".equals(id)&&!results.isEmpty())throw new AssertionError("Disabled scopes returned semantic hits");
        if(!"disabled".equals(id)&&!results.contains(SemanticPhoneCorpus.FEATURE+"settings:bluetooth"))throw new AssertionError("Phone meaning query unavailable "+results);
        return results;
    }
    private static Object resource(SemanticSearchSession s,String field)throws Exception{
        java.lang.reflect.Field f=SemanticSearchSession.class.getDeclaredField(field);f.setAccessible(true);return f.get(s);
    }
    private static void awaitReleased(SemanticSearchSession s,boolean terminated)throws Exception{
        java.util.concurrent.ScheduledThreadPoolExecutor worker=(java.util.concurrent.ScheduledThreadPoolExecutor)resource(s,"worker");
        long end=android.os.SystemClock.elapsedRealtime()+25000;
        while(android.os.SystemClock.elapsedRealtime()<end){
            // Inspect on the same worker for memory visibility when it is not terminated.
            if(terminated&&worker.isTerminated()){
                if(resource(s,"encoder")==null&&resource(s,"index")==null&&resource(s,"features")==null&&resource(s,"tags")==null)return;
            }else if(!terminated){
                boolean clean=worker.submit(()->resource(s,"encoder")==null&&resource(s,"index")==null&&resource(s,"features")==null&&resource(s,"tags")==null).get(3,java.util.concurrent.TimeUnit.SECONDS);
                if(clean&&worker.getQueue().isEmpty())return;
            }
            Thread.sleep(400);
        }
        throw new AssertionError("Semantic resources not released");
    }
    private static EditText findEdit(android.view.View v){
        if(v instanceof EditText)return (EditText)v;
        if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++){EditText result=findEdit(g.getChildAt(i));if(result!=null)return result;}}
        return null;
    }
    private static boolean hasText(android.view.View v,String text){
        if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return true;
        if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(hasText(g.getChildAt(i),text))return true;}
        return false;
    }
    private void copy(String name,File destination) throws IOException{
        ParcelFileDescriptor p=getUiAutomation().executeShellCommand("cat /data/local/tmp/es-semantic-"+name);
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(p);OutputStream out=new FileOutputStream(destination)){
            byte[] bytes=new byte[16384];int count;while((count=in.read(bytes))>=0)out.write(bytes,0,count);
        }
    }
}
