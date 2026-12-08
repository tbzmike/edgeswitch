package za.co.edgeswitch.sidebar;

import android.content.IntentFilter;
import java.util.Collection;

final class PickerCapabilities {
    private PickerCapabilities(){}

    static int specificity(IntentFilter filter,Collection<String> types) {
        if(filter==null||types.isEmpty())return 1;
        int all=3;
        for(String type:types){
            int match=0;
            for(int i=0;i<filter.countDataTypes();i++)
                match=Math.max(match,PickerMatch.specificity(filter.getDataType(i),type));
            all=Math.min(all,match);
        }
        return all;
    }
}
