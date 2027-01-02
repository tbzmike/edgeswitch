package za.co.edgeswitch.fixture;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import java.io.*;

public final class PresetModeFixture extends Instrumentation{
    private Bundle args;
    @Override public void onCreate(Bundle a){super.onCreate(a);args=a;start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            Context app=getTargetContext();
            File dir=new File(app.getFilesDir(),"semantic-miniLM-v1");dir.mkdirs();
            for(String name:new String[]{"model.onnx","vocab.txt"}){
                File output=new File(dir,name);
                if(!output.isFile()){
                    ParcelFileDescriptor fd=getUiAutomation().executeShellCommand("cat /data/local/tmp/es-semantic-"+name);
                    try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd);OutputStream out=new FileOutputStream(output)){
                        byte[] b=new byte[16384];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);
                    }
                }
            }
            if(new File(dir,"model.onnx").length()!=23026053||new File(dir,"vocab.txt").length()!=231508)throw new IOException("Incorrect model");
            String mode=args.getString("mode","full"),semantic=args.getString("semantic","off");
            SharedPreferences.Editor e=app.getSharedPreferences("sidebar",Context.MODE_PRIVATE).edit();
            e.putBoolean("compact_panel","compact".equals(mode)).putBoolean("simple_panel","simple".equals(mode)||"horizontal".equals(mode))
             .putBoolean("simple_panel_horizontal","horizontal".equals(mode));
            e.putBoolean("semantic_app_search",false).putBoolean("semantic_tags",false).putBoolean("semantic_phone_features",!semantic.equals("off"))
             .putBoolean("semantic_panel_enabled",!semantic.equals("off")).putString("semantic_index_mode",semantic.equals("off")?"Exact":semantic);
            if(!e.commit())throw new IOException("Cannot save test selection");
            result.putString("stream","PASS selected "+mode+" "+semantic);finish(Activity.RESULT_OK,result);
        }catch(Exception ex){result.putString("stream",ex.toString());finish(Activity.RESULT_CANCELED,result);}
    }
}
