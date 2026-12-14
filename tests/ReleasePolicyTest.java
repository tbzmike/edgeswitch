package za.co.edgeswitch.sidebar;

public final class ReleasePolicyTest {
    public static void main(String[] args) {
        expect(ReleasePolicy.compare("v0.1.5","0.1.17") < 0);
        expect(ReleasePolicy.compare("v0.1.17","0.1.17") == 0);
        expect(ReleasePolicy.compare("v0.1.18","0.1.17") > 0);
        expect(ReleasePolicy.compare("v1.0.0","0.99.999") > 0);
        expect(ReleasePolicy.compare("1.0","0.1.105") > 0);
        expect(ReleasePolicy.compare("v1.0.0","1.0") == 0);
        expect(ReleasePolicy.compare("v1.0.1","1.0") > 0);
        expect(ReleasePolicy.displayVersion("v1.0").equals("1.0"));
        expect(ReleasePolicy.compare("v0.10.0","0.9.999") > 0);
        expect(ReleasePolicy.downloadPage("v0.1.18","EdgeSwitch-0.1.18.apk").equals(
                "https://github.com/tbzmike/edgeswitch/releases/download/v0.1.18/EdgeSwitch-0.1.18.apk"));
        expect(ReleasePolicy.releasePage("v0.1.18").equals("https://github.com/tbzmike/edgeswitch/releases/tag/v0.1.18"));
        for (String invalid : new String[] {"v0.1.18-test", "v0.1.18/", "v0.1.18%2f", "0.01.18", "-1.1.18",
                    "99999999999999.1.18","http://other.example/path","v0.1.18\n",null}) {
            try {
                ReleasePolicy.releasePage(invalid);
                throw new AssertionError("Invalid version accepted: " + invalid);
            } catch (IllegalArgumentException expected) {}
        }
        expect(ReleasePolicy.apkName("EdgeSwitch-0.1.18.apk"));
        expect(ReleasePolicy.apkName("EdgeSwitch.apk"));
        expect(ReleasePolicy.apkName("EdgeSwitch-0.1.18-public-signed.apk"));
        expect(!ReleasePolicy.apkName("EdgeSwitch-0.1.18-source.zip"));
        expect(!ReleasePolicy.apkName("EdgeSwitch-0.1.18-unsigned.apk"));
        expect(!ReleasePolicy.apkName("EdgeSwitch-0.1.18-preview.apk"));
        expect(!ReleasePolicy.apkName("EdgeSwitch-0.1.18-debug.apk"));
        expect(!ReleasePolicy.apkName("EdgeSwitch-0.1.18.apk/other.apk"));
        System.out.println("Release policy checks passed.");
    }

    private static void expect(boolean value) {
        if (!value) throw new AssertionError();
    }
}
