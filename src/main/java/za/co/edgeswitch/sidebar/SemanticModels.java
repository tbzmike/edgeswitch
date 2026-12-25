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
    static final String ENABLE="semantic_app_search", FEATURES="semantic_phone_features", TAGS="semantic_tags", MODE="semantic_index_mode", CHANGED="semantic_index_revision";
    static final int MODEL_BYTES=23026053,VOCAB_BYTES=231508;
    private final File dir;
    SemanticModels(Context context){dir=new File(context.getFilesDir(),"semantic-miniLM-v1");}
    File model(){return new File(dir,"model.onnx");} File vocabulary(){return new File(dir,"vocab.txt");}
    File index(){return new File(dir,"index-v1.bin");}
    File features(){return new File(dir,"phone-features-v1.bin");}
    File tags(){return new File(dir,"tags-v1.bin");}
    boolean featuresUsable(Context c){return Ui.prefs(c).getBoolean(FEATURES,false)&&ready()&&features().isFile();}
    boolean tagsUsable(Context c){return Ui.prefs(c).getBoolean(TAGS,false)&&ready()&&tags().isFile();}
    boolean ready(){return model().length()==MODEL_BYTES&&vocabulary().length()==VOCAB_BYTES;}
    boolean indexed(){return index().isFile();}
    boolean usable(Context c){return Ui.prefs(c).getBoolean(ENABLE,false)&&ready()&&indexed();}
    void install() throws Exception{
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Storage unavailable");
        download("vocab.txt",vocabulary(),VOCAB_BYTES,VOCAB_SHA);
        download("onnx/model_qint8_arm64.onnx",model(),MODEL_BYTES,MODEL_SHA);
    }
    void verify() throws Exception {
        if(!ready()||!hash(model()).equals(MODEL_SHA)||!hash(vocabulary()).equals(VOCAB_SHA))throw new IOException("Model verification failed");
    }
    private static void download(String path,File dest,int bytes,String expected) throws Exception{
        if(dest.length()==bytes&&hash(dest).equals(expected))return;
        File tmp=new File(dest.getParentFile(),dest.getName()+".part");
        HttpsURLConnection c=(HttpsURLConnection)new URL(BASE+path).openConnection();
        c.setConnectTimeout(15000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(true);
        try{
            if(c.getResponseCode()!=200||!c.getURL().getProtocol().equals("https"))throw new IOException("Model download unavailable");
            try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(tmp)){
                byte[] block=new byte[16384];int n,total=0;
                while((n=in.read(block))>=0){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                    total+=n;if(total>bytes)throw new IOException("Unexpected download size");
                    out.write(block,0,n);
                }
                if(total!=bytes)throw new IOException("Incomplete model download");out.getFD().sync();
            }
            if(!hash(tmp).equals(expected))throw new IOException("Model verification failed");
            if(!tmp.renameTo(dest))throw new IOException("Model could not be saved");
        }finally{c.disconnect();tmp.delete();}
    }
    static byte[] digest(String text) throws Exception{return MessageDigest.getInstance("SHA-256").digest(text.getBytes("UTF-8"));}
    private static String hash(File f) throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[16384];int n;while((n=in.read(b))>=0){if(Thread.currentThread().isInterrupted())throw new InterruptedException();digest.update(b,0,n);}}
        StringBuilder out=new StringBuilder();for(byte x:digest.digest())out.append(String.format(Locale.ROOT,"%02x",x&255));return out.toString();
    }
}
