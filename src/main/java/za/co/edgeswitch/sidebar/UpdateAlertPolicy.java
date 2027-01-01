package za.co.edgeswitch.sidebar;

/** Pure update-notification policy; actual metadata is vetted by ReleaseUpdater. */
final class UpdateAlertPolicy {
    static final long DAY=24L*60*60*1000, FLEX=6L*60*60*1000;
    private UpdateAlertPolicy(){}
    static boolean shouldNotify(String installed,String offered,String last,String pending,boolean verified){
        if(!verified)return false;
        try{
            if(ReleasePolicy.compare(offered,installed)<=0)return false;
            if(last!=null&&!last.isEmpty()){
                try{if(ReleasePolicy.compare(offered,last)<=0)return false;}
                catch(IllegalArgumentException ignored){/* Discard malformed local state only. */}
            }
            if(pending!=null&&!pending.isEmpty()){
                try{if(ReleasePolicy.compare(offered,pending)<=0)return false;}
                catch(IllegalArgumentException ignored){}
            }
            return true;
        }catch(IllegalArgumentException invalid){return false;}
    }
}
