package za.co.edgeswitch.sidebar;
public final class RuleEventBudgetTest {
    private static void require(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        RuleEventBudget b=new RuleEventBudget();
        int runs=0,notices=0;
        for(int i=0;i<1000;i++){
            long now=i*2;
            if(b.due("keyboard",now)){runs++;b.completed("keyboard",now,true);if(b.notice("keyboard",now))notices++;}
        }
        require(runs==1&&notices==1,"Burst must use one attempt/notice");
        require(!b.due("keyboard",9999)&&b.due("keyboard",10000),"bounded failure retry");
        require(!b.notice("keyboard",10000)&&b.notice("keyboard",60000),"bounded repeat warning");
        b.invalidate("keyboard");require(b.due("keyboard",100),"package change must permit immediate recheck");
        b.completed("keyboard",100,false);require(!b.due("keyboard",3099)&&b.due("keyboard",3100),"success gap");
        require(b.notice("keyboard",101),"recovery starts new notice cycle");
        require(b.due("other",0),"independent owner");
        b.retain(java.util.Collections.emptySet());require(b.due("keyboard",0)&&b.notice("keyboard",0),"removed owner");
        b.reset();require(b.due("keyboard",0)&&b.notice("keyboard",0),"changed rules");
        System.out.println("PASS: 1000 repeated rule events coalesced to one attempt and one warning; package change, bounded retry and independent owners verified.");
    }
}
