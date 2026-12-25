package za.co.edgeswitch.sidebar;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import android.net.Uri;
import android.provider.Settings;
import java.io.*;
import java.security.MessageDigest;
import java.util.Arrays;

/** The only install path is Android's normal PackageInstaller, after explicit user approval. */
final class UpdateInstaller {
    private static final String CERT="1daca23323cd7a83a58d17fba36f0ce47beb0f957ba47d0c0d7a13b15076a227";
    private UpdateInstaller(){}
    static void verify(Context c,File apk,String tag)throws Exception{
        PackageManager pm=c.getPackageManager();
        PackageInfo installed=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
        PackageInfo candidate=pm.getPackageArchiveInfo(apk.getAbsolutePath(),PackageManager.GET_SIGNING_CERTIFICATES);
        if(candidate==null||!c.getPackageName().equals(candidate.packageName))throw new IOException("APK package is not EdgeSwitch");
        if(candidate.getLongVersionCode()<=installed.getLongVersionCode()||ReleasePolicy.compare(candidate.versionName,installed.versionName)<=0
                ||ReleasePolicy.compare(candidate.versionName,tag)!=0)throw new IOException("APK is not the requested newer version");
        Signature[] old=installed.signingInfo==null?null:installed.signingInfo.getApkContentsSigners();
        Signature[] next=candidate.signingInfo==null?null:candidate.signingInfo.getApkContentsSigners();
        if(old==null||next==null||old.length!=1||next.length!=1||!Arrays.equals(old,next))throw new IOException("APK signing certificate differs from installed EdgeSwitch");
        if(!CERT.equals(UpdateTransferPolicy.hex(MessageDigest.getInstance("SHA-256").digest(next[0].toByteArray()))))
            throw new IOException("APK is not signed with the official EdgeSwitch certificate");
    }
    static void install(UpdateActivity activity){
        if(!activity.getPackageManager().canRequestPackageInstalls()){
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.getPackageName())));
            return;
        }
        Context c=activity.getApplicationContext();
        if(!UpdateDownloadService.READY.equals(UpdateDownloadService.prefs(c).getString("phase","")))return;
        UpdateDownloadService.state(c,UpdateDownloadService.INSTALLING,"Preparing Android installation…");
        new Thread(()->{
            PackageInstaller installer=c.getPackageManager().getPackageInstaller();
            int id=-1;
            boolean committed=false;
            try{
                SharedPreferences p=UpdateDownloadService.prefs(c);
                File apk=UpdateDownloadService.verified(c);
                String tag=p.getString("tag",""),sha=UpdateTransferPolicy.sha(p.getString("sha",""));
                long size=p.getLong("size",0);
                if(!apk.isFile()||apk.length()!=size||sha.isEmpty())throw new IOException("Verified download is missing");
                verify(c,apk,tag);
                PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(c.getPackageName());params.setSize(size);
                if(Build.VERSION.SDK_INT>=31)params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
                id=installer.createSession(params);
                p.edit().putInt("session",id).commit();
                try(PackageInstaller.Session session=installer.openSession(id)){
                    // FileBridgeOutputStream.close() is not idempotent. Close once,
                    // before committing the session; never close it again after commit.
                    try(InputStream in=new BufferedInputStream(new FileInputStream(apk));
                        OutputStream out=session.openWrite("base.apk",0,size)){
                        MessageDigest digest=MessageDigest.getInstance("SHA-256");
                        byte[] buffer=new byte[65536];long written=0;
                        for(int n;(n=in.read(buffer))!=-1;){
                            written+=n;if(written>size)throw new IOException("APK changed during installation");
                            digest.update(buffer,0,n);out.write(buffer,0,n);
                        }
                        if(written!=size||!sha.equals(UpdateTransferPolicy.hex(digest.digest())))throw new IOException("APK SHA-256 mismatch during installation");
                        session.fsync(out);
                    }
                    Intent status=new Intent(c,UpdateInstallReceiver.class).setAction("edgeswitch.update.INSTALL_STATUS")
                            .setData(Uri.parse("edgeswitch-install:"+id)).putExtra("local_session",id);
                    // PackageInstaller must supply the status extras. Explicit receiver is private.
                    PendingIntent callback=PendingIntent.getBroadcast(c,id,status,PendingIntent.FLAG_UPDATE_CURRENT|
                            (Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0));
                    session.commit(callback.getIntentSender());
                    committed=true;
                }
            }catch(Exception failure){
                android.util.Log.w("EdgeSwitchUpdate","Installation preparation failed",failure);
                if(committed)return; // Android already owns the committed installation session.
                if(id>=0)try{installer.abandonSession(id);}catch(Exception ignored){}
                final String msg=failure.getMessage()==null?"Android could not prepare this update.":failure.getMessage();
                new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                    UpdateDownloadService.prefs(c).edit().remove("session").apply();
                    UpdateDownloadService.state(c,UpdateDownloadService.READY,msg);
                });
            }
        },"EdgeSwitch verified installer").start();
    }
}
