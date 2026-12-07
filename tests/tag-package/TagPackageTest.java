package za.co.edgeswitch.sidebar;

import android.content.ComponentName;

/** Drives the package/visibility and matching logic used by Settings > Manage tags. */
public final class TagPackageTest {
    public static void main(String[] args) {
        SidebarService.Entry first = new SidebarService.Entry(
                new ComponentName("dev.sample.red", "Main"), "Sample", false);
        SidebarService.Entry second = new SidebarService.Entry(
                new ComponentName("dev.sample.blue", "Main"), "Sample", true);
        require("dev.sample.red".equals(TagSettingsActivity.packageFor(first)), "first package");
        require("dev.sample.blue".equals(TagSettingsActivity.packageFor(second)), "frozen app package");
        require(!first.key.equals(second.key), "duplicate labels keep separate tag keys");
        require(TagSettingsActivity.ordinaryRank(first, "sample") == 0, "name still matches");
        String exact = SearchRank.key("dev.sample.blue");
        require(TagSettingsActivity.ordinaryRank(second, exact) == 5, "package finds second app");
        require(TagSettingsActivity.ordinaryRank(first, exact) == SearchRank.NO_MATCH, "package excludes same-label app");
        require(TagSettingsActivity.ordinaryRank(second, "tag dev sample blue") == SearchRank.NO_MATCH,
                "explicit tag searches do not fall back to package matching");
        SidebarService.Entry saved = new SidebarService.Entry(
                SearchAction.saved("saved:test", "Do something", "Sample", "dev.sample.blue", "action", null));
        require("dev.sample.blue".equals(TagSettingsActivity.packageFor(saved)), "saved shortcut publisher");
        require(TagSettingsActivity.ordinaryRank(saved, exact) == 5, "exact package matches shortcut");
        SidebarService.Entry contact = new SidebarService.Entry(
                SearchAction.contact("contact:test", "Local Contact", "Chat", "Messenger", "dev.sample.blue", null, null));
        require(TagSettingsActivity.packageFor(contact) == null, "no package subtitle on contacts");
        require(TagSettingsActivity.ordinaryRank(contact, exact) == SearchRank.NO_MATCH, "no package search on contacts");
        System.out.println("Tag package tests: 11 checks passed.");
    }

    private static void require(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
    }
}
