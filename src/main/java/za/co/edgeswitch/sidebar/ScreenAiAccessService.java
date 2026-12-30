package za.co.edgeswitch.sidebar;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.graphics.Rect;
import android.os.Build;
import android.os.SystemClock;
import android.text.InputType;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Separate optional service. No event content, logging, global actions or polling.
 * Only a direct user request through ScreenAiController may call the one-shot methods.
 */
public final class ScreenAiAccessService extends AccessibilityService {
    private static volatile ScreenAiAccessService connected;
    static ScreenAiAccessService current(){return connected;}
    static void disableCurrent(){
        ScreenAiAccessService old=connected;
        if(old!=null){connected=null;old.disableSelf();}
    }
    @Override protected void onServiceConnected(){
        super.onServiceConnected();
        if(!ScreenAiPrefs.captureAllowed(this)){disableSelf();return;}
        AccessibilityServiceInfo info=getServiceInfo();
        if(info==null){disableSelf();return;}
        // No events, not even window-state text. On-demand metadata APIs still available
        // with the retrieve-interactive-windows flag.
        info.eventTypes=0;
        info.flags=AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        setServiceInfo(info);
        // With no event subscription there is no safe invalidation stream. Keep
        // the platform node cache off while idle; refresh it only for a bounded read.
        setCacheEnabled(false);
        connected=this;
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent ignored){ /* Never inspect events. */ }
    @Override public void onInterrupt(){ScreenAiController.cancel();}
    @Override public void onDestroy(){
        if(connected==this){connected=null;ScreenAiController.cancel();}
        super.onDestroy();
    }

    static final class Target {
        final int windowId;
        final String pkg,label;
        final Rect bounds;
        Target(int id,String pkg,String label,Rect bounds){
            windowId=id;this.pkg=pkg;this.label=label;this.bounds=new Rect(bounds);
        }
        boolean same(Target other){return other!=null&&other.windowId==windowId&&pkg.equals(other.pkg)&&bounds.equals(other.bounds);}
    }

    private AccessibilityWindowInfo focused(List<AccessibilityWindowInfo> windows){
        AccessibilityWindowInfo selected=null;
        for(AccessibilityWindowInfo window:windows){
            if(!window.isFocused()||!window.isActive())continue;
            if(window.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION||selected!=null)return null;
            selected=window;
        }
        return selected;
    }
    private static void release(List<AccessibilityWindowInfo> windows){
        if(windows!=null)for(AccessibilityWindowInfo w:windows)try{w.recycle();}catch(RuntimeException ignored){}
    }
    private static void release(AccessibilityNodeInfo node){if(node!=null)try{node.recycle();}catch(RuntimeException ignored){}}
    private static boolean stopped(BooleanSupplier cancel,long deadline){
        return cancel.getAsBoolean()||Thread.currentThread().isInterrupted()||SystemClock.elapsedRealtime()>deadline;
    }
    private boolean allowed(){return Build.VERSION.SDK_INT>=34&&connected==this
            &&ScreenAiPrefs.captureAllowed(this)&&ScreenAiController.unlocked(this);}

    private volatile boolean waitingForFocus;
    boolean foregroundFocusMissing(){return waitingForFocus;}
    /** Window/package metadata only, no text getter before explicit, successful protection check. */
    Target foreground(){
        waitingForFocus=false;
        if(!allowed())return null;
        List<AccessibilityWindowInfo> windows=null;
        AccessibilityNodeInfo root=null;
        try{
            windows=getWindows();
            AccessibilityWindowInfo window=focused(windows);
            if(window==null){
                // Retry only while no active focused window exists at all during the
                // panel-dismiss transition, never for an IME, system or ambiguous window.
                if(windows!=null){
                    waitingForFocus=true;
                    for(AccessibilityWindowInfo candidate:windows)
                        if(candidate.isFocused()||candidate.isActive()){waitingForFocus=false;break;}
                }
                return null;
            }
            root=window.getRoot(0);
            if(root==null||root.getWindowId()!=window.getId()||root.getPackageName()==null)return null;
            String pkg=root.getPackageName().toString();
            String label=ScreenAiPrefs.permittedLabel(this,pkg);
            Rect bounds=new Rect();
            window.getBoundsInScreen(bounds);
            if(label==null||bounds.isEmpty())return null;
            return new Target(window.getId(),pkg,label,bounds);
        }catch(RuntimeException blocked){return null;}
        finally{release(root);release(windows);}
    }

    private static final class Branch {
        final AccessibilityNodeInfo node;final int depth;
        Branch(AccessibilityNodeInfo node,int depth){this.node=node;this.depth=depth;}
    }
    private static boolean credential(AccessibilityNodeInfo n){
        if(n.isPassword()||n.isAccessibilityDataSensitive())return true;
        int type=n.getInputType();
        int category=type&InputType.TYPE_MASK_CLASS,variation=type&InputType.TYPE_MASK_VARIATION;
        return category==InputType.TYPE_CLASS_TEXT&&(variation==InputType.TYPE_TEXT_VARIATION_PASSWORD
                ||variation==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                ||variation==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
                ||category==InputType.TYPE_CLASS_NUMBER&&variation==InputType.TYPE_NUMBER_VARIATION_PASSWORD;
    }

    private volatile String readFailure="";
    private String fail(String reason){
        readFailure=reason;
        android.util.Log.d("EdgeSwitchScreenAI","Capture ended: "+reason);
        return null;
    }
    boolean transientReadFailure(){
        String reason=readFailure;
        return "empty".equals(reason)||"missing-node".equals(reason)||"deadline".equals(reason)||"missing-root".equals(reason);
    }
    /** Read only a still-focused, identical app window, after successful screenshot secure check. */
    String read(Target target,BooleanSupplier cancel,long deadline){
        readFailure="";
        if(!allowed())return fail("not-authorized");
        if(stopped(cancel,deadline))return fail("deadline");
        List<AccessibilityWindowInfo> windows=null;
        ArrayDeque<Branch> queue=new ArrayDeque<>();
        List<AccessibilityNodeInfo> safeNodes=new ArrayList<>();
        try{
            // A fresh cache permits breadth-first prefetch for the current call only.
            // Disable it in finally so a WebView that initializes its virtual tree
            // after the first query cannot leave an empty stale node cached.
            setCacheEnabled(false);
            setCacheEnabled(true);
            windows=getWindows();
            AccessibilityWindowInfo window=focused(windows);
            if(window==null||window.getId()!=target.windowId)return fail("changed-window");
            Rect bounds=new Rect();window.getBoundsInScreen(bounds);
            if(!target.bounds.equals(bounds))return fail("changed-bounds");
            AccessibilityNodeInfo root=window.getRoot(AccessibilityNodeInfo.FLAG_PREFETCH_DESCENDANTS_BREADTH_FIRST);
            if(root==null)return fail("missing-root");
            queue.add(new Branch(root,0));
            int visited=0;
            // First pass classifies all reachable visible nodes without getting their
            // text. Fail closed on password/sensitive view, excessive size or timeout.
            while(!queue.isEmpty()){
                if(stopped(cancel,deadline))return fail("deadline");
                if(!allowed())return fail("not-authorized");
                if(visited++>=ScreenAiPrivacy.MAX_NODES)return fail("node-limit");
                Branch branch=queue.removeFirst();
                AccessibilityNodeInfo n=branch.node;
                boolean retained=false;
                try{
                    if(n.getWindowId()!=target.windowId||n.getPackageName()==null||!target.pkg.contentEquals(n.getPackageName()))
                        return fail("foreign-node"); // Never collect from embedded foreign/IME nodes.
                    if(n.isVisibleToUser()){
                        if(credential(n)||n.isEditable()&&n.isFocused())return fail("sensitive-field");
                        Rect nodeBounds=new Rect();n.getBoundsInScreen(nodeBounds);
                        if(!n.isEditable()&&Rect.intersects(bounds,nodeBounds)){safeNodes.add(n);retained=true;}
                    }
                    int count=n.getChildCount();
                    if(count>0&&branch.depth>=ScreenAiPrivacy.MAX_DEPTH||count+queue.size()+visited>ScreenAiPrivacy.MAX_NODES)return fail("node-limit");
                    for(int i=0;i<count;i++){
                        if(stopped(cancel,deadline))return fail("deadline");
                        AccessibilityNodeInfo child=n.getChild(i,AccessibilityNodeInfo.FLAG_PREFETCH_DESCENDANTS_BREADTH_FIRST);
                        if(child==null)return fail("missing-node"); // Hidden/inaccessible child: do not assume it is safe.
                        queue.addLast(new Branch(child,branch.depth+1));
                    }
                }finally{if(!retained)release(n);}
            }
            if(!target.same(foreground()))return fail("changed-window");
            if(stopped(cancel,deadline))return fail("deadline");
            // Second pass extracts bounded, genuinely visible, non-editable text.
            Set<String> seen=new LinkedHashSet<>();
            StringBuilder text=new StringBuilder();
            for(AccessibilityNodeInfo n:safeNodes){
                if(stopped(cancel,deadline))return fail("deadline");
                if(!allowed()||credential(n))return fail("sensitive-field");
                CharSequence raw=n.getText();
                if(raw==null||raw.length()==0)raw=n.getContentDescription();
                if(raw==null||raw.length()==0)continue;
                if(raw.length()>ScreenAiPrivacy.MAX_TEXT)return fail("text-limit");
                String line=ScreenAiPrivacy.clean(raw.toString());
                if(line.isEmpty()||!seen.add(line))continue;
                if(text.length()+line.length()+1>ScreenAiPrivacy.MAX_TEXT)return fail("text-limit");
                if(text.length()>0)text.append('\n');
                text.append(line);
            }
            if(!target.same(foreground()))return fail("changed-window");
            if(stopped(cancel,deadline))return fail("deadline");
            String result=text.toString();
            if(result.isEmpty())return fail("empty");
            if(ScreenAiPrivacy.sensitiveText(result))return fail("sensitive-text");
            return result;
        }catch(RuntimeException unavailable){return fail("node-api-unavailable");}
        finally{
            for(Branch branch:queue)release(branch.node);
            for(AccessibilityNodeInfo node:safeNodes)release(node);
            release(windows);
            try{setCacheEnabled(false);}catch(RuntimeException ignored){}
        }
    }
}
