package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.database.DataSetObserver;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Bounded viewport recycler. The existing Simple row adapter remains the single source of truth.
 * Only viewport cards plus a two-card overscan are attached; never inflate the whole catalog. */
final class HorizontalSimpleStrip extends HorizontalScrollView {
    interface Host { String key(int position); void click(int position); boolean hold(int position); }
    private final FrameLayout track;
    private final int gap,minCard,maxCard;
    private final Map<Integer,Cell> mounted=new HashMap<>();
    private final Map<Integer,ArrayDeque<Cell>> pool=new HashMap<>();
    private final Map<Object,Runnable> deferred=new LinkedHashMap<>();
    private BaseAdapter adapter;
    private Host host;
    private int cardWidth,stride=1,lastWidth,pendingIndex=-1,restoreOffset;
    private boolean touching,refreshQueued,layoutChanging;
    private long lastMotion;
    private String anchorKey;
    private int anchorIndex;
    private final Runnable settle=()->{
        if(touching||SystemClock.uptimeMillis()-lastMotion<140){postDelayed(this.settleRunnable(),150);return;}
        Runnable[] work=deferred.values().toArray(new Runnable[0]);deferred.clear();
        for(Runnable task:work)task.run();
    };
    private Runnable settleRunnable(){return settle;}
    private final DataSetObserver changed=new DataSetObserver(){
        @Override public void onChanged(){captureAnchor();rebind();}
        @Override public void onInvalidated(){reset(null,null,false);}
    };
    private static final class Cell {
        final ScrollView holder;final int type;View row;String key;
        Cell(Context c,int type){
            this.type=type;holder=new ScrollView(c);holder.setFillViewport(true);
            holder.setVerticalScrollBarEnabled(false);holder.setClipChildren(true);
        }
    }
    HorizontalSimpleStrip(Context c){
        super(c);
        gap=Ui.dp(c,8);minCard=Ui.dp(c,134);maxCard=Ui.dp(c,190);
        setLayoutDirection(View.LAYOUT_DIRECTION_LTR);setHorizontalScrollBarEnabled(true);setFillViewport(false);setClipToPadding(true);
        setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        setContentDescription("Horizontal app cards, swipe left or right");
        track=new FrameLayout(c);
        addView(track,new LayoutParams(1,ViewGroup.LayoutParams.MATCH_PARENT));
    }
    void reset(BaseAdapter next,Host source,boolean retain){
        if(adapter==next&&source==host)return;
        if(adapter!=null)adapter.unregisterDataSetObserver(changed);
        discard();
        if(retain)captureAnchor();else{anchorKey=null;anchorIndex=0;restoreOffset=0;}
        recycleAll();pool.clear();
        adapter=next;host=source;
        if(adapter!=null)adapter.registerDataSetObserver(changed);
        rebind();
        if(!retain)scrollTo(0,0);
    }
    private int count(){return adapter==null?0:adapter.getCount();}
    private void captureAnchor(){
        if(adapter==null||stride<=0)return;
        anchorIndex=Math.min(Math.max(0,count()-1),Math.max(0,getScrollX())/stride);
        Cell cell=mounted.get(anchorIndex);
        if(cell!=null)anchorKey=cell.key;
        else if(host!=null&&anchorIndex<count())anchorKey=host.key(anchorIndex);
        restoreOffset=Math.max(0,getScrollX())%Math.max(1,stride);
    }
    private void rebind(){
        if(getWidth()<=0){requestLayout();return;}
        recycleAll();
        updateTrack();
        int index=Math.min(anchorIndex,Math.max(0,count()-1));
        if(anchorKey!=null&&host!=null)for(int i=0;i<count();i++)if(anchorKey.equals(host.key(i))){index=i;break;}
        pendingIndex=index;layoutChanging=true;requestLayout();post(this::refreshVisible);
    }
    private void updateTrack(){
        int viewport=Math.max(1,getWidth());
        cardWidth=HorizontalSimplePolicy.cardWidth(viewport,minCard,maxCard);
        stride=cardWidth+gap;
        int width=HorizontalSimplePolicy.trackWidth(count(),stride,gap,viewport);
        if(track.getMinimumWidth()!=width)track.setMinimumWidth(width);
        ViewGroup.LayoutParams lp=track.getLayoutParams();
        if(lp.width!=width){lp.width=width;track.setLayoutParams(lp);}
    }
    int firstPosition(){return Math.min(Math.max(0,count()-1),getScrollX()/Math.max(1,stride));}
    void toStart(){anchorKey=null;anchorIndex=0;restoreOffset=0;pendingIndex=0;scrollTo(0,0);scheduleRefresh();}
    void scrollToIndex(int index){pendingIndex=Math.max(0,index);restoreOffset=0;requestLayout();}
    private void recycleAll(){
        for(Cell cell:mounted.values())recycle(cell);
        mounted.clear();track.removeAllViews();
    }
    private void recycle(Cell cell){
        track.removeView(cell.holder);
        ArrayDeque<Cell> queue=pool.computeIfAbsent(cell.type,k->new ArrayDeque<>());
        if(queue.size()<8)queue.add(cell);
    }
    private void scheduleRefresh(){
        if(!refreshQueued){refreshQueued=true;postOnAnimation(this::refreshVisible);}
    }
    private void refreshVisible(){
        refreshQueued=false;
        if(adapter==null||host==null||getWidth()==0||getVisibility()!=View.VISIBLE)return;
        int n=count();
        int from=HorizontalSimplePolicy.first(n,getScrollX(),stride);
        int to=HorizontalSimplePolicy.end(n,getScrollX(),getWidth(),stride);
        java.util.Iterator<Map.Entry<Integer,Cell>> it=mounted.entrySet().iterator();
        while(it.hasNext()){
            Map.Entry<Integer,Cell> e=it.next();
            if(e.getKey()<from||e.getKey()>=to){recycle(e.getValue());it.remove();}
        }
        for(int at=from;at<to;at++){
            if(mounted.containsKey(at))continue;
            int type=adapter.getItemViewType(at);
            ArrayDeque<Cell> spare=pool.get(type);
            Cell cell=spare==null||spare.isEmpty()?new Cell(getContext(),type):spare.pop();
            View row=adapter.getView(at,cell.row,track);
            if(row!=cell.row){cell.holder.removeAllViews();cell.row=row;cell.holder.addView(row,new ScrollView.LayoutParams(-1,-2));}
            else if(row.getParent()==null)cell.holder.addView(row,new ScrollView.LayoutParams(-1,-2));
            int position=at;cell.key=host.key(at);
            row.setClickable(true);row.setFocusable(true);
            row.setOnClickListener(v->{if(host!=null&&position<count()&&cell.key.equals(host.key(position)))host.click(position);});
            row.setOnLongClickListener(v->host!=null&&position<count()&&cell.key.equals(host.key(position))&&host.hold(position));
            cell.holder.scrollTo(0,0);
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(cardWidth,-1);
            lp.leftMargin=at*stride;
            track.addView(cell.holder,lp);mounted.put(at,cell);
        }
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        if(w>0&&w!=lastWidth){captureAnchor();lastWidth=w;rebind();}
        else scheduleRefresh();
    }
    @Override protected void onLayout(boolean c,int l,int t,int r,int b){
        super.onLayout(c,l,t,r,b);
        if(pendingIndex>=0){int selected=Math.min(pendingIndex,Math.max(0,count()-1));pendingIndex=-1;
            scrollTo(selected*stride+restoreOffset,0);}
        layoutChanging=false;scheduleRefresh();
    }
    @Override protected void onScrollChanged(int x,int y,int ox,int oy){
        super.onScrollChanged(x,y,ox,oy);
        if(!layoutChanging){lastMotion=SystemClock.uptimeMillis();removeCallbacks(settle);postDelayed(settle,150);}
        scheduleRefresh();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){touching=true;removeCallbacks(settle);}
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){touching=false;lastMotion=SystemClock.uptimeMillis();postDelayed(settle,150);}
        return super.dispatchTouchEvent(event);
    }
    void whenSettled(Object key,Runnable action){
        if(!touching&&SystemClock.uptimeMillis()-lastMotion>=140){action.run();return;}
        deferred.put(key,action);removeCallbacks(settle);postDelayed(settle,150);
    }
    void discard(){deferred.clear();removeCallbacks(settle);}
    @Override protected void onDetachedFromWindow(){
        discard();if(adapter!=null)adapter.unregisterDataSetObserver(changed);adapter=null;host=null;
        recycleAll();pool.clear();super.onDetachedFromWindow();
    }
}
