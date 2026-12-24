package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/** One-shot torch toggle using Android's current state, without opening the camera. */
public final class HandleTorchActivity extends Activity {
    private final Handler main=new Handler(Looper.getMainLooper());
    private CameraManager camera;
    private CameraManager.TorchCallback listener;
    private boolean requesting,done;
    private final Runnable timeout=()->finishWith("Flashlight state is unavailable.");
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(!allowed()){finish();return;}
        if(!getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)){
            finishWith("This phone does not have a flashlight.");return;
        }
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            requesting=true;
            requestPermissions(new String[]{Manifest.permission.CAMERA},1);
        }else toggle();
    }
    private boolean allowed(){
        return HandleActionsActivity.unlocked(this)
                &&(HandleActionsActivity.config(this)&HandleActionsPolicy.TORCH)!=0;
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        requesting=false;
        if(request==1&&grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED&&allowed())toggle();
        else finishWith("Camera permission is needed to control the flashlight.");
    }
    private void toggle(){
        if(!allowed()){finish();return;}
        try{
            camera=getSystemService(CameraManager.class);
            if(camera==null){finishWith("Flashlight unavailable.");return;}
            String rear=null,any=null;
            for(String id:camera.getCameraIdList()){
                CameraCharacteristics caps=camera.getCameraCharacteristics(id);
                if(!Boolean.TRUE.equals(caps.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)))continue;
                if(any==null)any=id;
                if(Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(caps.get(CameraCharacteristics.LENS_FACING))){
                    rear=id;break;
                }
            }
            final String selected=rear!=null?rear:any;
            if(selected==null){finishWith("No flashlight found.");return;}
            listener=new CameraManager.TorchCallback(){
                @Override public void onTorchModeUnavailable(String id){
                    if(selected.equals(id))finishWith("Flashlight is busy or unavailable.");
                }
                @Override public void onTorchModeChanged(String id,boolean enabled){
                    if(done||!selected.equals(id))return;
                    if(!allowed()){finishWith(null);return;}
                    try{
                        camera.setTorchMode(id,!enabled);
                        finishWith(null);
                    }catch(Exception unavailable){finishWith("Android could not toggle the flashlight.");}
                }
            };
            camera.registerTorchCallback(listener,main);
            main.postDelayed(timeout,2000);
        }catch(Exception unavailable){finishWith("Android could not access the flashlight.");}
    }
    private void finishWith(String message){
        if(done)return;
        done=true;
        release();
        if(message!=null)Toast.makeText(this,message,Toast.LENGTH_SHORT).show();
        finish();
    }
    private void release(){
        main.removeCallbacks(timeout);
        if(camera!=null&&listener!=null){
            try{camera.unregisterTorchCallback(listener);}catch(RuntimeException ignored){}
            listener=null;
        }
    }
    @Override protected void onStop(){
        super.onStop();
        if(!requesting)finishWith(null);
    }
    @Override protected void onDestroy(){done=true;release();super.onDestroy();}
}
