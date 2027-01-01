package za.co.edgeswitch.sidebar;
final class ApkLinkManifestTest {
    private static void must(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        ApkLinkManifest.Links links=new ApkLinkManifest.Links(true);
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
        must(links.declarations.size()==3);
        must(links.declarations.stream().filter(d->d.genericWeb("https")||d.genericWeb("http")).count()==1);
        must(!new ApkLinkManifest.Declaration(".Private",false,true,java.util.Collections.singletonList(java.util.Collections.singletonMap("scheme","https"))).genericWeb("https"));
        java.util.Map<String,String> constrained=new java.util.HashMap<>();constrained.put("scheme","https");constrained.put("host","only.example");
        must(!new ApkLinkManifest.Declaration(".SpecificSite",true,true,java.util.Collections.singletonList(constrained)).genericWeb("https"));
        must(!new ApkLinkManifest.Declaration(".NoBrowsable",true,false,java.util.Collections.singletonList(java.util.Collections.singletonMap("scheme","https"))).genericWeb("https"));
        ApkLinkManifest.Declaration exact=links.declarations.get(0);
        must(exact.activity.equals(".Web")&&exact.enabled&&exact.browsable);
        must(links.declarations.stream().anyMatch(d->!d.browsable&&d.data.stream().anyMatch(x->"missing-category.example".equals(x.get("host")))));
        must(exact.data.stream().anyMatch(d->"https".equals(d.get("scheme"))));
        must(exact.data.stream().anyMatch(d->"www.jw.org".equals(d.get("host"))&&"/finder".equals(d.get("pathPrefix"))));
        must(exact.data.stream().anyMatch(d->"*.shop.example".equals(d.get("host"))));
        ApkLinkManifest.Links indexOnly=new ApkLinkManifest.Links();
        ApkLinkManifest.read(args[0],indexOnly);
        must(indexOnly.declarations.isEmpty()&&indexOnly.domains.equals(links.domains));
        for(byte[] damaged:new byte[][]{new byte[0],new byte[8],new byte[24]}) {
            try{ApkLinkManifest.parse(damaged,new ApkLinkManifest.Links());throw new AssertionError();}
            catch(java.io.IOException expected){}
        }
        System.out.println("PASS: compiled APK filters, disabled-package declarations, wildcard boundary, browser and mail distinctions.");
    }
}
