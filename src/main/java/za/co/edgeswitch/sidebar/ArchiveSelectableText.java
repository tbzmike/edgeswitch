package za.co.edgeswitch.sidebar;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.PersistableBundle;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.TextView;
import android.widget.Toast;

final class ArchiveSelectableText extends TextView {
    ArchiveSelectableText(Context c) {
        super(c);
        setTextIsSelectable(true);
        setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override public boolean onCreateActionMode(ActionMode mode,Menu menu){return true;}
            @Override public boolean onPrepareActionMode(ActionMode mode,Menu menu){
                // Keep OS selection local. Explicit Share is available on the card.
                boolean changed=false;
                for(int i=menu.size()-1;i>=0;i--){
                    int id=menu.getItem(i).getItemId();
                    if(id!=android.R.id.copy&&id!=android.R.id.selectAll){menu.removeItem(id);changed=true;}
                }
                return changed;
            }
            @Override public boolean onActionItemClicked(ActionMode mode,MenuItem item){return false;}
            @Override public void onDestroyActionMode(ActionMode mode){}
        });
    }

    @Override public boolean onTextContextMenuItem(int id){
        if(id!=android.R.id.copy)return super.onTextContextMenuItem(id);
        int a=getSelectionStart(),b=getSelectionEnd();
        int from=Math.min(a,b),to=Math.max(a,b);
        CharSequence text=getText();
        if(from>=0&&to>from&&to<=text.length()){
            copySensitive(getContext(),text.subSequence(from,to).toString());
            return true;
        }
        return false;
    }

    static void copySensitive(Context c,String text){
        if(text.isEmpty())return;
        ClipboardManager clipboard=c.getSystemService(ClipboardManager.class);
        if(clipboard==null)return;
        ClipData clip=ClipData.newPlainText("Notification",text);
        PersistableBundle extras=new PersistableBundle();
        extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
        clip.getDescription().setExtras(extras);
        clipboard.setPrimaryClip(clip);
        if(Build.VERSION.SDK_INT<33)Toast.makeText(c,"Notification copied",Toast.LENGTH_SHORT).show();
    }
}
