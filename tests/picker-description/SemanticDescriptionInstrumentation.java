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
