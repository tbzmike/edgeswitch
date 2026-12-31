package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.ListView;

/** Horizontal card dismissal or a blank-body tab swipe. Taps, long presses and vertical scrolling remain ListView's. */
final class RecentSwipeList extends ListView {
    interface Dismiss {
        String candidate(int position);
        void close(String key);
        int blankTab();
        void switchTab(int origin,boolean next);
    }
    private final Dismiss listener;
    private final float slop,minimum;
    private String key;
    private int blankTab=PanelTabSwipePolicy.NONE;
    private View row;
    private float x,y;
    private boolean cardHit,horizontal,vertical,touching,scrolling;
    // ListView may retain only an anchor child after a variable-height refresh
    // during fling. Repair only a genuinely underfilled laid-out viewport.
    // No polling, no adapter replacement, and never interrupt an active finger.
    private String repairedFrame;
    private boolean repairPending,repairingViewport;
    private String incompleteFrame(){
        if(!isAttachedToWindow()||!isShown()||getHeight()<=getPaddingTop()+getPaddingBottom()
                ||getCount()==0||isLayoutRequested())return null;
        int first=getFirstVisiblePosition(),last=getLastVisiblePosition(),n=getChildCount();
        int top=getPaddingTop(),bottom=getHeight()-getPaddingBottom();
        int gap=getDividerHeight()+Ui.dp(getContext(),4);
        View a=getChildAt(0),b=getChildAt(n-1);
        for(int i=0;i<n;i++)if(!getChildAt(i).isAttachedToWindow())
            return "detached:"+first+":"+last+":"+i+":"+getCount();
        if(a==null||b==null)return "empty:"+getCount()+":"+bottom;
        boolean missingAbove=(first>0||last<getCount()-1)&&a.getTop()>top+gap;
        boolean missingBelow=last<getCount()-1&&b.getBottom()<bottom-gap;
        if(!missingAbove&&!missingBelow)return null;
        return first+":"+last+":"+a.getTop()+":"+b.getBottom()+":"+bottom+":"+getCount();
    }
    private final Runnable repairViewport=()->{
        repairPending=false;
        if(touching)return;
        String frame=incompleteFrame();
        if(frame==null){repairedFrame=null;return;}
        if(frame.equals(repairedFrame))return;
        repairedFrame=frame;
        int position=Math.max(0,Math.min(getFirstVisiblePosition(),getCount()-1));
        View anchor=getChildAt(0);
        int offset=anchor==null?0:Math.max(1-anchor.getHeight(),
                Math.min(0,anchor.getTop()-getPaddingTop()));
        // A child without an attach-info cannot paint even if its local
        // bounds appear valid. Rebuild the recycler with the same adapter
        // only in that exceptional state, preserving the visible anchor.
        repairingViewport=true;
        try{
            if(scrolling)smoothScrollBy(0,0);
            if(frame.startsWith("detached:")||frame.startsWith("empty:")){
                android.widget.ListAdapter adapter=getAdapter();
                if(adapter!=null)setAdapter(adapter);
            }
            setSelectionFromTop(position,offset);
            android.util.Log.w("EdgeSwitch","Recovered incomplete card viewport: "+frame);
        }finally{repairingViewport=false;}
    };
    private void checkViewport(){
        if(touching||repairPending||repairingViewport)return;
        String frame=incompleteFrame();
        if(frame==null){if(!isLayoutRequested())repairedFrame=null;return;}
        if(frame.equals(repairedFrame))return;
        repairPending=true;
        postOnAnimation(repairViewport);
    }
    private final Runnable checkAfterLayout=this::checkViewport;
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        super.onLayout(changed,left,top,right,bottom);
        removeCallbacks(checkAfterLayout);postOnAnimation(checkAfterLayout);
    }
    private final java.util.LinkedHashMap<Object,Runnable> deferred=new java.util.LinkedHashMap<>();
    private final Runnable drain=()->{
        if(touching||scrolling||!isAttachedToWindow())return;
        if(isShown()&&isLayoutRequested()){scheduleDrain();return;}
        // Apply one queued change per completed layout. Adapter notifications
        // can request a fresh layout; coalesce the rest until it finishes.
        java.util.Iterator<java.util.Map.Entry<Object,Runnable>> changes=deferred.entrySet().iterator();
        if(changes.hasNext()){
            Runnable change=changes.next().getValue();
            changes.remove();
            change.run();
        }
        scheduleDrain();
    };
    RecentSwipeList(Context context,Dismiss listener){
        super(context);this.listener=listener;
        slop=ViewConfiguration.get(context).getScaledTouchSlop();
        minimum=Ui.dp(context,68);
        // Variable-height cards must never retain a cached drawing or an old
        // swipe transform when recycled, especially on translucent overlays.
        setScrollingCacheEnabled(false);
        setAnimationCacheEnabled(false);
        setCacheColorHint(android.graphics.Color.TRANSPARENT);
        setRecyclerListener(view->{view.setTranslationX(0);view.setTranslationY(0);});
        setOnScrollListener(new OnScrollListener(){
            @Override public void onScrollStateChanged(android.widget.AbsListView list,int state){
                scrolling=state!=SCROLL_STATE_IDLE;
                if(!scrolling){scheduleDrain();checkViewport();}
            }
            @Override public void onScroll(android.widget.AbsListView list,int first,int visible,int total){checkViewport();}
        });
    }
    private void scheduleDrain(){
        removeCallbacks(drain);
        if(!touching&&!scrolling&&!deferred.isEmpty())postOnAnimation(drain);
    }
    void whenSettled(Object key,Runnable change){
        deferred.remove(key);
        if(touching||scrolling||isAttachedToWindow()&&isShown()&&isLayoutRequested()||!deferred.isEmpty()){
            deferred.put(key,change);scheduleDrain();
        }else change.run();
    }
    boolean interacting(){return touching||scrolling;}
    void discardDeferred(){deferred.clear();removeCallbacks(drain);}
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            touching=true;
            begin(event);
        }
        boolean handled=super.dispatchTouchEvent(event);
        // A completely empty ListView may not consume DOWN itself. Preserve
        // only an eligible blank-origin stream so later MOVE/UP can be routed.
        if(action==MotionEvent.ACTION_DOWN&&blankTab!=PanelTabSwipePolicy.NONE)handled=true;
        if(action==MotionEvent.ACTION_DOWN&&!handled){touching=false;reset();scheduleDrain();}
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
            touching=false;scheduleDrain();checkViewport();
        }
        return handled;
    }
    private int cardDirection=PanelEntrance.NONE;
    private float cardEntrance=1f;
    void cardEntrance(int direction,float progress){
        cardDirection=direction;cardEntrance=progress;invalidate();
    }
    @Override protected boolean drawChild(android.graphics.Canvas canvas,View child,long time){
        if(cardDirection==PanelEntrance.NONE||cardEntrance>=1f)return super.drawChild(canvas,child,time);
        int index=indexOfChild(child);
        if(index<0)return super.drawChild(canvas,child,time);
        float p=PanelEntrance.cardProgress(cardEntrance,index,getChildCount(),cardDirection);
        if(p<=0f)return true;
        if(p>=1f)return super.drawChild(canvas,child,time);
        int save=canvas.save();
        if(cardDirection==PanelEntrance.FADE){
            // Bound the alpha layer to this card; only active during entrance.
            int shadow=Ui.dp(getContext(),5);
            canvas.saveLayerAlpha(child.getLeft()-shadow,child.getTop()-shadow,
                    child.getRight()+shadow,child.getBottom()+shadow,
                    Math.round(255*PanelEntrance.fadeOpacity(p)));
        }else canvas.translate(PanelEntrance.offset(cardDirection,true,PanelEntrance.travel(getWidth()),p),
                PanelEntrance.offset(cardDirection,false,PanelEntrance.travel(getHeight()),p));
        boolean more=super.drawChild(canvas,child,time);
        canvas.restoreToCount(save);
        return more;
    }

    private void begin(MotionEvent e){
        reset();
        x=e.getX();y=e.getY();
        int pos=pointToPosition((int)x,(int)y);
        if(pos!=INVALID_POSITION){
            // ALL card hits belong to the card/list path, including cards
            // which cannot be closed. A swipe on those may never change tabs.
            cardHit=true;
            key=listener.candidate(pos);
            if(key!=null){
                row=getChildAt(pos-getFirstVisiblePosition());
                if(row==null)key=null;
            }
        }else if(x>=0&&x<getWidth()&&y>=0&&y<getHeight()&&e.getPointerCount()==1){
            blankTab=listener.blankTab();
        }
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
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
        // Native ListView may convert a large horizontal drag on an
        // ineligible card into a tap. Consume that deliberate gesture as a
        // no-op, never as a tab change or app launch.
        if((!cardHit&&blankTab==PanelTabSwipePolicy.NONE)||vertical||e.getPointerCount()!=1)return false;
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
            if(row!=null)row.setTranslationX(Math.max(-getWidth()/2f,Math.min(getWidth()/2f,e.getX()-x)));
            return true;
        }
        if(horizontal&&(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN)){
            String selected=key;
            int origin=blankTab;
            float dx=e.getX()-x;
            boolean completed=action==MotionEvent.ACTION_UP&&e.getPointerCount()==1
                    &&RecentDismissPolicy.completed(dx,e.getY()-y,Math.max(minimum,getWidth()*.17f));
            reset();
            if(completed){
                if(origin!=PanelTabSwipePolicy.NONE)listener.switchTab(origin,dx<0);
                else if(selected!=null)listener.close(selected);
            }
            return true;
        }
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN)reset();
        return super.onTouchEvent(e);
    }
    private void reset(){
        if(row!=null)row.setTranslationX(0);
        row=null;key=null;cardHit=false;blankTab=PanelTabSwipePolicy.NONE;horizontal=false;vertical=false;
    }
    @Override protected void onDetachedFromWindow(){
        discardDeferred();removeCallbacks(repairViewport);removeCallbacks(checkAfterLayout);repairPending=false;repairedFrame=null;
        touching=false;scrolling=false;reset();
        cardDirection=PanelEntrance.NONE;cardEntrance=1f;super.onDetachedFromWindow();
    }
}
