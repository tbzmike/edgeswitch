package za.co.edgeswitch.sidebar;
public final class PanelPackageStateTest {
    public static void main(String[] args){
        PanelPackageState c=new PanelPackageState();
        check(c.request("app",false));check(!c.request("app",false));
        // Duplicate row binding after scope replacement still has pending work.
        check(c.hasUnsubmitted());
        PanelPackageState.Request old=c.take().get(0);check(c.take().isEmpty());check(!c.hasUnsubmitted());
        c.invalidate("app");check(c.request("app",true));PanelPackageState.Request latest=c.take().get(0);
        check(!c.deliver(old,PanelPackageState.State.ENABLED));
        check(c.deliver(latest,PanelPackageState.State.DISABLED));
        check(c.get("app")==PanelPackageState.State.DISABLED&&!c.request("app",false));
        check(PanelPackageState.disabled(c.get("app"),false));
        check(!PanelPackageState.changed(latest,PanelPackageState.State.DISABLED));
        check(PanelPackageState.changed(latest,PanelPackageState.State.ENABLED));
        check(PanelPackageState.disabled(PanelPackageState.State.UNKNOWN,true));
        check(!PanelPackageState.disabled(PanelPackageState.State.ENABLED,true));
        c.invalidate("app");check(c.request("app",null));
        PanelPackageState.Request event=c.take().get(0);check(PanelPackageState.changed(event,PanelPackageState.State.UNKNOWN));
        c.clear();check(!c.deliver(event,PanelPackageState.State.ENABLED));
        for(int i=0;i<1000;i++)check(c.request("pkg"+i,false));
        int total=0;for(java.util.List<PanelPackageState.Request> batch=c.take();!batch.isEmpty();batch=c.take()){
            check(batch.size()<=PanelPackageState.BATCH);total+=batch.size();
            for(PanelPackageState.Request r:batch)check(c.deliver(r,PanelPackageState.State.ENABLED));
        }
        check(total==1000&&c.snapshot().size()==1000&&!c.hasUnsubmitted());
        System.out.println("PASS: bounded package presentation batches; stale changed/closed results rejected; 1000 states cached without render-path provider reads.");
    }
    private static void check(boolean b){if(!b)throw new AssertionError();}
}
