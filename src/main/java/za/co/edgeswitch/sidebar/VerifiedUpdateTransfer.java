package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Network;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;

/** Shared, bounded private release transfer. Both manual and scheduled callers
 * use identical range, redirect, SHA-256, package, version and signer checks. */
final class VerifiedUpdateTransfer {
    static final Object LOCK=new Object();
    interface Callback {
        boolean allowed();
        void progress();
        void verifying();
    }
    static final class Result {
        final String phase,message;
        Result(String phase,String message){this.phase=phase;this.message=message;}
    }
    private final Context context;
    private final Network network;
    private final String token;
    private final Callback callback;
    private volatile HttpsURLConnection connection;
    private volatile boolean cancelled;
    VerifiedUpdateTransfer(Context c,Network network,String token,Callback callback){
        this.context=c.getApplicationContext();this.network=network;this.token=token;this.callback=callback;
    }
    void cancel(){cancelled=true;HttpsURLConnection c=connection;if(c!=null)c.disconnect();}
    private void check()throws InterruptedIOException{
        if(cancelled||!token.equals(UpdateDownloadService.prefs(context).getString("token",""))||!callback.allowed())
            throw new InterruptedIOException("Transfer interrupted");
    }
    private HttpsURLConnection open(String address,long offset)throws Exception{
        URL url=new URL(address);
        for(int i=0;i<8;i++){
            check();
            if(!"https".equals(url.getProtocol())||!UpdateTransferPolicy.trustedHost(url.getHost())||url.getUserInfo()!=null
                    ||(url.getPort()!=-1&&url.getPort()!=443))throw new IOException("Untrusted release redirect");
            HttpsURLConnection c=(HttpsURLConnection)(network==null?url.openConnection():network.openConnection(url));
            connection=c;c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent","EdgeSwitch-Android");c.setRequestProperty("Accept-Encoding","identity");
            if(offset>0)c.setRequestProperty("Range","bytes="+offset+"-");
            int code=c.getResponseCode();
            if(code==301||code==302||code==303||code==307||code==308){
                String target=c.getHeaderField("Location");c.disconnect();connection=null;
                if(target==null)throw new IOException("Release redirect missing");
                url=new URL(url,target);continue;
            }
            return c;
        }
        throw new IOException("Too many release redirects");
    }
    private String resolveSha(String tag,String filename,String digest,boolean sums)throws Exception{
        if(!digest.isEmpty())return digest;
        if(!sums)throw new IOException("Release has no SHA-256 checksum");
        HttpsURLConnection c=open("https://github.com/tbzmike/edgeswitch/releases/download/"+tag+"/SHA256SUMS.txt",0);
        try{
            if(c.getResponseCode()!=200)throw new IOException("Checksum file unavailable");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[4096];for(int n;(n=in.read(b))!=-1;){check();if(out.size()+n>65536)throw new IOException("Checksum too large");out.write(b,0,n);}
                return UpdateTransferPolicy.checksumFrom(new String(out.toByteArray(),StandardCharsets.UTF_8),filename);
            }
        }finally{c.disconnect();connection=null;}
    }
    Result run(){
        synchronized(LOCK){return transfer();}
    }
    private Result transfer(){
        String result=UpdateDownloadService.FAILED,message="Download stopped unexpectedly.";
        try{
            check();
            SharedPreferences p=UpdateDownloadService.prefs(context);
            String tag=p.getString("tag",""),name=p.getString("name",""),sha=UpdateTransferPolicy.sha(p.getString("sha",""));
            long size=p.getLong("size",0);
            if(!UpdateTransferPolicy.exactAsset(tag,name)||!UpdateTransferPolicy.validSize(size))throw new IOException("Invalid release");
            sha=resolveSha(tag,name,sha,p.getBoolean("sums",false));
            p.edit().putString("sha",sha).commit();
            File file=UpdateDownloadService.partial(context);
            long offset=file.length();
            if(offset>size){file.delete();offset=0;}
            if(offset<size){
                HttpsURLConnection c=open(ReleasePolicy.downloadPage(tag,name),offset);
                try{
                    int code=c.getResponseCode();long length=c.getContentLengthLong();
                    if(code==200){
                        // Servers may ignore Range. Restart instead of appending a full response.
                        offset=0;
                        if(length>=0&&length!=size)throw new IOException("Unexpected download size");
                    }else if(code==206){
                        if(!UpdateTransferPolicy.validRange(c.getHeaderField("Content-Range"),offset,size,length))throw new IOException("Invalid resume range");
                    }else throw new IOException("GitHub download returned HTTP "+code);
                    try(InputStream in=new BufferedInputStream(c.getInputStream());FileOutputStream out=new FileOutputStream(file,offset>0)){
                        byte[] buffer=new byte[65536];long got=offset;
                        while(got<size){
                            check();int n=in.read(buffer);if(n<0)throw new EOFException("Download incomplete");
                            if(n==0)continue;
                            if(got+n>size)throw new IOException("Download exceeded release size");
                            out.write(buffer,0,n);got+=n;callback.progress();
                        }
                        check();
                        if(in.read()!=-1)throw new IOException("Download exceeded release size");
                        out.getFD().sync();
                    }
                }finally{c.disconnect();connection=null;}
            }
            check();
            callback.verifying();
            if(file.length()!=size||!sha.equals(UpdateTransferPolicy.digest(file))){
                file.delete();throw new IOException("SHA-256 mismatch. The damaged download was deleted.");
            }
            check();
            try{UpdateInstaller.verify(context,file,tag);}catch(Exception invalid){file.delete();throw invalid;}
            check();
            File ready=UpdateDownloadService.verified(context);ready.delete();
            if(!file.renameTo(ready))throw new IOException("Could not save verified APK");
            result=UpdateDownloadService.READY;message="Download verified. Tap Install update to continue.";
        }catch(Exception e){
            message=e.getMessage()==null?"Download interrupted.":e.getMessage();
        }finally{HttpsURLConnection c=connection;if(c!=null)c.disconnect();connection=null;}
        return new Result(result,message);
    }
}
