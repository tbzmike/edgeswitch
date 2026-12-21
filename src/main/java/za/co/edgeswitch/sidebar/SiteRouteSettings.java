package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;

final class SiteRouteSettings {
    private static final int LIMIT=100;
    private SiteRouteSettings(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("incoming_site_exceptions",0);}
    static SiteRoutePolicy.Mode get(Context c,URI uri){
        String origin=RouteInput.webKey(uri);
        return origin==null?SiteRoutePolicy.Mode.DEFAULT:SiteRoutePolicy.read(prefs(c).getString(origin,null));
    }
    static void show(Activity activity){
        Ui.Palette colors=new Ui.Palette(activity);
        LinearLayout page=new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(activity,18);
        page.setPadding(pad,pad,pad,pad);
        ScrollView scroll=new ScrollView(activity);scroll.addView(page);
        render(activity,page,colors);
        new AlertDialog.Builder(activity).setTitle("Auto links exceptions").setView(scroll)
                .setPositiveButton("Done",null).show();
    }
    private static void render(Activity a,LinearLayout page,Ui.Palette colors){
        page.removeAllViews();
        Ui.place(a,page,Ui.label(a,"These rules apply when Auto links is on. Use the exact site address, including www if present. Paths are not saved.",14,colors.sub),6);
        TextView add=Ui.action(a,"Add site exception",true,colors);
        Ui.place(a,page,add,8);
        add.setOnClickListener(v->{
            EditText input=new EditText(a);
            input.setSingleLine(true);
            input.setSaveEnabled(false);
            input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
            input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            input.setHint("https://www.example.com");
            AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Add site exception").setView(input)
                    .setNegativeButton("Cancel",null).setPositiveButton("Continue",null).show();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{
                String key=SiteRoutePolicy.origin(input.getText().toString());
                if(key==null){input.setError("Enter a complete HTTP or HTTPS link.");return;}
                input.setText("");dialog.dismiss();edit(a,page,colors,key);
            });
        });
        ArrayList<String> keys=new ArrayList<>(prefs(a).getAll().keySet());
        Collections.sort(keys);
        if(keys.isEmpty())Ui.place(a,page,Ui.label(a,"No site exceptions.",14,colors.sub),6);
        for(String key:keys){
            if(!key.startsWith("website:"))continue;
            SiteRoutePolicy.Mode current=SiteRoutePolicy.read(prefs(a).getString(key,null));
            TextView row=Ui.action(a,key.substring("website:".length())+" · "+current.label,false,colors);
            row.setOnClickListener(v->edit(a,page,colors,key));
            Ui.place(a,page,row,6);
        }
    }
    private static void edit(Activity a,LinearLayout page,Ui.Palette colors,String key){
        SharedPreferences store=prefs(a);
        SiteRoutePolicy.Mode current=SiteRoutePolicy.read(store.getString(key,null));
        SiteRoutePolicy.Mode[] modes=SiteRoutePolicy.Mode.values();
        String[] labels=new String[modes.length];
        for(int i=0;i<modes.length;i++)labels[i]=modes[i].label;
        int[] selected={current.ordinal()};
        new AlertDialog.Builder(a).setTitle(key.substring("website:".length()))
                .setSingleChoiceItems(labels,current.ordinal(),(dialog,index)->selected[0]=index)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Save",(dialog,which)->{
                    SiteRoutePolicy.Mode choice=modes[selected[0]];
                    if(choice==SiteRoutePolicy.Mode.DEFAULT)store.edit().remove(key).apply();
                    else if(store.contains(key)||store.getAll().size()<LIMIT)store.edit().putString(key,choice.name()).apply();
                    else{
                        new AlertDialog.Builder(a).setMessage("Remove a site exception before adding another.")
                                .setPositiveButton("Done",null).show();
                        return;
                    }
                    render(a,page,colors);
                }).show();
    }
}
