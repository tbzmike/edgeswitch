package za.co.edgeswitch.sidebar;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.PersistableBundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Selected original address as inert text; no launch or network call. */
final class ChooserLinkPreview {
    private ChooserLinkPreview(){}
    static void add(Context c,LinearLayout parent,Ui.Palette colors,String raw){
        if(raw==null||raw.isEmpty()||raw.length()>8192)return;
        if(!SharedWebLinks.isExactSource(raw)&&RouteInput.mail(raw)==null)return;
        LinearLayout row=new LinearLayout(c);row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.shape(c,colors.container,12));
        row.setPadding(Ui.dp(c,8),Ui.dp(c,3),Ui.dp(c,4),Ui.dp(c,3));
        TextView address=Ui.label(c,raw,13,colors.onContainer);
        address.setTextDirection(View.TEXT_DIRECTION_LTR);
        address.setAutoLinkMask(0);address.setLinksClickable(false);address.setMovementMethod(null);
        address.setMaxLines(2);address.setEllipsize(TextUtils.TruncateAt.END);
        address.setTooltipText("Tap to expand or collapse this exact link");
        address.setOnClickListener(v->{
            boolean expand=address.getMaxLines()==2;
            address.setMaxLines(expand?Integer.MAX_VALUE:2);
            address.setEllipsize(expand?null:TextUtils.TruncateAt.END);
        });
        row.addView(address,new LinearLayout.LayoutParams(0,-2,1f));
        TextView copy=Ui.action(c,"Copy link",false,colors);
        copy.setContentDescription("Copy link");
        copy.setOnClickListener(v->{
            ClipboardManager clipboard=c.getSystemService(ClipboardManager.class);
            if(clipboard==null)return;
            ClipData clip=ClipData.newPlainText("Link",raw);
            PersistableBundle flags=new PersistableBundle();flags.putBoolean("android.content.extra.IS_SENSITIVE",true);
            clip.getDescription().setExtras(flags);clipboard.setPrimaryClip(clip);
            Toast.makeText(c,"Link copied",Toast.LENGTH_SHORT).show();
        });
        row.addView(copy,new LinearLayout.LayoutParams(-2,-2));
        Ui.place(c,parent,row,4);
    }
}
