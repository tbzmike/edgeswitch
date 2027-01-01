package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.Intent;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.provider.Settings;
import java.util.function.Consumer;

/** Phone credentials stay with Android; optional separate App Lock password uses a local verifier. */
final class FreezerDeviceAuth {
    private static final int REQUEST=269;
    private final Activity activity;
    private final String lockRule;
    private final boolean appLock;
    private CancellationSignal signal;
    private AlertDialog passwordDialog;
    private boolean customAttempt;
    private Consumer<Boolean> callback;
    private String title;

    FreezerDeviceAuth(Activity activity){this.activity=activity;this.appLock=false;this.lockRule=null;}
    FreezerDeviceAuth(Activity activity,boolean appLock){this.activity=activity;this.appLock=appLock;this.lockRule=null;}
    FreezerDeviceAuth(Activity activity,String lockRule){this.activity=activity;this.appLock=true;this.lockRule=lockRule;}
    boolean pending(){return callback!=null;}
    boolean ready(){
        KeyguardManager lock=activity.getSystemService(KeyguardManager.class);
        return lock!=null&&lock.isDeviceSecure()&&!lock.isDeviceLocked();
    }
    void start(String reason,Consumer<Boolean> done){
        if(pending()||activity.isFinishing()||activity.isDestroyed())return;
        KeyguardManager lock=activity.getSystemService(KeyguardManager.class);
        if(lock==null||!lock.isDeviceSecure()){
            new AlertDialog.Builder(activity).setTitle("Set up a screen lock")
                    .setMessage("Set a phone PIN, pattern or password to use this lock.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Open security settings",(d,w)->{
                        try{activity.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));}
                        catch(RuntimeException ignored){}
                    }).show();
            return;
        }
        callback=done;
        title=reason;
        customAttempt=appLock&&AppLockPassword.configured(activity);
        if(customAttempt){passwordDialog=AppLockPassword.verify(activity,title,this::finish);return;}
        if(appLock&&lockRule!=null&&!AppLockConfig.useBiometrics(activity,lockRule)){credential();return;}
        if(Build.VERSION.SDK_INT>=30)try{
            BiometricManager biometrics=activity.getSystemService(BiometricManager.class);
            if(biometrics!=null&&biometrics.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    ==BiometricManager.BIOMETRIC_SUCCESS){
                signal=new CancellationSignal();
                final CancellationSignal attempt=signal;
                int methods=BiometricManager.Authenticators.BIOMETRIC_WEAK|BiometricManager.Authenticators.DEVICE_CREDENTIAL;
                new BiometricPrompt.Builder(activity).setTitle(title).setSubtitle("Use your phone’s screen lock")
                        .setAllowedAuthenticators(methods).build()
                        .authenticate(attempt,activity.getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
                            @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result){
                                if(signal==attempt)finish(true);
                            }
                            @Override public void onAuthenticationError(int code,CharSequence message){
                                if(signal!=attempt)return;
                                if(code==BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE
                                    ||code==BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS
                                    ||code==BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT){
                                    signal=null;
                                    credential();
                                }else finish(false);
                            }
                        });
                return;
            }
        }catch(RuntimeException unsupported){signal=null;}
        if(appLock&&Build.VERSION.SDK_INT==29)try{
            // Android 10 provides BiometricManager.canAuthenticate. Android 9 falls
            // back to the OS device credential; FingerprintManager is absent in SDK 37.
            BiometricManager m=activity.getSystemService(BiometricManager.class);
            final boolean available=m!=null&&m.canAuthenticate()==BiometricManager.BIOMETRIC_SUCCESS;
            if(available){
                signal=new CancellationSignal();final CancellationSignal attempt=signal;
                new BiometricPrompt.Builder(activity).setTitle(title).setSubtitle("Use your phone’s screen lock")
                    .setNegativeButton("Use PIN, pattern or password",activity.getMainExecutor(),(d,w)->{
                        if(signal==attempt){signal=null;attempt.cancel();credential();}
                    }).build().authenticate(attempt,activity.getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
                        @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result){if(signal==attempt)finish(true);}
                        @Override public void onAuthenticationError(int code,CharSequence message){
                            if(signal!=attempt)return;
                            if(code==BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE||code==BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS
                                ||code==BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT){signal=null;credential();}
                            else finish(false);
                        }
                    });
                return;
            }
        }catch(RuntimeException unavailable){signal=null;}
        credential();
    }
    @SuppressWarnings("deprecation") private void credential(){
        try{
            KeyguardManager lock=activity.getSystemService(KeyguardManager.class);
            Intent confirmation=lock==null?null:lock.createConfirmDeviceCredentialIntent(title,"Use your phone’s screen lock");
            if(confirmation!=null){activity.startActivityForResult(confirmation,REQUEST);return;}
        }catch(RuntimeException unavailable){}
        finish(false);
    }
    void result(int request,int result){if(request==REQUEST)finish(result==Activity.RESULT_OK);}
    private void finish(boolean ok){
        Consumer<Boolean> done=callback;
        callback=null;signal=null;passwordDialog=null;
        if(done!=null&&!activity.isFinishing()&&!activity.isDestroyed())done.accept(ok&&ready()&&(!appLock||customAttempt==AppLockPassword.configured(activity)));
    }
    void cancelCustom(){if(passwordDialog!=null)passwordDialog.dismiss();}
    void destroy(){
        callback=null;
        AlertDialog dialog=passwordDialog;passwordDialog=null;if(dialog!=null)dialog.dismiss();
        CancellationSignal current=signal;
        signal=null;
        if(current!=null)current.cancel();
    }
}
