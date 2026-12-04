package za.co.edgeswitch.pintest;
import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.LauncherApps;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicBoolean;

public final class PinTest extends Instrumentation {
 static final String EDGE="za.co.edgeswitch.sidebar",FIXTURE="za.co.edgeswitch.folderfixture",HOME="android.app.role.HOME";
 UiAutomation ui;
 LauncherApps api;
 SharedPreferences prefs;
 String oldHome;
 boolean capture,setup;
 @Override public void onCreate(Bundle b){super.onCreate(b);oldHome=b==null?null:b.getString("oldHome");capture=b!=null&&"yes".equals(b.getString("capture"));setup=b!=null&&"yes".equals(b.getString("setup"));start();}
 @Override public void onStart(){
  Bundle out=new Bundle();
  try {
   require(oldHome!=null&&oldHome.matches("[a-zA-Z][a-zA-Z0-9_.]+")&&!EDGE.equals(oldHome),"Missing existing Home package");
   ui=getUiAutomation();
   api=getTargetContext().getSystemService(LauncherApps.class);
   prefs=getTargetContext().getSharedPreferences("sidebar",0);
   if(setup){
    android.content.pm.PackageManager pm=getTargetContext().getPackageManager();
    ComponentName home=new ComponentName(EDGE,EDGE+".ShortcutCaptureHome");
    pm.setComponentEnabledSetting(home,android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        android.content.pm.PackageManager.DONT_KILL_APP);
    require(pm.getComponentEnabledSetting(home)==android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        "Capture alias was not enabled by its owner");
    out.putString("stream","\nSETUP PASSED: EdgeSwitch enabled its own Home alias.\n");
    finish(Activity.RESULT_OK,out);
    return;
   }
   if(capture){
    require(api.hasShortcutHostPermission(),"Target not Home for capture");
    prefs.edit().putBoolean("shortcut_capture_active",true).remove("user_captured_shortcuts").remove("pins").commit();
    ActivityMonitor captureDialog=addMonitor(EDGE+".PinShortcutActivity",null,false);
    Activity captureScreen=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".ShortcutCaptureActivity"))
       .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    runOnMainSync(()->captureScreen.startActivity(new Intent().setComponent(new ComponentName(FIXTURE,FIXTURE+".Publisher"))
       .putExtra("request",true)));
    Activity confirmation=captureDialog.waitForActivityWithTimeout(60000);
    require(confirmation!=null,"No platform pin-confirmation activity");
    await("Android pin-confirmation dialog accepted",()->clickDialog(confirmation,"confirmation","Save shortcut"),45000);
    await("Exact Downloads shortcut saved",()->prefs.getString("user_captured_shortcuts","").contains("fixture-Download"),45000);
    prefs.edit().putBoolean("shortcut_capture_restore",true).commit();
    out.putString("stream","\nCAPTURE PASSED: exact shortcut saved.\n");
    finish(Activity.RESULT_OK,out);
    return;
   }
   require(!api.hasShortcutHostPermission(),"Usual launcher not restored");
   Activity manager=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".ShortcutCaptureActivity"))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
   AtomicBoolean menu=new AtomicBoolean();
   runOnMainSync(()->{
    View row=findView(manager.getWindow().getDecorView(),"Downloads · Folder Fixture");
    if(row!=null)menu.set(row.performClick());
   });
   require(menu.get(),"Saved Downloads missing after restoring Home");
   await("Saved Downloads open action tapped",()->clickDialog(manager,"selectedShortcutDialog","Open"),45000);
   await("Exact private Downloads activity resumed with folder extras",()->{
    for(String line:shell("dumpsys activity activities").split("\\n")) 
     if(line.contains("topResumedActivity=")&&line.contains(FIXTURE+"/.Downloads")) return true;
    return false;
   },60000);
   require(!api.hasShortcutHostPermission(),"Launch must succeed after dropping Home role");
   out.putString("stream","\nPASS: captured publisher pin reopened exact Downloads after restoring the usual launcher.\n");
   finish(Activity.RESULT_OK,out);
  }catch(Throwable e){
   if(ui!=null&&oldHome!=null&&oldHome.matches("[a-zA-Z][a-zA-Z0-9_.]+")&&!EDGE.equals(oldHome))
    try{shell("cmd role add-role-holder --user 0 "+HOME+" "+oldHome);}catch(Exception ignored){}
   out.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));
   finish(Activity.RESULT_CANCELED,out);
  }
 }
 private boolean clickDialog(Activity screen,String field,String text) throws Exception {
  java.lang.reflect.Field f=screen.getClass().getDeclaredField(field);
  f.setAccessible(true);
  AtomicBoolean clicked=new AtomicBoolean();
  runOnMainSync(()->{
   try {
    android.app.AlertDialog dialog=(android.app.AlertDialog)f.get(screen);
    if(dialog!=null&&dialog.isShowing()) {
     TextView button=dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
     if(button!=null&&text.contentEquals(button.getText())) clicked.set(button.performClick());
    }
   }catch(IllegalAccessException ex){ throw new AssertionError(ex); }
  });
  return clicked.get();
 }
 private static View findView(View v,String text){
  if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){View found=findView(((ViewGroup)v).getChildAt(i),text);if(found!=null)return found;}
  return null;
 }
 private static AccessibilityNodeInfo findNode(AccessibilityNodeInfo n,String text){
  if(n==null)return null;
  if(EDGE.contentEquals(String.valueOf(n.getPackageName()))&&text.contentEquals(String.valueOf(n.getText()))&&n.isClickable())return n;
  for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo found=findNode(n.getChild(i),text);if(found!=null)return found;}
  return null;
 }
 interface Check{boolean get()throws Exception;}
 private void await(String label,Check c,long ms)throws Exception{
  long end=SystemClock.elapsedRealtime()+ms;
  do{if(c.get()){report(label);return;}SystemClock.sleep(300);}while(SystemClock.elapsedRealtime()<end);
  throw new AssertionError(label+" failed");
 }
 private static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 private void report(String s){Bundle out=new Bundle();out.putString("stream","\n"+s+"\n");sendStatus(1,out);}
 private String shell(String command)throws Exception {
  try (java.io.InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command))){
   java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
   byte[] buffer=new byte[4096];for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);
   return new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);
  }
 }
}
