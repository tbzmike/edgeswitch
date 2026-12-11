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
        System.out.println("PASS: configurable recent history, all 100 limits, order and deduplication");
    }

    private static void verify(boolean success) {
        if(!success)throw new AssertionError("Unexpected recent history");
    }
}
