package za.co.edgeswitch.updatertest;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.io.*;
import java.security.MessageDigest;
import java.util.Locale;

/** Test-only installer baseline uses an ephemeral fixture certificate and older version. */
public final class InstallTest extends Instrumentation {
    private boolean verify,network;
    @Override public void onCreate(Bundle b){super.onCreate(b);verify=b!=null&&"yes".equals(b.getString("verify"));network=b!=null&&"yes".equals(b.getString("network"));start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            Context c=getTargetContext();
            if(verify){
                long expected=c.getSharedPreferences("update_install_fixture",0).getLong("target_version",-1);
                require(expected>0&&c.getPackageManager().getPackageInfo(c.getPackageName(),0).getLongVersionCode()==expected,"Updated version missing");
                require("keep-me".equals(c.getSharedPreferences("update_install_fixture",0).getString("sentinel","")),"App data lost");
                result.putString("stream","\nPASS: installation completed to version "+expected+" and existing app data survived.\n");
                finish(Activity.RESULT_OK,result);return;
            }
            require(c.getPackageManager().canRequestPackageInstalls(),"Fixture Android installation permission missing");
            File source=network?new File(c.getFilesDir(),"verified-update/verified.apk"):new File("/sdcard/Download/edgeswitch-install-target.apk");
            android.content.pm.PackageInfo target=c.getPackageManager().getPackageArchiveInfo(source.getAbsolutePath(),0);
            long baseline=c.getPackageManager().getPackageInfo(c.getPackageName(),0).getLongVersionCode();
            require(target!=null&&c.getPackageName().equals(target.packageName)&&target.getLongVersionCode()>baseline,"Fixture target must be exact newer APK");
            String version=target.versionName;
            require(version!=null&&!version.isEmpty(),"Fixture version name missing");
            c.getSharedPreferences("update_install_fixture",0).edit().putString("sentinel","keep-me").putLong("target_version",target.getLongVersionCode()).commit();
            if(!network){
            File directory=new File(c.getFilesDir(),"verified-update");directory.mkdirs();
            File apk=new File(directory,"download.part.apk");
            MessageDigest sha=MessageDigest.getInstance("SHA-256");
            try(InputStream in=new FileInputStream(source);OutputStream out=new FileOutputStream(apk)){
                byte[] b=new byte[65536];for(int n;(n=in.read(b))!=-1;){sha.update(b,0,n);out.write(b,0,n);}
            }
            StringBuilder digest=new StringBuilder();for(byte b:sha.digest())digest.append(String.format(Locale.ROOT,"%02x",b&255));
            c.getSharedPreferences("verified_update",0).edit().clear().putString("tag","v"+version)
                    .putString("name","EdgeSwitch-"+version+".apk").putLong("size",apk.length())
                    .putString("sha",digest.toString()).putString("phase","Waiting for Wi-Fi").putBoolean("automatic",true)
                    .putString("token",java.util.UUID.randomUUID().toString()).commit();
            // A complete private partial simulates a process previously interrupted
            // after the final byte. Use the actual scheduled verifier, not a
            // fabricated READY preference. The separate network runtime test
            // proves HTTP transfer of a real official APK.
            android.app.job.JobScheduler scheduler=c.getSystemService(android.app.job.JobScheduler.class);
            android.app.job.JobInfo pending=new android.app.job.JobInfo.Builder(0x45535544,
                    new ComponentName(c,c.getPackageName()+".UpdateAutoDownloadJob"))
                    .setRequiredNetworkType(android.app.job.JobInfo.NETWORK_TYPE_UNMETERED)
                    .setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).setPersisted(true).build();
            require(scheduler.schedule(pending)==android.app.job.JobScheduler.RESULT_SUCCESS,"Automatic job scheduling failed");
            android.os.ParcelFileDescriptor f=getUiAutomation().executeShellCommand("cmd jobscheduler run -f "+c.getPackageName()+" "+0x45535544);
            try(InputStream stream=new android.os.ParcelFileDescriptor.AutoCloseInputStream(f)){while(stream.read()!=-1){}}
            SharedPreferences state=c.getSharedPreferences("verified_update",0);
            long readyUntil=SystemClock.elapsedRealtime()+90000;
            while(!"Verified and ready".equals(state.getString("phase",""))&&SystemClock.elapsedRealtime()<readyUntil){
                if("Download failed".equals(state.getString("phase","")))throw new AssertionError("Automatic verification failed: "+state.getString("message",""));
                SystemClock.sleep(200);
            }
            require("Verified and ready".equals(state.getString("phase","")),"Automatic job never reached verified ready cache");
            File verified=new File(directory,"verified.apk");
            require(verified.isFile()&&verified.length()==source.length()&&!apk.exists(),"Automatic verified cache not moved atomically");
            MessageDigest verifyDigest=MessageDigest.getInstance("SHA-256");
            try(InputStream in=new FileInputStream(verified)){byte[] b=new byte[65536];for(int n;(n=in.read(b))!=-1;)verifyDigest.update(b,0,n);}
            StringBuilder actual=new StringBuilder();for(byte b:verifyDigest.digest())actual.append(String.format(Locale.ROOT,"%02x",b&255));
            require(digest.toString().equals(actual.toString()),"Verified cache bytes changed");
            SystemClock.sleep(1200);
            require(c.getPackageManager().getPackageInfo(c.getPackageName(),0).getLongVersionCode()==baseline
                    &&!state.contains("session"),"Automatic transfer launched installation");
            Bundle automatic=new Bundle();automatic.putString("stream","\\nPASS: actual scheduled verifier moved exact complete partial into verified cache; no install started.\\n");sendStatus(1,automatic);
            }else{
                require("Verified and ready".equals(c.getSharedPreferences("verified_update",0).getString("phase",""))&&!c.getSharedPreferences("verified_update",0).contains("session"),"Real automatic cache not ready or installer started");
            }
            Activity screen=startActivitySync(new Intent().setClassName(c.getPackageName(),c.getPackageName()+".UpdateActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(()->{View button=search(screen.getWindow().getDecorView(),"Install update");
                require(button!=null&&button.getVisibility()==View.VISIBLE&&button.performClick(),"Install button missing");});
            long until=SystemClock.elapsedRealtime()+45000;
            do{
                AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
                AccessibilityNodeInfo button=findConfirm(root,c.getPackageName());
                if(button!=null){
                    Bundle status=new Bundle();status.putString("stream","\nPASS: Android displayed installation confirmation after verified in-app installer.\n");sendStatus(1,status);
                    require(button.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Android confirmation not accepted");
                    // Updating the target kills this instrumentation. The shell checks installed version afterwards.
                    SystemClock.sleep(10000);
                    result.putString("stream","\nInstall confirmation tapped.\n");finish(Activity.RESULT_OK,result);return;
                }
                SystemClock.sleep(150);
            }while(SystemClock.elapsedRealtime()<until);
            throw new AssertionError("Android confirmation not shown: "+c.getSharedPreferences("verified_update",0).getString("message",""));
        }catch(Throwable e){result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}
    }
    private static AccessibilityNodeInfo findConfirm(AccessibilityNodeInfo n,String pkg){
        if(n==null)return null;
        String host=String.valueOf(n.getPackageName()),label=String.valueOf(n.getText());
        if(!pkg.equals(host)&&(host.contains("packageinstaller")||host.contains("permissioncontroller"))
                &&n.isClickable()&&n.isEnabled()&&("Install".equalsIgnoreCase(label)||"Update".equalsIgnoreCase(label)))return n;
        for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo found=findConfirm(n.getChild(i),pkg);if(found!=null)return found;}
        return null;
    }
    private static View search(View v,String label){
        if(v instanceof TextView&&label.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            View found=search(((ViewGroup)v).getChildAt(i),label);if(found!=null)return found;
        }
        return null;
    }
    private static void require(boolean b,String message){if(!b)throw new AssertionError(message);}
}
