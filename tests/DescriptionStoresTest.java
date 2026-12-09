package za.co.edgeswitch.sidebar;

import java.net.URI;

public final class DescriptionStoresTest {
    public static void main(String[] a) {
        DescriptionStores[] order=DescriptionStores.values();
        require(order.length==5&&order[0]==DescriptionStores.PLAY&&order[1]==DescriptionStores.FDROID
                &&order[2]==DescriptionStores.APTOIDE&&order[3]==DescriptionStores.UPTODOWN
                &&order[4]==DescriptionStores.APKPURE);
        String pkg="org.videolan.vlc";
        require(DescriptionStores.UPTODOWN.endpoint(pkg,"VLC").toString().equals("https://vlc.en.uptodown.com/android"));
        require(DescriptionStores.UPTODOWN.endpoint(pkg,"https://evil.test/app").getHost().endsWith(".en.uptodown.com"));
        for(DescriptionStores s:order)require(s.endpoint("bad.com?evil=1","Video")==null);
        require(DescriptionStores.APKPURE.safeApkPureListing(URI.create("https://apkpure.com/vlc/"+pkg),pkg));
        require(!DescriptionStores.APKPURE.safeApkPureListing(URI.create("https://apkpure.com/vlc/"+pkg+".fake"),pkg));
        require(!DescriptionStores.APKPURE.safeApkPureListing(URI.create("https://apkpure.com.evil/vlc/"+pkg),pkg));
        require(!DescriptionStores.APKPURE.safeApkPureListing(URI.create("https://apkpure.com/vlc/"+pkg+"/download"),pkg));
        require(DescriptionStores.uptodownPackage("<span>Package Name</span><span>"+pkg+"</span>",pkg));
        require(!DescriptionStores.uptodownPackage("<div>"+pkg+"</div>",pkg));
        require(!DescriptionStores.uptodownPackage("<span>Package Name</span><div>"+pkg+".fake</div>",pkg));
        System.out.println("PASS: five-store priority, validated app lookup and exact package checks.");
    }
    private static void require(boolean value){if(!value)throw new AssertionError();}
}
