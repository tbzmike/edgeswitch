package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A local, single-action notice. No delayed work; its owner disposes it with the view. */
final class UndoBanner extends LinearLayout {
    private final TextView message;
    private Runnable undo;

    UndoBanner(Context c,Ui.Palette palette) {
        super(c);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(Ui.dp(c,8),Ui.dp(c,2),Ui.dp(c,2),Ui.dp(c,2));
        setBackground(Ui.shape(c,palette.surface,12));
        message=Ui.label(c,"",13,palette.text);
        message.setSingleLine(true);
        message.setEllipsize(TextUtils.TruncateAt.END);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(message,new LayoutParams(0,-2,1));

        TextView restore=button(c,"Undo",palette);
        restore.setOnClickListener(v->{
            Runnable action=undo;
            dismiss();
            if(action!=null)action.run();
        });
        addView(restore,new LayoutParams(-2,PanelButtonSize.pixels(c,44)));
        TextView cancel=button(c,"×",palette);
        cancel.setContentDescription("Dismiss undo");
        cancel.setOnClickListener(v->dismiss());
        addView(cancel,new LayoutParams(PanelButtonSize.pixels(c,44),PanelButtonSize.pixels(c,44)));
        setVisibility(GONE);
    }

    private static TextView button(Context c,String label,Ui.Palette palette) {
        TextView button=PanelButtonSize.action(c,label,false,palette);
        button.setMinHeight(0);
        button.setPadding(Ui.dp(c,8),0,Ui.dp(c,8),0);
        button.setSingleLine(true);
        return button;
    }

    void offer(String label,Runnable action) {
        message.setText(label);
        undo=action;
        setVisibility(VISIBLE);
    }

    void copyTo(UndoBanner destination) {
        if(undo!=null)destination.offer(message.getText().toString(),undo);
    }

    void dismiss() {
        undo=null;
        setVisibility(GONE);
    }

    void setAvailable(boolean available) {
        setVisibility(available&&undo!=null?VISIBLE:GONE);
    }
}
