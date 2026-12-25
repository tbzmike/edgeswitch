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
            if(Ui.prefs(app).getBoolean(SemanticModels.ENABLE,false))throw new AssertionError("Semantic is not off by default");
            SemanticModels files=new SemanticModels(app);
            if(!files.model().getParentFile().mkdirs()&&!files.model().getParentFile().isDirectory())throw new IOException("Cannot create model dir");
            copy("model.onnx",files.model());copy("vocab.txt",files.vocabulary());files.verify();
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
            result.putString("stream","PASS: Android ONNX model verifies, index is built through Settings, saved vectors ready, toggle enabled\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){result.putString("stream",failure.toString());finish(Activity.RESULT_CANCELED,result);}
        finally{if(activity!=null){final Activity a=activity;runOnMainSync(a::finish);}}
    }
    private void copy(String name,File destination) throws IOException{
        ParcelFileDescriptor p=getUiAutomation().executeShellCommand("cat /data/local/tmp/es-semantic-"+name);
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(p);OutputStream out=new FileOutputStream(destination)){
            byte[] bytes=new byte[16384];int count;while((count=in.read(bytes))>=0)out.write(bytes,0,count);
        }
    }
}
