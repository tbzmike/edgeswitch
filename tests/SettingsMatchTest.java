package za.co.edgeswitch.sidebar;
public final class SettingsMatchTest {
    private static void yes(boolean x){if(!x)throw new AssertionError();}
    public static void main(String[] args){
        yes(SettingsMatch.normal("  Écran-off Ａuto–Freeze ").equals("ecran off auto freeze"));
        yes(SettingsMatch.score("import interval","Import interval","timer notification")
                >SettingsMatch.score("import interval","Automatic import","timer interval"));
        yes(SettingsMatch.score("notification tim","Import interval","timer notification")>=0);
        yes(SettingsMatch.score("notification tim","Export app list","files")==-1);
        yes(SettingsMatch.score("world","Search engine","Google Bing DuckDuckGo")==-1);
        yes(SettingsMatch.score("hex","Custom","color hex")>=0);
        yes(SettingsMatch.score("","Custom","color hex")==-1);
        System.out.println("PASS: exact labels, aliases, split terms, casing, accents and irrelevant setting rejection.");
    }
}
