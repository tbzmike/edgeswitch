package za.co.edgeswitch.sidebar;

import java.util.Arrays;

public final class NotificationArchivePresentationTest {
    public static void main(String[] args){
        if(args.length>0){
            System.out.print(NotificationArchivePresentation.searchSql(Integer.parseInt(args[0])));
            return;
        }
        check(NotificationArchivePresentation.terms(null).length==0);
        check(NotificationArchivePresentation.terms("  \n  ").length==0);
        check(Arrays.equals(NotificationArchivePresentation.terms("  HELLO %  Hello  🌄 "),new String[]{"hello","%","🌄"}));
        check(NotificationArchivePresentation.terms("1 2 3 4 5 6 7 8 9").length==8);
        check(NotificationArchivePresentation.terms(String.join("",java.util.Collections.nCopies(150,"x")))[0].length()==128);
        check(NotificationArchivePresentation.copyText("Title","Body").equals("Title\nBody"));
        check(NotificationArchivePresentation.copyText("same","same").equals("same"));
        check(NotificationArchivePresentation.copyText(null,"actual").equals("actual"));
        check(NotificationArchivePresentation.copyText("  ",null).isEmpty());
        int green=0xff25d366, blue=0xff309aff;
        int a=NotificationArchivePresentation.appAccent(new int[]{0x00ff0000,0xffffffff,0xff101010,green,green,blue},"example");
        check(a==green);
        check(NotificationArchivePresentation.appAccent(new int[]{blue,blue,green},"example")==blue);
        check(NotificationArchivePresentation.appAccent(new int[]{0xffffffff},"example")==
                NotificationArchivePresentation.appAccent(null,"example"));
        check(NotificationArchivePresentation.searchSql(2).chars().filter(c->c=='?').count()==4);
        System.out.println("Archive presentation: 13 text, search and app color cases passed.");
    }
    private static void check(boolean b){if(!b)throw new AssertionError();}
}
