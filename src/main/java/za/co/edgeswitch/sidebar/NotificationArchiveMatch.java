package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.List;

final class NotificationArchiveMatch {
    private NotificationArchiveMatch(){}
    static List<int[]> ranges(String text,String[] terms){
        List<int[]> result=new ArrayList<>();
        if(text==null||text.isEmpty()||terms.length==0)return result;
        boolean[] hit=new boolean[text.length()];
        for(String token:terms) {
            if(token==null||token.isEmpty()||token.length()>text.length())continue;
            for(int at=0;at<=text.length()-token.length();at++){
                if(text.regionMatches(true,at,token,0,token.length()))
                    java.util.Arrays.fill(hit,at,at+token.length(),true);
            }
        }
        for(int at=0;at<hit.length;at++){
            if(!hit[at])continue;
            int from=at++;
            while(at<hit.length&&hit[at])at++;
            result.add(new int[]{from,at});
        }
        return result;
    }
}
