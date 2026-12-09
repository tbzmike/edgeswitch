package za.co.edgeswitch.sidebar;

import java.net.URI;
import java.util.regex.Pattern;

enum DescriptionStores {
    PLAY("Google Play"), FDROID("F-Droid"), APTOIDE("Aptoide"), UPTODOWN("Uptodown"), APKPURE("APKPure");

    private static final Pattern PACKAGE=Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
    final String title;
    DescriptionStores(String title){this.title=title;}

    static boolean validPackage(String pkg){return pkg!=null&&pkg.length()<=230&&PACKAGE.matcher(pkg).matches();}

    URI endpoint(String pkg,String label){
        if(!validPackage(pkg))return null;
        switch(this){
            case PLAY:return URI.create("https://play.google.com/store/apps/details?id="+pkg+"&hl=en");
            case FDROID:return URI.create("https://f-droid.org/en/packages/"+pkg+"/");
            case APTOIDE:return URI.create("https://ws75.aptoide.com/api/7/app/get/package_name="+pkg+"/nodes=meta");
            case APKPURE:return URI.create("https://apkpure.com/p/"+pkg);
            case UPTODOWN:
                String slug=PickerAppFilter.key(label==null?"":label).replace(' ','-');
                if(slug.isEmpty()||slug.length()>63||!slug.matches("[a-z0-9]+(?:-[a-z0-9]+)*"))return null;
                return URI.create("https://"+slug+".en.uptodown.com/android");
            default:return null;
        }
    }

    boolean safeApkPureListing(URI target,String pkg){
        if(this!=APKPURE||target==null||!"https".equals(target.getScheme())
                ||!"apkpure.com".equalsIgnoreCase(target.getHost())||target.getRawUserInfo()!=null
                ||target.getPort()!=-1||target.getRawQuery()!=null||target.getRawFragment()!=null)return false;
        String path=target.getRawPath();
        return path!=null&&path.matches("/[A-Za-z0-9_-]+/"+Pattern.quote(pkg)+"/?");
    }

    static boolean uptodownPackage(String page,String pkg){
        if(!validPackage(pkg))return false;
        String label="Package\\s*Name";
        String tags="(?:\\s|&nbsp;|<[^>]{1,350}>){1,32}";
        return Pattern.compile("(?i:"+label+")"+tags+Pattern.quote(pkg)+"(?=\\s*<|\\s*$)")
                .matcher(page).find();
    }
}
