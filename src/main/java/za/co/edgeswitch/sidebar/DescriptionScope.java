package za.co.edgeswitch.sidebar;

import android.content.pm.ApplicationInfo;

enum DescriptionScope {
    USER("User apps only"),
    SYSTEM("System apps only"),
    BOTH("Both user and system apps");

    final String label;
    DescriptionScope(String label){this.label=label;}

    static DescriptionScope selected(int index){
        return index>=0&&index<values().length?values()[index]:BOTH;
    }

    static boolean system(int flags) {
        return (flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0;
    }
    boolean includes(int flags) {
        return this==BOTH||(this==SYSTEM)==system(flags);
    }
    static int orderGroup(int flags) {
        if(!system(flags))return 0;
        return (flags&ApplicationInfo.FLAG_HAS_CODE)!=0?1:2;
    }
}
