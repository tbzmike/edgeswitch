package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.List;

public final class HelperSuggestionPolicyTest {
    static final String CAMERA="za.co.example.camera", PHOTOS="za.co.example.photos";
    static final long BASE=100_000_000L;
    public static void main(String[] args){
        List<HelperSuggestionPolicy.Pair> rows=new ArrayList<>();
        HelperSuggestionPolicy.observe(rows,CAMERA,BASE,PHOTOS,BASE+HelperSuggestionPolicy.MAX_GAP+1);
        HelperSuggestionPolicy.observe(rows,CAMERA,BASE,CAMERA,BASE+5);
        HelperSuggestionPolicy.observe(rows,CAMERA,BASE,"fake/shortcut",BASE+6);
        HelperSuggestionPolicy.observe(rows,CAMERA,BASE+1,PHOTOS,BASE);
        check(rows.isEmpty(),"Long, same-app, malformed and backward pairs ignored");
        for(int i=0;i<2;i++)observe(rows,i);
        check(HelperSuggestionPolicy.suggestions(rows).isEmpty(),"Two transitions not enough");
        observe(rows,2);
        List<HelperSuggestionPolicy.Pair> visible=HelperSuggestionPolicy.suggestions(rows);
        check(visible.size()==1&&visible.get(0).count==3,"Three repeated transitions needed");
        check(visible.get(0).owner.equals(CAMERA)&&visible.get(0).helper.equals(PHOTOS),"Keep rule direction");
        String data=HelperSuggestionPolicy.write(rows);
        check(HelperSuggestionPolicy.read(data+"\n"+data+"\nx|x|-3|6|500",BASE+1000).size()==1,"Validate stored rows");
        check(HelperSuggestionPolicy.read(data,BASE+10+HelperSuggestionPolicy.MAX_AGE).isEmpty(),"Age out all evidence");
        HelperSuggestionPolicy.dismiss(rows,CAMERA,PHOTOS);
        check(rows.isEmpty(),"Dismiss removes this pair instead of creating a rule");
        for(int i=0;i<100;i++)
            HelperSuggestionPolicy.observe(rows,"za.co.example.start"+i,BASE+i,"za.co.example.end"+i,BASE+i+10);
        check(rows.size()==64&&rows.get(0).owner.endsWith("36"),"Fixed store with oldest evictions");
        check(HelperSuggestionPolicy.read(HelperSuggestionPolicy.write(rows),BASE+200).size()==64,"All bounded rows round trip");
        System.out.println("PASS: helper suggestions threshold, direction, bounds, expiry and dismissal.");
    }
    static void observe(List<HelperSuggestionPolicy.Pair> rows,int index){
        HelperSuggestionPolicy.observe(rows,CAMERA,BASE+index*100,PHOTOS,BASE+index*100+10);
    }
    static void check(boolean pass,String label){if(!pass)throw new AssertionError(label);}
}
