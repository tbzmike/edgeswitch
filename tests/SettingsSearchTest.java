package za.co.edgeswitch.sidebar;

public final class SettingsSearchTest {
    private static int checks;
    public static void main(String[] args) {
        eq(SettingsSearch.infoTarget("app info whatsapp"),"whatsapp");
        eq(SettingsSearch.infoTarget("whatsapp app settings"),"whatsapp");
        eq(SettingsSearch.infoTarget("permissions camera"),"camera");
        eq(SettingsSearch.infoTarget("app info"),"");
        eq(SettingsSearch.infoTarget("bluetooth"),"");
        eq(SettingsSearch.settingsScore("wifi networks","wi fi networks",new String[]{"wifi networks"}),0);
        eq(SettingsSearch.settingsScore("bluetooth","bluetooth",new String[]{"bt"}),0);
        eq(SettingsSearch.settingsScore("nfc","nfc",new String[]{"nfc settings"}),0);
        eq(SettingsSearch.settingsScore("nfc","tap pay",new String[]{"nfc payments"}),2);
        eq(SettingsSearch.settingsScore("dentist","wi fi networks",new String[]{"wifi networks"}),SearchRank.NO_MATCH);
        System.out.println("Settings search: "+checks+" checks passed");
    }
    private static void eq(Object a,Object b) {
        if(!a.equals(b)) throw new AssertionError(a+" != "+b);
        checks++;
    }
}
