package za.co.edgeswitch.sidebar;

public final class ViewPolicyTest {
    private static void check(boolean yes){if(!yes)throw new AssertionError();}
    public static void main(String[] args){
        for(boolean checked:new boolean[]{false,true}){
            check(FreezerViewPolicy.matches(1,0,true,true,checked,true));
            check(!FreezerViewPolicy.matches(1,0,true,false,checked,true));
            check(FreezerViewPolicy.matches(2,0,true,false,checked,true));
            check(!FreezerViewPolicy.matches(2,0,true,true,checked,true));
        }
        check(FreezerViewPolicy.matches(2,2,true,false,false,false));
        check(!FreezerViewPolicy.matches(2,2,false,false,false,false));
        check(!FreezerViewPolicy.matches(2,2,true,false,true,true));
        verifyTint(0xff131321,0xffeeeafa,0xffcdc6db,true);
        verifyTint(0xfff5f4ff,0xff191824,0xff47455a,false);
        System.out.println("PASS: frozen and selection filters compose; blue frozen tint is distinct and accessible.");
    }
    private static void verifyTint(int bg,int text,int secondary,boolean dark){
        int tint=FreezerViewPolicy.frozenTint(bg,text,secondary,dark);
        check(bg!=tint&&PanelTones.contrast(tint,text)>=4.5&&PanelTones.contrast(tint,secondary)>=4.5);
    }
}
