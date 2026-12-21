package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

final class HandleSettings {
    private static final String PREFIX="sidebar_handle_";
    private static final String X=PREFIX+"x", Y=PREFIX+"y", LENGTH=PREFIX+"length", THICKNESS=PREFIX+"thickness",
            STYLE=PREFIX+"style", ORIENTATION=PREFIX+"horizontal", OPEN=PREFIX+"open", LOCK=PREFIX+"lock",
            SNAP=PREFIX+"snap", HAPTIC=PREFIX+"haptic", COLOR=PREFIX+"color", OPACITY=PREFIX+"opacity";
    static final String RUNNING=PREFIX+"running_on_swipe_down";
    static final String RUNNING_LABEL="Swipe down for running apps";
    static final int TAP_ONLY=0, TAP_OR_SWIPE=1, SWIPE_ONLY=2;
    final boolean placed,horizontal,locked,snap,haptic,legacyLeft,runningOnSwipeDown;
    final int x,y,length,thickness,style,swipe,color,opacity,upActions;

    HandleSettings(SharedPreferences p) {
        placed=p.contains(X);
        legacyLeft=p.getBoolean("left",false);
        x=HandlePosition.bound(p.getInt(X,legacyLeft?0:1000),0,1000);
        y=HandlePosition.bound(p.getInt(Y,HandlePosition.legacyY(p.getInt("handle_y",0))),0,1000);
        length=HandlePosition.bound(p.getInt(LENGTH,52),20,110);
        thickness=HandlePosition.bound(p.getInt(THICKNESS,7),3,22);
        style=HandlePosition.bound(p.getInt(STYLE,0),0,3);
        swipe=HandlePosition.bound(p.getInt(OPEN,TAP_ONLY),TAP_ONLY,SWIPE_ONLY);
        color=p.getInt(COLOR,0);
        opacity=HandlePosition.bound(p.getInt(OPACITY,100),0,100);
        horizontal=p.getBoolean(ORIENTATION,false);
        snap=p.getBoolean(SNAP,false);
        locked=p.getBoolean(LOCK,false);
        haptic=p.getBoolean(HAPTIC,true);
        runningOnSwipeDown=p.getBoolean(RUNNING,false);
        upActions=HandleActionsPolicy.safe(p.getInt(HandleActionsPolicy.PREF,0));
    }
    static boolean isHandleKey(String key) {
        return key!=null&&(key.startsWith(PREFIX)||key.equals("left")||key.equals("handle_y"));
    }
    boolean left() {return placed?x<500:legacyLeft;}
    int leftRightPosition() {return snap?(left()?0:1000):x;}
    void savePosition(SharedPreferences p,int x,int y) {p.edit().putInt(X,x).putInt(Y,y).apply();}

    static final class Mark extends View {
        private final HandleSettings options;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int accent;
        private int position,available;
        private boolean adjustable;
        void placeHorizontally(int position,int available,boolean adjustable) {
            if(this.position==position&&this.available==available&&this.adjustable==adjustable)return;
            this.position=position;this.available=available;this.adjustable=adjustable;
            invalidate();
        }
        Mark(Context c,HandleSettings options) {
            super(c);
            this.options=options;
            accent=options.color!=0?options.color:new Ui.Palette(c).accent;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float longSide=Math.min(Ui.dp(getContext(),options.length),options.horizontal?getWidth():getHeight());
            float shortSide=Math.min(Ui.dp(getContext(),options.thickness),options.horizontal?getHeight():getWidth());
            float cx=getWidth()/2f,cy=getHeight()/2f;
            float rw=options.horizontal?longSide:shortSide,rh=options.horizontal?shortSide:longSide;
            // The dot's painted width is its diameter, even when its touch target is wider.
            float paintedWidth=options.style==2?Math.min(rw,rh):rw;
            if(options.style==3) {
                float step=Math.min(longSide/3f,shortSide*2f);
                paintedWidth=(options.horizontal?2*step:0)+2*Math.min(shortSide/2f,step/2.5f);
            }
            if(adjustable)cx=HandlePosition.markCenter(position,available,getWidth(),paintedWidth);
            paint.setColor(accent);
            paint.setAlpha(HandlePosition.markAlpha(Color.alpha(accent),options.opacity));
            if(options.style==2) {
                canvas.drawCircle(cx,cy,Math.min(rw,rh)/2f,paint);
                return;
            }
            if(options.style==3) {
                float step=Math.min(longSide/3f,shortSide*2f);
                for(int n=-1;n<=1;n++) canvas.drawCircle(cx+(options.horizontal?step*n:0),
                        cy+(options.horizontal?0:step*n),Math.min(shortSide/2f,step/2.5f),paint);
                return;
            }
            float corner=options.style==0?shortSide/2f:Math.min(shortSide/4f,Ui.dp(getContext(),3));
            canvas.drawRoundRect(cx-rw/2,cy-rh/2,cx+rw/2,cy+rh/2,corner,corner,paint);
        }
    }

    static void show(Activity activity) { show(activity,null); }
    static void show(Activity activity,String target) {
        SharedPreferences prefs=Ui.prefs(activity);
        HandleSettings current=new HandleSettings(prefs);
        Ui.Palette colors=new Ui.Palette(activity);
        ScrollView scroll=new ScrollView(activity);
        LinearLayout column=new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(activity,20);
        column.setPadding(pad,Ui.dp(activity,8),pad,pad);
        scroll.addView(column);
        Ui.place(activity,column,Ui.label(activity,
                "Hold and drag the handle, or set its position here. Set Left/right to either end to put it flush against that edge.",
                14,colors.sub),0);
        Spinner position=choice(activity,column,colors,"Position",0,
                "Keep current position","Bottom left","Bottom centre","Bottom right","Top left","Top centre",
                "Top right","Middle left","Screen centre","Middle right");
        Switch snap=check(activity,null,"Snap to left or right edge",current.snap);
        SeekBar xPosition=positionSlider(activity,column,colors,"Left/right position",current.leftRightPosition(),
                ()->snap.setChecked(false));
        SeekBar yPosition=positionSlider(activity,column,colors,"Up/down position",current.y,()->{});
        Spinner orientation=choice(activity,column,colors,"Orientation",current.horizontal?1:0,
                "Vertical","Horizontal");
        Spinner shape=choice(activity,column,colors,"Style",current.style,"Pill","Rounded bar","Dot","Grip dots");
        SeekBar length=slider(activity,column,colors,"Handle height / length",20,110,current.length," dp");
        SeekBar thickness=slider(activity,column,colors,"Thickness",3,22,current.thickness," dp");
        SeekBar opacity=slider(activity,column,colors,"Handle opacity",0,100,current.opacity,"%");
        Ui.place(activity,column,Ui.label(activity,"0% hides the mark. The handle still responds to touch.",13,colors.sub),0);
        Ui.place(activity,column,Ui.label(activity,"Colour (blank uses your phone’s accent)",14,colors.text),12);
        EditText color=new EditText(activity);
        color.setSingleLine(true);
        color.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        color.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        color.setHint("#RRGGBB");
        color.setContentDescription("Handle colour");
        if(current.color!=0)color.setText(String.format(java.util.Locale.ROOT,"#%06X",current.color&0xffffff));
        Ui.place(activity,column,color,0);
        Spinner behavior=choice(activity,column,colors,"Open with",current.swipe,"Tap","Tap or swipe","Swipe only");
        Switch running=check(activity,column,RUNNING_LABEL,current.runningOnSwipeDown);
        Ui.place(activity,column,Ui.label(activity,"Shows app icons beside the handle. Requires Live Recents.",13,colors.sub),0);
        TextView up=Ui.action(activity,HandleActionsActivity.LABEL,false,colors);
        up.setOnClickListener(v->HandleActionsActivity.configure(activity));
        Ui.place(activity,column,up,4);
        Ui.place(activity,column,Ui.label(activity,"Choose one action to open directly or several to see a menu.",13,colors.sub),0);
        TextView hiddenApps=Ui.action(activity,HandleHiddenApps.LABEL,false,colors);
        hiddenApps.setOnClickListener(v->HandleHiddenApps.show(activity));
        Ui.place(activity,column,hiddenApps,4);
        Ui.place(activity,column,snap,4);
        // Sliders override the preset after the user has fine-tuned it; an explicit snap can still be selected.
        position.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> parent){}
            public void onItemSelected(android.widget.AdapterView<?> parent,View view,int preset,long id) {
                if(preset==0)return;
                xPosition.setProgress((preset-1)%3*500);
                yPosition.setProgress(preset<=3?1000:preset<=6?0:500);
                snap.setChecked(false);
            }
        });
        Switch locked=check(activity,column,"Lock handle position",current.locked);
        Switch haptic=check(activity,column,"Vibrate when ready to drag",current.haptic);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Sidebar handle").setView(scroll)
                .setNegativeButton("Cancel",null).setNeutralButton("Reset",(d,w)->{
                    SharedPreferences.Editor editor=prefs.edit();
                    for(String key:new String[]{X,Y,LENGTH,THICKNESS,STYLE,ORIENTATION,OPEN,LOCK,SNAP,HAPTIC,COLOR,OPACITY,
                            RUNNING,HandleActionsPolicy.PREF,"left","handle_y"})editor.remove(key);
                    editor.apply();
                }).setPositiveButton("Save",null).create();
        dialog.show();
        SettingsFinder.reveal(scroll,target);
        if(dialog.getWindow()!=null)dialog.getWindow().setSoftInputMode(
                android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String hex=color.getText().toString().trim();
            if(!hex.isEmpty()&&!hex.matches("#?[0-9a-fA-F]{6}")) {
                color.setError("Enter a colour like #62B7FF, or leave it blank.");
                return;
            }
            int picked=hex.isEmpty()?0:Color.parseColor(hex.startsWith("#")?hex:"#"+hex);
            int x=xPosition.getProgress(),y=yPosition.getProgress();
            boolean preset=position.getSelectedItemPosition()>0;
            boolean movedX=x!=current.leftRightPosition();
            SharedPreferences.Editor editor=prefs.edit().putBoolean(ORIENTATION,orientation.getSelectedItemPosition()==1)
                    .putInt(STYLE,shape.getSelectedItemPosition()).putInt(LENGTH,20+length.getProgress())
                    .putInt(THICKNESS,3+thickness.getProgress()).putInt(COLOR,picked).putInt(OPACITY,opacity.getProgress())
                    .putInt(OPEN,behavior.getSelectedItemPosition()).putBoolean(RUNNING,running.isChecked())
                    .putBoolean(SNAP,snap.isChecked())
                    .putBoolean(LOCK,locked.isChecked()).putBoolean(HAPTIC,haptic.isChecked());
            // A height-only or vertical-only change must not shift the previous horizontal position.
            if(movedX||preset||snap.isChecked()!=current.snap)editor.putInt(X,x);
            if(y!=current.y||preset)editor.putInt(Y,y);
            editor.apply();dialog.dismiss();
        });
    }

    private static Spinner choice(Activity a,LinearLayout column,Ui.Palette c,String label,int selected,String... choices) {
        Ui.place(a,column,Ui.label(a,label,14,c.text),12);
        Spinner spinner=new Spinner(a);
        spinner.setContentDescription(label);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,choices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);spinner.setSelection(selected);
        spinner.setMinimumHeight(Ui.dp(a,40));
        Ui.place(a,column,spinner,0);
        return spinner;
    }

    private static SeekBar slider(Activity a,LinearLayout column,Ui.Palette c,String label,int min,int max,int value,String unit) {
        TextView title=Ui.label(a,label+": "+value+unit,14,c.text);
        Ui.place(a,column,title,12);
        SeekBar slider=new SeekBar(a);
        slider.setContentDescription(label);
        slider.setMax(max-min);slider.setProgress(value-min);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int progress,boolean user){title.setText(label+": "+(progress+min)+unit);}
        });
        Ui.place(a,column,slider,0);
        return slider;
    }

    private static SeekBar positionSlider(Activity a,LinearLayout column,Ui.Palette c,String label,int value,Runnable onUserChange) {
        TextView title=Ui.label(a,positionLabel(label,value),14,c.text);
        Ui.place(a,column,title,12);
        SeekBar bar=new SeekBar(a);
        bar.setContentDescription(label);
        bar.setMax(1000);bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int progress,boolean user){
                title.setText(positionLabel(label,progress));
                if(user)onUserChange.run();
            }
        });
        Ui.place(a,column,bar,0);
        return bar;
    }

    private static String positionLabel(String label,int value) {
        return label+": "+(value/10)+(value%10==0?"":"."+value%10)+"%";
    }

    private static Switch check(Activity a,LinearLayout column,String label,boolean checked) {
        Switch result=new Switch(a);
        result.setText(label);result.setChecked(checked);result.setMinHeight(Ui.dp(a,44));
        if(column!=null)Ui.place(a,column,result,4);
        return result;
    }
}
