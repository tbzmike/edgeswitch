package za.co.edgeswitch.sidebar;

/** Prefer a validated deep route over a broad duplicate, without breaking existing pins/tags. */
final class SettingsEntryKey {
    private SettingsEntryKey() {}

    static String sameDestination(String name,String parent) {
        String section=parent==null?"":parent;
        // Breadcrumbs use either a display chevron or an ASCII > separator.
        int last=Math.max(section.lastIndexOf('›'),section.lastIndexOf('>'));
        if(last>=0) section=section.substring(last+1);
        return SearchRank.key(name)+"|"+SearchRank.key(section);
    }
}
