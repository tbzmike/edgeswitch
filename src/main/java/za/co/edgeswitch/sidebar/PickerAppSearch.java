package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.function.Consumer;

/** In-memory filter for an existing chooser. It never discovers or launches apps. */
final class PickerAppSearch {
    private final ArrayList<Item> items=new ArrayList<>();
    private final ArrayList<Group> groups=new ArrayList<>();
    private final TextView empty;
    private final String noCandidates;
    private final EditText editor;

    static final class Group {
        final View heading;
        boolean visible;
        Group(View heading){this.heading=heading;}
    }
    private static final class Item {
        final String key;
        final View row;
        final Group group;
        Item(String key,View row,Group group){this.key=key;this.row=row;this.group=group;}
    }

    PickerAppSearch(LinearLayout parent,Ui.Palette colors,String query,Consumer<String> onQuery,
                    String noCandidates) {
        this.noCandidates=noCandidates;
        Context c=parent.getContext();
        editor=new EditText(c);
        editor.setId(R.id.picker_app_search);
        editor.setSingleLine(true);
        editor.setTextColor(colors.text);
        editor.setHintTextColor(colors.sub);
        editor.setTextSize(15);
        editor.setMinHeight(Ui.dp(c,48));
        String title=c.getString(R.string.picker_search_apps);
        editor.setHint(title);
        editor.setContentDescription(title);
        editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT|
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        editor.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        editor.setText(query);
        editor.setOnEditorActionListener((v,id,event)->{
            if(id!=EditorInfo.IME_ACTION_DONE)return false;
            InputMethodManager ime=c.getSystemService(InputMethodManager.class);
            if(ime!=null)ime.hideSoftInputFromWindow(v.getWindowToken(),0);
            return true;
        });
        Ui.place(c,parent,editor,4);
        empty=Ui.label(c,noCandidates,15,colors.sub);
        empty.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Ui.place(c,parent,empty,4);
        editor.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                String q=s.toString();
                onQuery.accept(q);
                filter(q);
            }
            @Override public void afterTextChanged(Editable e){}
        });
    }

    EditText editor(){return editor;}

    Group group(View heading){
        Group group=new Group(heading);
        groups.add(group);
        return group;
    }

    void add(View row,String label,ComponentName component,Group group){
        String pkg=component==null?"":component.getPackageName();
        items.add(new Item(PickerAppFilter.key(label+" "+pkg),row,group));
    }

    void finish(){
        filter(editor.getText().toString());
    }

    private void filter(String q){
        String[] terms=PickerAppFilter.terms(q);
        boolean any=false;
        for(Group g:groups)g.visible=false;
        for(Item item:items){
            boolean show=PickerAppFilter.matches(item.key,terms);
            visibility(item.row,show);
            if(show){
                any=true;
                if(item.group!=null)item.group.visible=true;
            }
        }
        for(Group g:groups)visibility(g.heading,g.visible);
        visibility(editor,!items.isEmpty()||!q.isEmpty());
        if(!any)empty.setText(terms.length!=0?editor.getContext().getString(R.string.picker_no_app_matches):noCandidates);
        visibility(empty,!any&&!empty.getText().toString().isEmpty());
    }

    private static void visibility(View v,boolean show){
        int mode=show?View.VISIBLE:View.GONE;
        if(v.getVisibility()!=mode)v.setVisibility(mode);
    }
}
