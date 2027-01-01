package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

/** Three comfortable tabs at ordinary widths, with room for longer labels or larger text. */
final class SidebarTabStrip extends HorizontalScrollView {
    private final LinearLayout row;
    private final int space;
    private View pending, extraPrimary;
    private boolean horizontalSimple;

    SidebarTabStrip(Context context) {
        super(context);
        setId(R.id.sidebar_tab_strip);
        space=Ui.dp(context,Ui.appearance(context).floatingCards()?5:4);
        setFillViewport(false);
        setHorizontalScrollBarEnabled(true);
        row=new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        addView(row,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
    }

    void addTab(View tab) {
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
        if(row.getChildCount()>0) params.setMarginStart(space);
        row.addView(tab,params);
    }

    void setExtraPrimary(View tab){ extraPrimary=tab; }
    void setHorizontalSimple(boolean on){horizontalSimple=on;requestLayout();}

    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        int width=MeasureSpec.getMode(widthSpec)==MeasureSpec.UNSPECIFIED ? 0
                : MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight();
        int count=horizontalSimple?5:extraPrimary!=null&&extraPrimary.getVisibility()==View.VISIBLE?4:3;
        int slot=Math.max(Ui.dp(getContext(),48),(width-(count-1)*space)/count);
        for(int i=0;i<row.getChildCount();i++) {
            View tab=row.getChildAt(i);
            if(tab.getMinimumWidth()!=slot) tab.setMinimumWidth(slot);
        }
        super.onMeasure(widthSpec,heightSpec);
    }

    void showTab(View tab) {
        pending=tab;
        if(isLaidOut()&&!isLayoutRequested()) revealPending();
    }

    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom) {
        super.onLayout(changed,left,top,right,bottom);
        revealPending();
    }

    private void revealPending() {
        View target=pending;
        if(target==null)return;
        pending=null;
        Rect bounds=new Rect(0,0,target.getWidth(),target.getHeight());
        target.requestRectangleOnScreen(bounds,true);
    }
}
