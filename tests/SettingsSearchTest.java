package za.co.edgeswitch.sidebar;

public final class SettingsSearchTest {
    private static int checks;
    public static void main(String[] args) {
        int child=SettingsSearch.withParent("devleoper options","developer options",new String[0],"settings system developer options");
        int parent=SettingsSearch.withParent("devleoper options","usb debugging",new String[0],"settings developer options usb debugging");
        int literal=SettingsSearch.withParent("devleoper options","devleoper options",new String[0],"settings");
        eq(literal<child && child<parent && parent!=SearchRank.NO_MATCH,true);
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
        eq(SettingsSearch.appTarget("whatsapp notifications",SettingsSearch.AppPage.NOTIFICATIONS),"whatsapp");
        eq(SettingsSearch.appTarget("notifications for signal",SettingsSearch.AppPage.NOTIFICATIONS),"signal");
        eq(SettingsSearch.appTarget("app notifications",SettingsSearch.AppPage.NOTIFICATIONS),"");
        eq(SettingsSearch.appTarget("app language whatsapp",SettingsSearch.AppPage.LANGUAGE),"whatsapp");
        eq(SettingsSearch.appTarget("default links chrome",SettingsSearch.AppPage.DEFAULTS),"chrome");
        eq(SettingsSearch.withParent("developer usb debugging","usb debugging",new String[0],"developer options usb debugging"),4);
        eq(SettingsSearch.withParent("display timeout","screen timeout",new String[0],"display screen timeout"),4);
        eq(SettingsSearch.withParent("screen timeout","screen timeout",new String[0],"display screen timeout"),0);
        eq(SettingsSearch.appTarget("signal notification bubbles",SettingsSearch.AppPage.BUBBLES),"signal");
        eq(SettingsSearch.appTarget("app usage chrome",SettingsSearch.AppPage.USAGE),"chrome");
        eq(SettingsSearch.appTarget("app bubbles",SettingsSearch.AppPage.BUBBLES),"");
        System.out.println("Settings search: "+checks+" checks passed");
    }
    private static void eq(Object a,Object b) {
        if(!a.equals(b)) throw new AssertionError(a+" != "+b);
        checks++;
    }
}
