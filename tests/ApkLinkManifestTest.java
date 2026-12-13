package za.co.edgeswitch.sidebar;
final class ApkLinkManifestTest {
    private static void must(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        ApkLinkManifest.Links links=new ApkLinkManifest.Links();
        ApkLinkManifest.read(args[0],links);
        must(links.complete&&links.mail&&links.generic);
        must(links.supports("https","www.jw.org"));
        must(!links.supports("http","www.jw.org"));
        must(links.supports("https","A.SHOP.example"));
        must(!links.supports("https","SHOP.example"));
        must(!links.supports("https","shop.example.evil.example"));
        must(!links.supports("https","private.example"));
        must(!links.supports("https","missing-category.example"));
        must(!links.supports("https","mime.example"));
        for(byte[] damaged:new byte[][]{new byte[0],new byte[8],new byte[24]}) {
            try{ApkLinkManifest.parse(damaged,new ApkLinkManifest.Links());throw new AssertionError();}
            catch(java.io.IOException expected){}
        }
        System.out.println("PASS: compiled APK filters, disabled-package declarations, wildcard boundary, browser and mail distinctions.");
    }
}
