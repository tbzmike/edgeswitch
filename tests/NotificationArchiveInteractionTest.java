package za.co.edgeswitch.sidebar;
import java.util.List;

public final class NotificationArchiveInteractionTest {
    public static void main(String[] x) {
        range("BANANA",new String[]{"ana","nan"},new int[][]{{1,6}});
        range("Start middle END",new String[]{"start","end"},new int[][]{{0,5},{13,16}});
        range("yes 50% not 500",new String[]{"50%"},new int[][]{{4,7}});
        range("A 🌄 test",new String[]{"🌄"},new int[][]{{2,4}});
        range("WhatsApp only",new String[]{"email"},new int[][]{});
        range("Hello hello",new String[]{"hello","he"},new int[][]{{0,5},{6,11}});
        range(null,new String[]{"nothing"},new int[][]{});
        for(int source:new int[]{1,2,4,8,3,16}){
            check(NotificationArchivePowerPolicy.mayRead(true,source,-1,0));
            check(NotificationArchivePowerPolicy.mayRead(true,source,0,60000));
        }
        check(!NotificationArchivePowerPolicy.mayRead(true,0,-1,0));
        check(!NotificationArchivePowerPolicy.mayRead(false,2,-1,0));
        check(!NotificationArchivePowerPolicy.mayRead(true,2,0,59999));
        check(!NotificationArchivePowerPolicy.mayRead(true,2,100,99));
        System.out.println("Archive interactions: matching spans, any connected power, opt-in and reconnect guard passed.");
    }
    private static void range(String text,String[] terms,int[][] expected){
        List<int[]> ranges=NotificationArchiveMatch.ranges(text,terms);
        check(ranges.size()==expected.length);
        for(int i=0;i<expected.length;i++)check(java.util.Arrays.equals(ranges.get(i),expected[i]));
    }
    private static void check(boolean v){if(!v)throw new AssertionError();}
}
