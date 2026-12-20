package za.co.edgeswitch.sidebar;

/** Fixed entry points; caller-provided package lists are never accepted. */
enum FreezerBulkAction {
    FREEZE("freeze_all","Freeze all",true),
    DEFROST("defrost_all","Defrost all",false),
    UNDO("undo_freeze_all","Undo Freeze All",false);

    private static final String PREFIX="za.co.edgeswitch.sidebar.action.";
    final String id,label;
    final boolean freeze;
    FreezerBulkAction(String id,String label,boolean freeze){
        this.id=id;this.label=label;this.freeze=freeze;
    }
    String key(){return "freezer:"+id;}
    String action(){return PREFIX+(this==UNDO?"UNDO_FREEZE_ALL":freeze?"FREEZE_ALL":"DEFROST_ALL");}
    static FreezerBulkAction fromAction(String action){
        for(FreezerBulkAction item:values())if(item.action().equals(action))return item;
        return null;
    }
}
