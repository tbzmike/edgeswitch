package za.co.edgeswitch.sidebar;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;

/** A fixed, integrity-checked public model. Retrieval only follows explicit setup. */
final class SemanticModels {
    private static final String BASE="https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2/resolve/1110a243fdf4706b3f48f1d95db1a4f5529b4d41/";
    private static final String MODEL_SHA="4278337fd0ff3c68bfb6291042cad8ab363e1d9fbc43dcb499fe91c871902474";
    private static final String VOCAB_SHA="07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3";
    static final String ENABLE="semantic_app_search", FEATURES="semantic_phone_features", TAGS="semantic_tags", PANEL="semantic_panel_enabled", MODE="semantic_index_mode", CHANGED="semantic_index_revision";
    static final int MODEL_BYTES=23026053,VOCAB_BYTES=231508;
    private final File dir;
    SemanticModels(Context context){dir=new File(context.getFilesDir(),"semantic-miniLM-v1");}
    File model(){return new File(dir,"model.onnx");} File vocabulary(){return new File(dir,"vocab.txt");}
    File index(){return new File(dir,"index-v1.bin");}
    File features(){return new File(dir,"phone-features-v1.bin");}
    File tags(){return new File(dir,"tags-v1.bin");}
    static boolean panelEnabled(Context c){
        android.content.SharedPreferences p=Ui.prefs(c);
        return p.getBoolean(PANEL,true)&&(p.getBoolean(ENABLE,false)||p.getBoolean(FEATURES,false)||p.getBoolean(TAGS,false));
    }
    static boolean togglePanel(Context c){
        android.content.SharedPreferences p=Ui.prefs(c);
        boolean on=!panelEnabled(c);
        android.content.SharedPreferences.Editor edit=p.edit().putBoolean(PANEL,on);
        if(on&&!p.getBoolean(ENABLE,false)&&!p.getBoolean(FEATURES,false)&&!p.getBoolean(TAGS,false))
            edit.putBoolean(ENABLE,true).putBoolean(FEATURES,true).putBoolean(TAGS,true);
        edit.apply();return on;
    }
    boolean presetsUsable(Context c){return panelEnabled(c)&&Ui.prefs(c).getBoolean(FEATURES,false)&&ready();}
    boolean featuresUsable(Context c){return panelEnabled(c)&&Ui.prefs(c).getBoolean(FEATURES,false)&&ready()&&features().isFile();}
    boolean tagsUsable(Context c){return panelEnabled(c)&&Ui.prefs(c).getBoolean(TAGS,false)&&ready()&&tags().isFile();}
    boolean ready(){return model().length()==MODEL_BYTES&&vocabulary().length()==VOCAB_BYTES;}
    boolean indexed(){return index().isFile();}
    boolean usable(Context c){return panelEnabled(c)&&Ui.prefs(c).getBoolean(ENABLE,false)&&ready()&&indexed();}
    void install() throws Exception{install((done,total)->{});}
    void install(SemanticWork progress) throws Exception{
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Storage unavailable");
        int total=MODEL_BYTES+VOCAB_BYTES;
        download("vocab.txt",vocabulary(),VOCAB_BYTES,VOCAB_SHA,(done,n)->progress.step(done,total));
        download("onnx/model_qint8_arm64.onnx",model(),MODEL_BYTES,MODEL_SHA,(done,n)->progress.step(VOCAB_BYTES+done,total));
    }
    void verify() throws Exception {
        if(!ready()||!hash(model()).equals(MODEL_SHA)||!hash(vocabulary()).equals(VOCAB_SHA))throw new IOException("Model verification failed");
    }
    private static void download(String path,File dest,int bytes,String expected,SemanticWork progress) throws Exception{
        progress.step(0,bytes);
        if(dest.length()==bytes&&hash(dest).equals(expected)){progress.step(bytes,bytes);return;}
        File tmp=new File(dest.getParentFile(),dest.getName()+".part");
        // Resume an interrupted network transfer within this explicit job, e.g. if a
        // server closes the socket while Pause holds the worker at a checkpoint.
        tmp.delete();
        try{
            IOException last=null;
            for(int attempt=0;attempt<3;attempt++){
                int offset=(int)tmp.length();
                if(offset<0||offset>bytes)throw new IOException("Unexpected download size");
                progress.step(offset,bytes);
                if(offset==bytes){
                    if(hash(tmp).equals(expected)){
                        if(!tmp.renameTo(dest))throw new IOException("Model could not be saved");
                        return;
                    }
                    tmp.delete();offset=0;
                }
                HttpsURLConnection c=(HttpsURLConnection)new URL(BASE+path).openConnection();
                c.setConnectTimeout(15000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(true);
                if(offset>0)c.setRequestProperty("Range","bytes="+offset+"-");
                try{
                    int code=c.getResponseCode();
                    if(!c.getURL().getProtocol().equals("https"))throw new IOException("Model download unavailable");
                    if(code==206){
                        String range=c.getHeaderField("Content-Range");
                        if(offset<=0||range==null||!range.matches("bytes "+offset+"-[0-9]+/"+bytes))
                            throw new IOException("Unexpected download range");
                    }else if(code==200)offset=0;
                    else throw new IOException("Model download unavailable (HTTP "+code+")");
                    try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(tmp,offset!=0)){
                        byte[] block=new byte[16384];int n,total=offset;
                        while((n=in.read(block))>=0){
                            progress.step(total,bytes);total+=n;
                            if(total>bytes)throw new IOException("Unexpected download size");
                            out.write(block,0,n);
                        }
                        if(total!=bytes)throw new IOException("Incomplete model download");
                        out.getFD().sync();
                    }
                    progress.step(bytes,bytes);
                    if(!hash(tmp).equals(expected)){tmp.delete();throw new IOException("Model verification failed");}
                    if(!tmp.renameTo(dest))throw new IOException("Model could not be saved");
                    return;
                }catch(IOException failed){last=failed;}
                finally{c.disconnect();}
            }
            throw last==null?new IOException("Model download unavailable"):last;
        }finally{tmp.delete();}
    }
    static byte[] digest(String text) throws Exception{return MessageDigest.getInstance("SHA-256").digest(text.getBytes("UTF-8"));}
    private static String hash(File f) throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[16384];int n;while((n=in.read(b))>=0){if(Thread.currentThread().isInterrupted())throw new InterruptedException();digest.update(b,0,n);}}
        StringBuilder out=new StringBuilder();for(byte x:digest.digest())out.append(String.format(Locale.ROOT,"%02x",x&255));return out.toString();
    }
}
