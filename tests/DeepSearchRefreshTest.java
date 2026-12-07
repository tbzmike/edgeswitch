package za.co.edgeswitch.sidebar;
public final class DeepSearchRefreshTest {
    public static void main(String[] ignored){
        check(SettingsEntryKey.sameDestination("Wireless debugging","Developer options").equals(
                SettingsEntryKey.sameDestination("Wireless debugging","System › Developer options")));
        check(SettingsEntryKey.sameDestination("Settings","Apps > Camera").equals(
                SettingsEntryKey.sameDestination("Settings","Camera")));
        check(!SettingsEntryKey.sameDestination("Notifications","Lock screen").equals(
                SettingsEntryKey.sameDestination("Notifications","Apps")));
        check(!SettingsEntryKey.sameDestination("Notifications",null).equals(
                SettingsEntryKey.sameDestination("Notifications","Apps")));
        System.out.println("Deep Settings identity: same destination dedupes, separate sections stay distinct.");
    }
    private static void check(boolean okay){if(!okay)throw new AssertionError();}
}
