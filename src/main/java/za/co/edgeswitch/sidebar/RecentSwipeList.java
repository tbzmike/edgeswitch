package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.ListView;

/** A horizontal gesture only. Taps, long presses, and vertical scrolling remain ListView's. */
final class RecentSwipeList extends ListView {
    interface Dismiss {
        String candidate(int position);
        void close(String key);
    }
    private final Dismiss listener;
    private final float slop,minimum;
    private String key;
    private View row;
    private float x,y;
    private boolean horizontal,vertical;
    RecentSwipeList(Context context,Dismiss listener){
        super(context);this.listener=listener;
        slop=ViewConfiguration.get(context).getScaledTouchSlop();
        minimum=Ui.dp(context,68);
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                reset();
                x=e.getX();y=e.getY();
                int pos=pointToPosition((int)x,(int)y);
                if(pos!=INVALID_POSITION){
                    key=listener.candidate(pos);
                    if(key!=null)row=getChildAt(pos-getFirstVisiblePosition());
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if(activate(e))return true;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                reset();
                break;
        }
        return super.onInterceptTouchEvent(e);
    }
    private boolean activate(MotionEvent e){
        if(key==null||row==null||vertical||e.getPointerCount()!=1)return false;
        if(horizontal)return true;
        int axis=RecentDismissPolicy.axis(e.getX()-x,e.getY()-y,slop);
        if(axis==RecentDismissPolicy.VERTICAL){vertical=true;return false;}
        if(axis!=RecentDismissPolicy.HORIZONTAL)return false;
        horizontal=true;
        MotionEvent cancel=MotionEvent.obtain(e);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        super.onTouchEvent(cancel);
        cancel.recycle();
        return true;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_MOVE&&activate(e)){
            row.setTranslationX(Math.max(-getWidth()/2f,Math.min(getWidth()/2f,e.getX()-x)));
            return true;
        }
        if(horizontal&&(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN)){
            String selected=key;
            boolean remove=action==MotionEvent.ACTION_UP&&e.getPointerCount()==1
                    &&RecentDismissPolicy.completed(e.getX()-x,e.getY()-y,Math.max(minimum,getWidth()*.17f));
            reset();
            if(remove)listener.close(selected);
            return true;
        }
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN)reset();
        return super.onTouchEvent(e);
    }
    private void reset(){
        if(row!=null)row.setTranslationX(0);
        row=null;key=null;horizontal=false;vertical=false;
    }
    @Override protected void onDetachedFromWindow(){reset();super.onDetachedFromWindow();}
}
