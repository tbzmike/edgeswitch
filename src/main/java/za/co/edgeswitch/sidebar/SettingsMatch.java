package za.co.edgeswitch.sidebar;

import java.text.Normalizer;
import java.util.Locale;

final class SettingsMatch {
    private SettingsMatch(){}
    static String normal(String value){
        return Normalizer.normalize(value,Normalizer.Form.NFKD).replaceAll("\\p{M}+","")
            .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();
    }
    static int score(String query,String title,String keywords){
        if(query.isEmpty())return -1;
        String name=normal(title), all=name+" "+normal(keywords);
        if(name.equals(query))return 1000;
        if(name.startsWith(query))return 500;
        if(name.contains(query))return 300;
        int score=0;
        for(String word:query.split(" ")){
            boolean match=false;
            for(String term:all.split(" ")){
                if(term.startsWith(word)){
                    match=true;score+=term.equals(word)?10:4;break;
                }
            }
            if(!match)return -1;
        }
        return score;
    }
}
