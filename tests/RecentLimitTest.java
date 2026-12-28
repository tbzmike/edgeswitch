package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.List;

final class RecentLimitTest {
    public static void main(String[] args) {
        verify(RecentLimit.DEFAULT==20);
        verify(RecentLimit.normalized(0)==20&&RecentLimit.normalized(101)==20);
        for(int max=1;max<=100;max++) {
            verify(RecentLimit.normalized(max)==max);
            List<String> order=new ArrayList<>();
            for(int i=0;i<110;i++)order=AppOrder.remember(order,"app."+i,max);
            verify(order.size()==max&&order.get(0).equals("app.109"));
            verify(order.get(max-1).equals("app."+(110-max)));
            String back=order.get(max-1);
            order=AppOrder.remember(order,back,max);
            verify(order.get(0).equals(back)&&AppOrder.decode(AppOrder.encode(order)).equals(order));
        }
        List<String> retained=new ArrayList<>();
        for(int i=0;i<1100;i++)retained=RecentLimit.remember(retained,"launch."+i);
        verify(retained.size()==1000&&retained.get(999).equals("launch.100"));
        verify(retained.subList(0,RecentLimit.DEFAULT).size()==20);
        verify(retained.subList(0,RecentLimit.normalized(100)).size()==100);
        retained=RecentLimit.remember(retained,"launch.100");
        verify(retained.size()==1000&&retained.get(0).equals("launch.100"));
        System.out.println("PASS: configurable recent history, 100 visible limits, 1000 retained launches, order and deduplication");
    }

    private static void verify(boolean success) {
        if(!success)throw new AssertionError("Unexpected recent history");
    }
}
