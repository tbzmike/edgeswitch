package za.co.edgeswitch.sidebar;

/** Filter and tint rules shared by both Freezer tabs. */
final class FreezerViewPolicy {
    private FreezerViewPolicy() {}
    static boolean matches(int status,int selection,boolean includeHidden,boolean frozen,
                           boolean checked,boolean hasLauncher) {
        return (includeHidden||hasLauncher)
                && (status==0||frozen==(status==1))
                && (selection==0||checked==(selection==1));
    }
    static int frozenTint(int base,int text,int secondary,boolean dark) {
        return PanelTones.tint(base,dark?0xff3989c7:0xff5e9bd1,dark?.29:.23,text,secondary);
    }
}
