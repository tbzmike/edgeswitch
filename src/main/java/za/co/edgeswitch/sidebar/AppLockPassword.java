package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Base64;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Separate app-private salted verifier. Not exported in rule backups. */
final class AppLockPassword {
    static final String RECORD="custom_password_verifier";
    private static final String FAILS="custom_password_failures", UNTIL="custom_password_retry_wall";
    private static long elapsedUntil;
    private static boolean busy;
    private AppLockPassword(){}
    static boolean configured(Context c){return AppLockConfig.prefs(c).contains(RECORD);}
    static String label(Context c){return configured(c)?"Unlock with App Lock password":"Unlock with device authentication";}
    private static synchronized long waitMs(Context c){
        long now=System.currentTimeMillis(), wall=AppLockConfig.prefs(c).getLong(UNTIL,0);
        return Math.max(Math.max(0,Math.min(60_000,wall-now)),Math.max(0,elapsedUntil-SystemClock.elapsedRealtime()));
    }
    private static synchronized void recordAttempt(Context c,boolean success){
        SharedPreferences p=AppLockConfig.prefs(c);
        int failures=success?0:Math.min(5,Math.max(0,p.getInt(FAILS,0))+1);
        long delay=AppLockPasswordPolicy.delayMillis(failures);
        elapsedUntil=SystemClock.elapsedRealtime()+delay;
        p.edit().putInt(FAILS,failures).putLong(UNTIL,System.currentTimeMillis()+delay).commit();
    }
    private static synchronized boolean acquire(){if(busy)return false;busy=true;return true;}
    private static synchronized void release(){busy=false;}
    private static String encoded(byte[] bytes){return Base64.encodeToString(bytes,Base64.NO_WRAP);}
    private static byte[] decoded(String text){return Base64.decode(text,Base64.NO_WRAP);}
    private static char[] read(EditText field){
        Editable e=field.getText();char[] value=new char[e.length()];e.getChars(0,e.length(),value,0);e.clear();return value;
    }
    private static EditText input(Activity a,String hint){
        EditText field=new EditText(a);field.setSingleLine(true);field.setHint(hint);field.setContentDescription(hint);
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(AppLockPasswordPolicy.MAX)});
        field.setSaveEnabled(false);field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setFilterTouchesWhenObscured(true);return field;
    }
    private static LinearLayout form(Activity a){
        LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(a,20);l.setPadding(pad,0,pad,0);return l;
    }
    private static boolean visible(Activity a,AlertDialog d){
        return !a.isDestroyed()&&!a.isFinishing()&&d.isShowing()&&d.getWindow()!=null
            &&d.getWindow().getDecorView().hasWindowFocus()&&!AppLockConfig.locked(a)&&ManualData.interactive(a);
    }
    private static void secure(AlertDialog d){
        if(d.getWindow()!=null){d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            if(Build.VERSION.SDK_INT>=31)d.getWindow().setHideOverlayWindows(true);}
    }
    static AlertDialog verify(Activity a,String title,Consumer<Boolean> callback){
        EditText field=input(a,"App Lock password");LinearLayout panel=form(a);panel.addView(field);
        final boolean[] finished={false};
        final String original=AppLockConfig.prefs(a).getString(RECORD,"");
        AlertDialog d=new AlertDialog.Builder(a).setTitle(title).setMessage("Enter your separate App Lock password. Phone credentials cannot substitute for it.")
            .setView(panel).setNegativeButton("Cancel",null).setPositiveButton("Unlock",null).create();
        d.setOnDismissListener(ignored->{field.getText().clear();if(!finished[0]){finished[0]=true;callback.accept(false);}});
        d.show();secure(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setFilterTouchesWhenObscured(true);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!visible(a,d))return;
            long wait=waitMs(a);
            if(wait>0){field.setError("Try again in "+((wait+999)/1000)+" seconds.");return;}
            if(!acquire())return;
            char[] password=read(field);d.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            Context app=a.getApplicationContext();
            new Thread(()->{
                boolean ok=false;
                try{String[] parts=original.split(":",-1);
                    ok=parts.length==3&&parts[0].equals("1")&&AppLockPasswordPolicy.verify(password,decoded(parts[1]),decoded(parts[2]));
                    if(original.equals(AppLockConfig.prefs(app).getString(RECORD,"")))recordAttempt(app,ok);
                }catch(Exception ignored){}
                finally{Arrays.fill(password,'\0');release();}
                final boolean accepted=ok;
                a.runOnUiThread(()->{
                    if(finished[0]||!d.isShowing())return;
                    if(accepted&&visible(a,d)&&original.equals(AppLockConfig.prefs(a).getString(RECORD,""))){
                        finished[0]=true;d.dismiss();callback.accept(true);
                    }else{
                        d.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);field.setError("Password not accepted. Try again.");
                    }
                });
            },"AppLock-password-check").start();
        });
        return d;
    }
    static void change(Activity a,BooleanSupplier allowed,Runnable changed){
        if(!allowed.getAsBoolean())return;
        LinearLayout panel=form(a);EditText first=input(a,"New password (6–128 characters)"),second=input(a,"Confirm password");
        panel.addView(first);panel.addView(second);
        AlertDialog d=new AlertDialog.Builder(a).setTitle(configured(a)?"Change App Lock password":"Set custom App Lock password")
            .setMessage("This password replaces phone authentication for App Lock prompts and App Lock settings only. Keep it somewhere safe. Android still controls permissions, stopping and removal. Clearing app data resets App Lock.")
            .setView(panel).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
        d.setOnDismissListener(ignored->{first.getText().clear();second.getText().clear();});
        d.show();secure(d);d.getButton(AlertDialog.BUTTON_POSITIVE).setFilterTouchesWhenObscured(true);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!allowed.getAsBoolean()||!visible(a,d))return;
            char[] one=read(first),two=read(second);
            boolean valid=AppLockPasswordPolicy.valid(one)&&Arrays.equals(one,two);Arrays.fill(two,'\0');
            if(!valid||!acquire()){Arrays.fill(one,'\0');first.setError("Enter matching passwords of at least 6 characters.");return;}
            d.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            new Thread(()->{
                String record=null;byte[] hash=null;
                try{byte[] salt=AppLockPasswordPolicy.salt();hash=AppLockPasswordPolicy.derive(one,salt);record="1:"+encoded(salt)+":"+encoded(hash);}
                catch(Exception ignored){}
                finally{Arrays.fill(one,'\0');if(hash!=null)Arrays.fill(hash,(byte)0);release();}
                final String next=record;
                a.runOnUiThread(()->{
                    if(!d.isShowing())return;
                    if(next!=null&&allowed.getAsBoolean()&&visible(a,d)&&AppLockConfig.prefs(a).edit().putString(RECORD,next).remove(FAILS).remove(UNTIL).commit()){
                        elapsedUntil=0;d.dismiss();changed.run();
                    }else{d.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);first.setError("Password was not saved.");}
                });
            },"AppLock-password-create").start();
        });
    }
    static boolean remove(Context c){
        boolean ok=AppLockConfig.prefs(c).edit().remove(RECORD).remove(FAILS).remove(UNTIL).commit();
        if(ok)elapsedUntil=0;return ok;
    }
}
