package za.co.edgeswitch.sidebar;

/** Retention and gesture rules are independent of Android views and storage. */
final class CalculatorHistoryPolicy {
    static final long YEAR_MILLIS=365L*24*60*60*1000;
    static long cutoff(long now){return Math.max(0,now-YEAR_MILLIS);}
    static boolean retained(long updated,long now){return updated>=cutoff(now);}
    static String editable(String expression){
        if(expression==null)return "";
        return expression.endsWith(" =")?expression.substring(0,expression.length()-2):expression;
    }
    static int slot(int value){return value==1?1:0;}
    enum Gesture { NONE, HISTORY_OPEN, HISTORY_CLOSE, SECOND, FIRST }
    static Gesture gesture(float dx,float dy,float distance,boolean fromDisplay,boolean fromHistory,
                           boolean historyOpen,int slot){
        if(fromHistory)return Gesture.NONE; // The history list owns its vertical scrolling.
        if(Math.abs(dx)>=distance&&Math.abs(dx)>1.35f*Math.abs(dy))
            return dx>0&&slot==0?Gesture.SECOND:dx<0&&slot==1?Gesture.FIRST:Gesture.NONE;
        if(fromDisplay&&Math.abs(dy)>=distance&&Math.abs(dy)>1.35f*Math.abs(dx))
            return dy>0&&!historyOpen?Gesture.HISTORY_OPEN:dy<0&&historyOpen?Gesture.HISTORY_CLOSE:Gesture.NONE;
        return Gesture.NONE;
    }
    private CalculatorHistoryPolicy(){}
}
