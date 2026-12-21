package za.co.edgeswitch.sidebar;

/** A fixed catalog: only checked built-in actions can be dispatched. */
final class HandleActionsPolicy {
    static final String PREF="sidebar_handle_swipe_up_actions";
    static final int CALCULATOR=1, SCANNER=2, SEARCH=4, WIFI=8, BLUETOOTH=16, SETTINGS=32;
    private static final int SUPPORTED=CALCULATOR|SCANNER|SEARCH|WIFI|BLUETOOTH|SETTINGS;

    private HandleActionsPolicy() {}
    static boolean valid(int mask){return mask>=0&&(mask&~SUPPORTED)==0;}
    static int safe(int mask){return valid(mask)?mask:0;}
    static int[] selected(int mask){
        int valid=safe(mask);
        int[] result=new int[Integer.bitCount(valid)];
        int i=0;
        for(int action=CALCULATOR;action<=SETTINGS;action<<=1)
            if((valid&action)!=0)result[i++]=action;
        return result;
    }
}
