package za.co.edgeswitch.sidebar;
final class RecentDismissTest {
    private static void yes(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        String app="za.co.test.fixture";
        yes(RecentDismissPolicy.axis(-54,9,12)==RecentDismissPolicy.HORIZONTAL);
        yes(RecentDismissPolicy.axis(27,-52,12)==RecentDismissPolicy.VERTICAL);
        yes(RecentDismissPolicy.axis(8,9,12)==RecentDismissPolicy.UNDECIDED);
        yes(RecentDismissPolicy.completed(132,18,100)&&RecentDismissPolicy.completed(-132,18,100));
        yes(!RecentDismissPolicy.completed(113,100,100)&&!RecentDismissPolicy.completed(-48,3,100));
        yes(RecentDismissPolicy.eligible(0,0,1,0,1,true,false,false,app,app,app));
        yes(!RecentDismissPolicy.eligible(10,0,1,0,1,true,false,false,app,app,app));
        yes(!RecentDismissPolicy.eligible(0,0,1,0,1,true,true,false,app,app,app));
        yes(!RecentDismissPolicy.eligible(0,0,1,0,1,true,false,true,app,app,app));
        yes(!RecentDismissPolicy.eligible(0,0,1,9,1,true,false,false,app,app,app));
        yes(!RecentDismissPolicy.eligible(0,0,1,0,5,true,false,false,app,app,app));
        yes(!RecentDismissPolicy.eligible(0,0,2,0,1,true,false,false,app,app,app));
        yes(!RecentDismissPolicy.eligible(0,0,1,0,1,false,false,false,app,app,app));
        yes(!RecentDismissPolicy.eligible(0,0,1,0,1,true,false,false,app,"za.co.other",app));
        yes(!RecentDismissPolicy.validPackage("za.co.edgeswitch.sidebar")
           &&!RecentDismissPolicy.validPackage("x.y; reboot"));
        System.out.println("PASS: swipe direction and distance, foreground and task ownership guards.");
    }
}
