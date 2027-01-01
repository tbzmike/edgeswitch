package za.co.edgeswitch.sidebar;
public final class HorizontalSimplePolicyTest {
    static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    public static void main(String[] args){
        int width=400,card=HorizontalSimplePolicy.cardWidth(width,134,190),stride=card+8;
        check(card==144,"2–3 cards in a phone viewport");
        check(HorizontalSimplePolicy.cardWidth(100,134,190)==100,"very narrow bounds");
        check(HorizontalSimplePolicy.cardWidth(2000,134,190)==190,"large screen max card");
        check(HorizontalSimplePolicy.trackWidth(0,stride,8,width)==width,"empty viewport");
        check(HorizontalSimplePolicy.trackWidth(1000,stride,8,width)==151992,"exact track");
        for(int x=0;x<150000;x+=77){
            int first=HorizontalSimplePolicy.first(1000,x,stride),end=HorizontalSimplePolicy.end(1000,x,width,stride);
            check(first>=0&&end<=1000&&end>=first&&end-first<=8,"bounded mounted viewport");
        }
        check(HorizontalSimplePolicy.trackWidth(Integer.MAX_VALUE,Integer.MAX_VALUE,8,width)>0,"overflow bounded");
        System.out.println("PASS: horizontal Simple width, bounds and bounded viewport virtualization.");
    }
}
