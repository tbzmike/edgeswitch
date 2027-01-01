package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.hardware.Camera;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.view.Gravity;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.zxing.Result;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Foreground-only camera. Never retains pictures; scan history is optional. */
@SuppressWarnings("deprecation")
public final class BarcodeScannerActivity extends Activity implements SurfaceHolder.Callback {
    private static final int CAMERA_PERMISSION=41, MAX_IMAGE=1600;
    private final ExecutorService decoder=Executors.newSingleThreadExecutor(r->new Thread(r,"EdgeSwitch scan decode"));
    private Ui.Palette colors;
    private LinearLayout rows;
    private TextView status,torch,permission;
    private FrameLayout preview;
    private SurfaceView surface;
    private Camera camera;
    private boolean visible,scanning,loading,picking,permissionPending,torchOn,disposed;
    private int frames,imageRequest=100,scanGeneration;
    private boolean cameraAsked;
    private boolean browsingHistory;
    private Runnable pendingAuto;
    private static final String AUTO="barcode_auto_open_search";

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        colors=new Ui.Palette(this);
        if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false);
        // Results can contain private data such as Wi-Fi keys; never save or show them in Recents.
        showScanner();
        if(state==null)requestCamera();
        else{
            cameraAsked=state.getBoolean("cameraAsked");
            imageRequest=state.getInt("imageRequest",100);
            picking=state.getBoolean("picking");
        }
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        setIntent(intent);
        ++scanGeneration;
        picking=loading=false;
        stopCamera();
        showScanner();
        if(!cameraAsked)requestCamera();
    }
    @Override protected void onResume(){
        super.onResume();
        visible=true;
        syncPermission();
        startCamera();
        dispatchPending();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putBoolean("cameraAsked",cameraAsked);
        state.putBoolean("picking",picking);
        state.putInt("imageRequest",imageRequest);
    }
    @Override protected void onPause(){
        visible=false;
        stopCamera();
        super.onPause();
    }
    @Override protected void onDestroy(){
        disposed=true;
        stopCamera();
        decoder.shutdownNow();
        super.onDestroy();
    }

    private void screen(String title,boolean scroll){
        rows=new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setBackgroundColor(colors.bg);
        int gap=Ui.dp(this,16);
        rows.setPadding(gap,gap,gap,gap);
        // SDK 36 enforces edge-to-edge; keep scanner controls inside the visible safe region.
        rows.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){
                android.graphics.Insets safe=insets.getInsets(android.view.WindowInsets.Type.systemBars()
                        |android.view.WindowInsets.Type.displayCutout());
                v.setPadding(gap+safe.left,gap+safe.top,gap+safe.right,gap+safe.bottom);
            }else v.setPadding(gap+insets.getSystemWindowInsetLeft(),gap+insets.getSystemWindowInsetTop(),
                    gap+insets.getSystemWindowInsetRight(),gap+insets.getSystemWindowInsetBottom());
            return insets;
        });
        if(scroll){
            ScrollView s=new ScrollView(this);
            s.setFillViewport(true);
            s.setBackgroundColor(colors.bg);
            s.addView(rows);
            setContentView(s);
        }else setContentView(rows);
        TextView heading=Ui.label(this,title,24,colors.text);
        Ui.emphasize(heading);
        Ui.place(this,rows,heading,0);
        rows.requestApplyInsets();
    }

    private TextView action(String label,boolean primary,Runnable run){
        TextView v=Ui.action(this,label,primary,colors);
        v.setFocusable(true);
        v.setOnClickListener(w->run.run());
        Ui.place(this,rows,v,8);
        return v;
    }

    private void showScanner(){
        pendingAuto=null;
        scanning=true;
        browsingHistory=false;
        screen("QR and barcode scanner",false);
        status=Ui.label(this,"Point the camera at a code, or choose an image.",14,colors.sub);
        Ui.place(this,rows,status,6);
        autoToggle();
        preview=new FrameLayout(this);
        preview.setBackgroundColor(Color.BLACK);
        surface=new SurfaceView(this);
        surface.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        preview.addView(surface,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        rows.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
        surface.getHolder().addCallback(this);
        permission=action("Enable camera",true,this::enableCamera);
        action("Choose image",false,this::chooseImage);
        torch=action("Turn torch on",false,this::toggleTorch);
        torch.setVisibility(View.GONE);
        action("Scan history",false,this::showHistory);
        action("Close",false,this::finish);
        syncPermission();
        startCamera();
    }

    private boolean autoEnabled(){return Ui.prefs(this).getBoolean(AUTO,false);}

    private void autoToggle(){
        android.widget.Switch toggle=new android.widget.Switch(this);
        toggle.setText("Auto-open QR links and search barcodes");
        toggle.setTextColor(colors.text);
        toggle.setMinHeight(Ui.dp(this,48));
        toggle.setChecked(autoEnabled());
        toggle.setOnCheckedChangeListener((v,enabled)->Ui.prefs(this).edit().putBoolean(AUTO,enabled).apply());
        Ui.place(this,rows,toggle,6);
        Ui.place(this,rows,Ui.label(this,"For new scans. Opens web links and sends product barcodes to your search engine.",13,colors.sub),2);
    }

    private void dispatchPending(){
        if(!visible||disposed||isFinishing()||pendingAuto==null)return;
        Runnable next=pendingAuto;
        pendingAuto=null;
        android.app.KeyguardManager keyguard=getSystemService(android.app.KeyguardManager.class);
        if(autoEnabled()&&ManualData.interactive(this)&&(keyguard==null||!keyguard.isKeyguardLocked()))next.run();
    }

    private boolean cameraAllowed(){
        return checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;
    }
    private void syncPermission(){
        if(!scanning||permission==null||preview==null)return;
        boolean allowed=cameraAllowed();
        preview.setVisibility(allowed?View.VISIBLE:View.GONE);
        permission.setVisibility(allowed?View.GONE:View.VISIBLE);
        if(!allowed){
            permission.setText("Enable camera");
            permission.setOnClickListener(v->enableCamera());
        }
        if(!allowed)status.setText("Allow camera access to scan live, or choose an image without camera access.");
    }
    private void enableCamera(){
        if(cameraAsked&&!cameraAllowed()&&!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)){
            try{
                startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package",getPackageName(),null)));
                return;
            }catch(RuntimeException ignored){/* Keep image import usable. */}
        }
        requestCamera();
    }
    private void requestCamera(){
        if(cameraAllowed()||permissionPending)return;
        permissionPending=true;
        cameraAsked=true;
        requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_PERMISSION);
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        if(code!=CAMERA_PERMISSION)return;
        permissionPending=false;
        syncPermission();
        startCamera();
    }

    @Override public void surfaceCreated(SurfaceHolder holder){startCamera();}
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){
        if(camera!=null)fitPreview();
        else startCamera();
    }
    @Override public void surfaceDestroyed(SurfaceHolder holder){
        if(surface!=null&&holder==surface.getHolder())stopCamera();
    }

    private void startCamera(){
        if(disposed||!visible||!scanning||picking||loading||camera!=null||!cameraAllowed()
                ||surface==null||!surface.getHolder().getSurface().isValid())return;
        try{
            int count=Camera.getNumberOfCameras();
            if(count==0){status.setText("No camera found. You can still choose an image.");return;}
            Camera.CameraInfo info=new Camera.CameraInfo();
            int cameraId=0;
            for(int i=0;i<count;i++){
                Camera.getCameraInfo(i,info);
                if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){cameraId=i;break;}
            }
            Camera.getCameraInfo(cameraId,info);
            camera=Camera.open(cameraId);
            Camera.Parameters p=camera.getParameters();
            Camera.Size best=null;
            for(Camera.Size candidate:p.getSupportedPreviewSizes()){
                int pixels=candidate.width*candidate.height;
                if(pixels<=1280*960&&(best==null||pixels>best.width*best.height))best=candidate;
            }
            if(best!=null)p.setPreviewSize(best.width,best.height);
            p.setPreviewFormat(android.graphics.ImageFormat.NV21);
            List<String> focus=p.getSupportedFocusModes();
            if(focus!=null&&focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            camera.setParameters(p);
            int rotation=getDisplayRotation();
            int orientation=info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT
                    ?(360-(info.orientation+rotation)%360)%360:(info.orientation-rotation+360)%360;
            camera.setDisplayOrientation(orientation);
            camera.setPreviewDisplay(surface.getHolder());
            camera.startPreview();
            Camera.Size size=camera.getParameters().getPreviewSize();
            sensorWidth=orientation%180==0?size.width:size.height;
            sensorHeight=orientation%180==0?size.height:size.width;
            fitPreview();
            List<String> flash=camera.getParameters().getSupportedFlashModes();
            torchOn=false;
            if(torch!=null){
                torch.setText("Turn torch on");
                torch.setVisibility(flash!=null&&flash.contains(Camera.Parameters.FLASH_MODE_TORCH)
                        &&flash.contains(Camera.Parameters.FLASH_MODE_OFF)?View.VISIBLE:View.GONE);
            }
            frames=0;
            status.setText("Point the camera at a code.");
            nextFrame(camera);
        }catch(RuntimeException|IOException problem){
            stopCamera();
            if(status!=null)status.setText("Camera unavailable. Try again or choose an image.");
            if(permission!=null){permission.setText("Retry camera");permission.setOnClickListener(v->startCamera());
                permission.setVisibility(View.VISIBLE);}
        }
    }

    private int sensorWidth,sensorHeight;
    private int getDisplayRotation(){
        int value=getWindowManager().getDefaultDisplay().getRotation();
        return value==Surface.ROTATION_90?90:value==Surface.ROTATION_180?180:value==Surface.ROTATION_270?270:0;
    }
    private void fitPreview(){
        if(preview==null||surface==null||sensorWidth<1||sensorHeight<1)return;
        int width=preview.getWidth(),height=preview.getHeight();
        if(width<1||height<1)return;
        float scale=Math.min((float)width/sensorWidth,(float)height/sensorHeight);
        int w=Math.max(1,Math.round(sensorWidth*scale)),h=Math.max(1,Math.round(sensorHeight*scale));
        FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)surface.getLayoutParams();
        if(p.width==w&&p.height==h)return;
        p.width=w;p.height=h;
        surface.setLayoutParams(p);
    }

    private void nextFrame(Camera expected){
        if(expected!=camera||!visible||!scanning||loading||picking)return;
        try{
            Camera.Size size=expected.getParameters().getPreviewSize();
            expected.setOneShotPreviewCallback((bytes,source)->{
                if(source!=camera||!visible||disposed||!scanning)return;
                final boolean thorough=++frames%3==0;
                decoder.execute(()->{
                    Result result;
                    try{result=ScanDecoder.frame(bytes,size.width,size.height,thorough);}
                    catch(RuntimeException invalid){result=null;}
                    Result found=result;
                    runOnUiThread(()->{
                        if(source!=camera||!visible||disposed||!scanning)return;
                        if(found!=null)showResult(found);
                        else surface.postDelayed(()->nextFrame(source),120);
                    });
                });
            });
        }catch(RuntimeException unavailable){stopCamera();}
    }

    private void toggleTorch(){
        if(camera==null)return;
        try{
            Camera.Parameters p=camera.getParameters();
            p.setFlashMode(torchOn?Camera.Parameters.FLASH_MODE_OFF:Camera.Parameters.FLASH_MODE_TORCH);
            camera.setParameters(p);
            torchOn=!torchOn;
            torch.setText(torchOn?"Turn torch off":"Turn torch on");
        }catch(RuntimeException unavailable){status.setText("Torch unavailable on this camera.");}
    }

    private void stopCamera(){
        Camera old=camera;
        camera=null;
        if(old!=null){
            try{old.setPreviewCallback(null);old.stopPreview();}catch(RuntimeException ignored){}
            try{old.release();}catch(RuntimeException ignored){}
        }
        torchOn=false;
        if(torch!=null)torch.setVisibility(View.GONE);
    }

    private void chooseImage(){
        if(loading||picking)return;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try{
            picking=true;
            stopCamera();
            imageRequest=imageRequest>=60000?100:imageRequest+1;
            startActivityForResult(i,imageRequest);
        }catch(RuntimeException missing){
            picking=false;
            status.setText("No image picker is available.");
            startCamera();
        }
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=imageRequest||!picking)return;
        picking=false;
        if(result!=RESULT_OK||data==null||data.getData()==null){startCamera();return;}
        Uri image=data.getData();
        if(!"content".equals(image.getScheme())){status.setText("Choose an image from the image picker.");return;}
        status.setText("Looking for a code in the image…");
        loading=true;
        final int generation=scanGeneration;
        decoder.execute(()->{
            Result read=null;
            Bitmap bitmap=null;
            try{
                bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),image),
                        (dec,metadata,source)->{
                            int width=metadata.getSize().getWidth(),height=metadata.getSize().getHeight();
                            float scale=Math.min(1f,(float)MAX_IMAGE/Math.max(width,height));
                            dec.setTargetSize(Math.max(1,Math.round(width*scale)),Math.max(1,Math.round(height*scale)));
                            dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        });
                int w=bitmap.getWidth(),h=bitmap.getHeight();
                if(w>0&&h>0&&w<=MAX_IMAGE&&h<=MAX_IMAGE){
                    int[] pixels=new int[w*h];
                    bitmap.getPixels(pixels,0,w,0,0,w,h);
                    read=ScanDecoder.image(pixels,w,h);
                }
            }catch(IOException|RuntimeException invalid){/* An unreadable item is not a code. */}
            finally{if(bitmap!=null)bitmap.recycle();}
            final Result found=read;
            runOnUiThread(()->{
                if(disposed||generation!=scanGeneration||!scanning)return;
                loading=false;
                if(found!=null)showResult(found);
                else{
                    startCamera();
                    status.setText("No readable code found in that image. Try a clearer image.");
                }
            });
        });
    }

    private void showHistory(){
        pendingAuto=null;
        ++scanGeneration;
        scanning=loading=picking=false;
        browsingHistory=true;
        stopCamera();
        screen("Scan history",true);
        android.widget.Switch save=new android.widget.Switch(this);
        save.setText("Save future scans on this device");
        save.setTextColor(colors.text);
        save.setMinHeight(Ui.dp(this,48));
        save.setChecked(ScanHistory.enabled(this));
        save.setOnCheckedChangeListener((v,enabled)->ScanHistory.enable(this,enabled));
        Ui.place(this,rows,save,8);
        Ui.place(this,rows,Ui.label(this,"History is off by default. Turning it off keeps existing scans until you clear them. "
                +"Wi-Fi and authenticator setup codes aren’t saved.",14,colors.sub),6);
        List<ScanHistory.Entry> items=ScanHistory.list(this);
        if(items.isEmpty())Ui.place(this,rows,Ui.label(this,"No saved scans.",16,colors.sub),10);
        else{
            action("Clear scan history",false,()->new android.app.AlertDialog.Builder(this)
                    .setTitle("Clear scan history?")
                    .setMessage("This removes saved scans from this device.")
                    .setPositiveButton("Clear",(dialog,which)->{ScanHistory.clear(this);showHistory();})
                    .setNegativeButton("Cancel",null).show());
        }
        action("Back to scanner",false,this::showScanner);
        int ordinal=0;
        for(ScanHistory.Entry item:items){
            ++ordinal;
            URI route=ScanDecoder.route(item.value);
            String detail=route!=null&&route.getHost()!=null?route.getHost()
                    :ScanDecoder.retail(item.format,item.value)?item.value:"Saved code #"+ordinal;
            java.util.Date at=new java.util.Date(item.at);
            String when=android.text.format.DateFormat.getMediumDateFormat(this).format(at)+" "
                    +android.text.format.DateFormat.getTimeFormat(this).format(at);
            action(item.format.name().replace('_',' ')+" · "+detail+" · "+when,false,
                    ()->showResult(item.format,item.value,item));
        }
    }

    private void showResult(Result result){
        ScanHistory.remember(this,result.getBarcodeFormat(),result.getText());
        showResult(result.getBarcodeFormat(),result.getText(),null);
        if(!autoEnabled())return;
        URI web=SharedWebLinks.parse(result.getText(),false);
        if(web!=null)pendingAuto=()->open(web,result.getText(),true);
        else if(ScanDecoder.retail(result.getBarcodeFormat(),result.getText()))
            pendingAuto=()->searchBarcode(result.getText(),true);
        dispatchPending();
    }

    private void showResult(com.google.zxing.BarcodeFormat format,String value,ScanHistory.Entry archived){
        scanning=false;
        browsingHistory=archived!=null;
        stopCamera();
        screen("Scan result",true);
        Ui.place(this,rows,Ui.label(this,format.name().replace('_',' '),14,colors.sub),8);
        TextView text=Ui.label(this,value,18,colors.text);
        text.setTextDirection(View.TEXT_DIRECTION_LTR);
        Ui.place(this,rows,text,8);
        URI route=ScanDecoder.route(value);
        if(route!=null){
            if(route.getHost()!=null)Ui.place(this,rows,Ui.label(this,"Website: "+route.getHost(),14,colors.sub),6);
            action("Open with EdgeSwitch",true,()->open(route,value,false));
        }
        if(ScanDecoder.retail(format,value)&&(autoEnabled()||Ui.prefs(this).getBoolean(WebSearch.ENABLED,false)))
            action("Search web for this barcode",true,()->searchBarcode(value,false));
        if(archived==null)autoToggle();
        action("Copy result",false,()->copy(value));
        if(archived!=null){
            action("Delete this scan",false,()->new android.app.AlertDialog.Builder(this)
                    .setTitle("Delete this scan?")
                    .setPositiveButton("Delete",(dialog,which)->{ScanHistory.remove(this,archived);showHistory();})
                    .setNegativeButton("Cancel",null).show());
        }
        action("Scan history",false,this::showHistory);
        action("Scan another",false,this::showScanner);
        action("Close",false,this::finish);
    }

    @Override public void onBackPressed(){
        if(browsingHistory){showScanner();return;}
        super.onBackPressed();
    }

    private void searchBarcode(String value,boolean automatic){
        WebSearch.LaunchResult outcome=WebSearch.launch(this,WebSearch.engine(Ui.prefs(this)),value,
                Ui.prefs(this).getBoolean(WebSearch.ACCOUNT_SESSION,false),automatic);
        if(outcome==WebSearch.LaunchResult.NO_BROWSER)
            android.widget.Toast.makeText(this,"No compatible browser found.",android.widget.Toast.LENGTH_SHORT).show();
    }

    private void open(URI route,String original,boolean automatic){
        // The private route also works if EdgeSwitch isn't the system default browser.
        boolean mail="mailto".equals(route.getScheme());
        Intent i=new Intent(mail?Intent.ACTION_SENDTO:Intent.ACTION_VIEW,
                Uri.parse(route.toASCIIString()),this,ScannedRouteActivity.class).putExtra(ScannedRouteActivity.AUTO,automatic)
                .putExtra(ScannedRouteActivity.ORIGINAL_LINK,original);
        try{startActivity(i);}
        catch(RuntimeException unavailable){
            android.widget.Toast.makeText(this,"Could not open this link.",android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private void copy(String value){
        ClipboardManager clipboard=getSystemService(ClipboardManager.class);
        if(clipboard==null)return;
        ClipData clip=ClipData.newPlainText("Scanned code",value);
        PersistableBundle flags=new PersistableBundle();
        flags.putBoolean("android.content.extra.IS_SENSITIVE",true);
        clip.getDescription().setExtras(flags);
        clipboard.setPrimaryClip(clip);
        if(Build.VERSION.SDK_INT<33)
            android.widget.Toast.makeText(this,"Copied.",android.widget.Toast.LENGTH_SHORT).show();
    }
}
