package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** Opt-in controls affect only presentation/manual review, never Android privilege or freeze protections. */
final class FreezeControls {
    static final String USE_ONCE="freeze_controls_use_once", ASK_END="freeze_controls_ask_end",
            UNDO="freeze_controls_undo", SHOW_AFTER="freeze_controls_undo_after",
            REVIEW_UNDO="freeze_controls_undo_review", REASONS="freeze_controls_reasons",
            DOT="freeze_controls_green_dot", CLEAR_REASONS="freeze_controls_clear_reasons";
    private FreezeControls(){}
    static boolean useOnceEnabled(Context c){return on(c,USE_ONCE);}
    static boolean askEnd(Context c){return on(c,ASK_END);}
    static boolean undoEnabled(Context c){return on(c,UNDO);}
    static boolean showUndoAfterBatch(Context c){return undoEnabled(c)&&on(c,SHOW_AFTER);}
    static boolean reviewUndo(Context c){return on(c,REVIEW_UNDO);}
    static boolean reasonsEnabled(Context c){return on(c,REASONS);}
    static boolean greenDot(Context c){return reasonsEnabled(c)&&on(c,DOT);}
    private static boolean on(Context c,String key){return Ui.prefs(c).getBoolean(key,true);}

    static void show(Activity activity){
        Ui.Palette colors=new Ui.Palette(activity);
        ScrollView scroll=new ScrollView(activity);
        LinearLayout page=new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(activity,18);
        page.setPadding(pad,pad,pad,pad);
        scroll.addView(page);
        Switch session=switchRow(activity,page,colors,"Use once",USE_ONCE);
        help(activity,page,colors,"Turn off to prevent new sessions. You can still end an active session.");
        Switch confirm=switchRow(activity,page,colors,"Ask before refreezing",ASK_END);
        confirm.setEnabled(session.isChecked()||UseOnceSession.hasActive(activity));
        session.setOnCheckedChangeListener((v,enabled)->{
            set(activity,USE_ONCE,enabled);
            confirm.setEnabled(enabled||UseOnceSession.hasActive(activity));
        });
        help(activity,page,colors,"Show which apps can be refrozen. Protected apps are still skipped even if this is off.");

        Switch undo=switchRow(activity,page,colors,"Undo Freeze All",UNDO);
        Switch button=switchRow(activity,page,colors,"Show Undo after a batch",SHOW_AFTER);
        Switch review=switchRow(activity,page,colors,"Review apps before restoring",REVIEW_UNDO);
        button.setEnabled(undo.isChecked());review.setEnabled(undo.isChecked());
        undo.setOnCheckedChangeListener((v,enabled)->{
            set(activity,UNDO,enabled);button.setEnabled(enabled);review.setEnabled(enabled);
        });
        help(activity,page,colors,"Only the last manual freeze batch is kept. Android authorization still applies.");

        Switch reasons=switchRow(activity,page,colors,"Freeze explanations",REASONS);
        Switch hold=switchRow(activity,page,colors,"Show on green-dot hold",DOT);
        hold.setEnabled(reasons.isChecked());
        reasons.setOnCheckedChangeListener((v,enabled)->{
            set(activity,REASONS,enabled);hold.setEnabled(enabled);
        });
        help(activity,page,colors,"When enabled, app decisions and sidebar sleep reasons are shown separately.");
        TextView clear=Ui.action(activity,"Clear last reason report",false,colors);
        clear.setOnClickListener(v->{
            FreezeRunReport.clear(activity);
            android.widget.Toast.makeText(activity,"Recorded freeze reasons cleared.",android.widget.Toast.LENGTH_SHORT).show();
        });
        Ui.place(activity,page,clear,8);
        new AlertDialog.Builder(activity).setTitle("Freeze controls").setView(scroll).setPositiveButton("Done",null).show();
    }
    private static void help(Activity a,LinearLayout p,Ui.Palette c,String message){
        Ui.place(a,p,Ui.label(a,message,13,c.sub),3);
    }
    private static Switch switchRow(Activity a,LinearLayout p,Ui.Palette c,String label,String key){
        Switch row=new Switch(a);
        row.setText(label);
        row.setTextColor(c.text);
        row.setMinHeight(Ui.dp(a,48));
        row.setChecked(on(a,key));
        row.setOnCheckedChangeListener((v,on)->set(a,key,on));
        Ui.place(a,p,row,5);
        return row;
    }
    private static void set(Context c,String key,boolean on){Ui.prefs(c).edit().putBoolean(key,on).apply();}
}
