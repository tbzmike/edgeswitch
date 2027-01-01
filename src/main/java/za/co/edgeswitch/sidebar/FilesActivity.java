package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.window.OnBackInvokedDispatcher;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public final class FilesActivity extends Activity {
    private static final int TREE=509, STORAGE=510;
    static final String FLOATING="standalone_floating_files";
    private FilePanel browser;
    private LinearLayout root;
    private Ui.Palette colors;
    private boolean leaving;
    static Intent fullscreen(Context context,Bundle state){
        return new Intent(context,FilesActivity.class).putExtra(FilePanel.STATE,state)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        windowInsets();
        if(Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        rebuild(state==null?getIntent().getBundleExtra(FilePanel.STATE):state.getBundle(FilePanel.STATE));
    }
    private void windowInsets() {
        if(Build.VERSION.SDK_INT>=30) getWindow().setDecorFitsSystemWindows(false);
    }
    private void rebuild(Bundle state) {
        if(browser!=null) browser.close();
        colors=new Ui.Palette(this);
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(colors.bg);
        final int pad=Ui.dp(this,12);
        root.setPadding(pad,0,pad,pad);
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(pad+bars.left,bars.top,pad+bars.right,pad+bars.bottom);
            return i;
        });
        TextView back=Ui.action(this,"Back to floating Files",false,colors);
        back.setOnClickListener(v->returnPanel());
        LinearLayout windowActions=new LinearLayout(this);windowActions.setGravity(android.view.Gravity.CENTER_VERTICAL);
        windowActions.addView(back,new LinearLayout.LayoutParams(0,Ui.dp(this,40),1));
        TextView floating=Ui.action(this,"Floating window",false,colors);
        floating.setOnClickListener(v->returnFiles(true));
        LinearLayout.LayoutParams floatSize=new LinearLayout.LayoutParams(-2,Ui.dp(this,40));floatSize.setMarginStart(Ui.dp(this,6));
        windowActions.addView(floating,floatSize);
        Ui.place(this,root,windowActions,5);
        browser=new FilePanel(this,colors,new FilePanel.Host(){
            @Override public void pickFolder(){pickFolder(null);}
            @Override public void pickFolder(String volume){
                try {startActivityForResult(FilesFolderPickerActivity.picker(FilesActivity.this,volume),TREE);}
                catch(RuntimeException unavailable){Toast.makeText(FilesActivity.this,"Android’s folder picker is unavailable.",Toast.LENGTH_SHORT).show();}
            }
            @Override public void storagePermission(){
                try {startActivityForResult(FilesFolderPickerActivity.storageSettings(FilesActivity.this),STORAGE);}
                catch(RuntimeException unavailable){Toast.makeText(FilesActivity.this,"Storage settings unavailable.",Toast.LENGTH_SHORT).show();}
            }
            @Override public void fullscreen(Bundle state) {}
            @Override public void externalOpened() {}
        },true,state);
        root.addView(browser,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==STORAGE){rebuild(null);return;}
        if(request==TREE && result==RESULT_OK) {
            if(FilesFolders.accept(this,data)) rebuild(FilesFolderPickerActivity.selected(this));
            else Toast.makeText(this,"Android didn’t grant read access to that folder.",Toast.LENGTH_SHORT).show();
        }
    }
    @Override public void onBackPressed(){back();}
    private void back(){if(browser==null || !browser.back())returnPanel();}
    private void returnPanel(){returnFiles(getIntent().getBooleanExtra(FLOATING,false));}
    private void returnFiles(boolean floating) {
        if(leaving||isFinishing())return;
        leaving=true;
        if(Settings.canDrawOverlays(this))try {
            startForegroundService(new Intent(this,SidebarService.class).setAction(SidebarService.OPEN_FILES)
                    .putExtra(FLOATING,floating).putExtra(FilePanel.STATE,browser==null?null:browser.state()));
        } catch(RuntimeException unavailable){ /* Handle fallback. */ }
        finish();
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if(browser!=null)state.putBundle(FilePanel.STATE,browser.state());
    }
    @Override protected void onDestroy(){
        if(browser!=null)browser.close();
        super.onDestroy();
    }
}
