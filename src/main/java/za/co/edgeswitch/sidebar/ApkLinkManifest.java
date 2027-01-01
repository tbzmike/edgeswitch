package za.co.edgeswitch.sidebar;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Reads only bounded AndroidManifest.xml declarations from installed APKs. No app code runs. */
final class ApkLinkManifest {
    private static final String ANDROID="http://schemas.android.com/apk/res/android";
    private static final int MAX_BYTES=2*1024*1024, MAX_HOSTS=2048;
    static final int HTTP=1,HTTPS=2;
    private ApkLinkManifest(){}
    static final class Links {
        final Set<String> domains=new LinkedHashSet<>();
        final List<Declaration> declarations=new ArrayList<>();
        final boolean collectExact;
        Links(){this(false);}
        Links(boolean collectExact){this.collectExact=collectExact;}
        boolean generic,mail,complete=true,exactComplete=true;
        boolean add(String host,int mask){
            if(domains.size()>=MAX_HOSTS){complete=false;return false;}
            if((mask&HTTP)!=0)domains.add("http://"+host);
            if((mask&HTTPS)!=0)domains.add("https://"+host);
            return true;
        }
        boolean supports(String scheme,String host){
            if(host==null)return false;
            String normalized=host.toLowerCase(Locale.ROOT);
            if(domains.contains(scheme+"://"+normalized))return true;
            for(int dot=normalized.indexOf('.');dot>=0;dot=normalized.indexOf('.',dot+1))
                if(domains.contains(scheme+"://*"+normalized.substring(dot)))return true;
            return false;
        }
    }

    static void read(String apk,Links out)throws IOException{
        if(apk==null)throw new IOException("Unknown package path");
        try(ZipFile zip=new ZipFile(apk)){
            ZipEntry manifest=zip.getEntry("AndroidManifest.xml");
            if(manifest==null||manifest.getSize()>MAX_BYTES)throw new IOException("Manifest too large");
            try(InputStream in=zip.getInputStream(manifest)){
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                byte[] block=new byte[8192];
                for(int n;(n=in.read(block))!=-1;){
                    if(bytes.size()+n>MAX_BYTES)throw new IOException("Manifest too large");
                    bytes.write(block,0,n);
                }
                parse(bytes.toByteArray(),out);
            }
        }
    }

    static void parse(byte[] bytes,Links out)throws IOException{
        if(bytes.length<8||bytes.length>MAX_BYTES)throw new IOException("Invalid XML length");
        ByteBuffer b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        if(u16(b,0)!=3||b.getInt(4)!=bytes.length)throw new IOException("Not compiled Android XML");
        Pool pool=null;
        int depth=0,app=0,activity=0,filterDepth=0;
        boolean exported=false;
        String activityName=null;
        String activityEnabled=null;
        Filter filter=null;
        for(int pos=u16(b,2);pos<bytes.length;){
            if(pos<8||pos>bytes.length-8)throw new IOException("Invalid chunk");
            int type=u16(b,pos),header=u16(b,pos+2),size=b.getInt(pos+4);
            if(header<8||size<header||size>bytes.length-pos)throw new IOException("Invalid chunk bounds");
            int end=pos+size;
            if(type==1)pool=new Pool(b,pos,header,end);
            if(type==0x0102){
                if(pool==null||header<16||end-pos<36)throw new IOException("Missing XML element");
                depth++;
                String tag=pool.get(b.getInt(pos+20));
                if(depth==2&&"application".equals(tag))app=depth;
                if(app>0&&depth==app+1&&("activity".equals(tag)||"activity-alias".equals(tag))){
                    activity=depth;
                    String value=attribute(b,pool,pos,end,"exported");
                    exported=!"false".equals(value);
                    activityName=attribute(b,pool,pos,end,"name");
                    activityEnabled=attribute(b,pool,pos,end,"enabled");
                    if("?".equals(value))out.complete=false;
                }
                if(activity>0&&depth==activity+1&&"intent-filter".equals(tag)){
                    filterDepth=depth;filter=new Filter();
                } else if(filter!=null&&depth==filterDepth+1){
                    if("action".equals(tag)){
                        String name=attribute(b,pool,pos,end,"name");
                        filter.view|="android.intent.action.VIEW".equals(name);
                        filter.send|="android.intent.action.SENDTO".equals(name);
                        filter.unknown|="?".equals(name);
                    }else if("category".equals(tag)){
                        String name=attribute(b,pool,pos,end,"name");
                        filter.browsable|="android.intent.category.BROWSABLE".equals(name);
                        filter.standard|="android.intent.category.DEFAULT".equals(name);
                        filter.unknown|="?".equals(name);
                    }else if("uri-relative-filter-group".equals(tag)){
                        // New Android query/fragment/relative filters must be checked by PM
                        // after thaw. Never guess their semantics from a host-only declaration.
                        filter.exactUnknown=true;
                    }else if("data".equals(tag)){
                        if(out.collectExact){
                        Map<String,String> data=new LinkedHashMap<>();
                        for(String attribute:new String[]{"scheme","host","port","mimeType","mimeGroup","path","pathPrefix","pathPattern",
                                "pathAdvancedPattern","pathSuffix","ssp","sspPrefix","sspPattern","sspAdvancedPattern","sspSuffix",
                                "query","queryPrefix","queryPattern","queryAdvancedPattern","querySuffix",
                                "fragment","fragmentPrefix","fragmentPattern","fragmentAdvancedPattern","fragmentSuffix"}){
                            String v=attribute(b,pool,pos,end,attribute);
                            if(v!=null){data.put(attribute,v);if("?".equals(v))filter.exactUnknown=true;}
                        }
                        filter.data.add(data);
                        }
                        String scheme=attribute(b,pool,pos,end,"scheme");
                        if("http".equals(scheme))filter.scheme|=HTTP;
                        if("https".equals(scheme))filter.scheme|=HTTPS;
                        filter.mail|="mailto".equals(scheme);
                        String host=attribute(b,pool,pos,end,"host");
                        if(host!=null){
                            String canonical=host.toLowerCase(Locale.ROOT);
                            if(canonical.length()<=255&&canonical.matches("(?:\\*\\.)?[a-z0-9.-]+")&&!canonical.endsWith("."))
                                filter.hosts.add(canonical);
                            else filter.unknown=true;
                        }
                        filter.unknown|="?".equals(scheme);
                    }
                }
            }else if(type==0x0103){
                if(depth<=0)throw new IOException("Invalid element depth");
                if(depth==filterDepth&&filter!=null){
                    if(exported){
                        if(filter.unknown)out.complete=false;
                        if(filter.standard && filter.send && filter.mail)out.mail=true;
                        if(filter.standard&&filter.view&&filter.browsable&&filter.scheme!=0){
                            if(filter.hosts.isEmpty()&&!filter.unknown)out.generic=true;
                            for(String h:filter.hosts)if(!out.add(h,filter.scheme))break;
                        }
                        // DEFAULT-only filters are kept for the verified-package pre-check.
                        // The ordinary APK resolver still requires BROWSABLE below.
                        if(out.collectExact&&filter.standard&&filter.view&&(filter.scheme!=0||filter.unknown)){
                            if(filter.unknown||filter.exactUnknown||activityName==null
                                    ||"?".equals(activityName)||"?".equals(activityEnabled)
                                    ||out.declarations.size()>=MAX_HOSTS)out.exactComplete=false;
                            else {
                                Declaration declaration=new Declaration(activityName,!"false".equals(activityEnabled),filter.browsable,filter.data);
                                if(!filter.hosts.isEmpty()||declaration.genericWeb("http")||declaration.genericWeb("https"))
                                    out.declarations.add(declaration);
                            }
                        }
                    }
                    filter=null;filterDepth=0;
                }
                if(depth==activity)activity=0;
                if(depth==app)app=0;
                depth--;
            }
            pos=end;
        }
        if(depth!=0||pool==null)throw new IOException("Incomplete manifest");
    }

    static final class Declaration{
        final String activity;
        final boolean enabled,browsable;
        final List<Map<String,String>> data;
        Declaration(String activity,boolean enabled,boolean browsable,List<Map<String,String>> data){
            this.activity=activity;this.enabled=enabled;this.browsable=browsable;this.data=data;
        }
        // Only exact unrestricted ACTION_VIEW/DEFAULT/BROWSABLE web scheme
        // declarations qualify. A URI authority, path, MIME or unknown attribute
        // never becomes a generic browser merely because the app also handles links.
        boolean genericWeb(String scheme){
            if(!enabled||!browsable||(!"http".equals(scheme)&&!"https".equals(scheme)))return false;
            boolean matches=false;
            for(Map<String,String> spec:data){
                if(spec.size()!=1||!spec.containsKey("scheme"))return false;
                String declared=spec.get("scheme");
                if(!"http".equals(declared)&&!"https".equals(declared))return false;
                matches|=scheme.equals(declared);
            }
            return matches;
        }
    }

    private static final class Filter{
        boolean view,send,browsable,standard,mail,unknown,exactUnknown;
        final List<Map<String,String>> data=new ArrayList<>();
        int scheme;
        final Set<String> hosts=new LinkedHashSet<>();
    }
    private static int u16(ByteBuffer b,int offset){return b.getShort(offset)&65535;}
    private static String attribute(ByteBuffer b,Pool p,int pos,int end,String name)throws IOException{
        int start=pos+16+u16(b,pos+24),size=u16(b,pos+26),count=u16(b,pos+28);
        if(start<pos+36||start>end||size<20||(long)size*count>end-start)throw new IOException("Invalid attribute list");
        for(int i=0;i<count;i++){
            int a=start+i*size;
            if(!ANDROID.equals(p.get(b.getInt(a)))||!name.equals(p.get(b.getInt(a+4))))continue;
            int type=b.get(a+15)&255;
            if(type==3)return p.get(b.getInt(a+16));
            if(type==0x12)return b.getInt(a+16)==0?"false":"true";
            return "?";
        }
        return null;
    }

    private static final class Pool{
        final ByteBuffer b;
        final int offsets,begin,end,count;
        final boolean utf8;
        Pool(ByteBuffer b,int pos,int header,int limit)throws IOException{
            if(header<28)throw new IOException("Invalid string pool");
            this.b=b;offsets=pos+header;
            count=b.getInt(pos+8);
            int start=b.getInt(pos+20),styles=b.getInt(pos+24);
            if(count<0||start<header||start>limit-pos||(long)count*4>start-header||styles<0||styles>limit-pos)
                throw new IOException("Invalid string ranges");
            begin=pos+start;end=styles==0?limit:pos+styles;
            utf8=(b.getInt(pos+16)&0x100)!=0;
        }
        String get(int i)throws IOException{
            if(i==-1)return null;
            if(i<0||i>=count)throw new IOException("Invalid string index");
            int relative=b.getInt(offsets+4*i);
            if(relative<0||relative>=end-begin)throw new IOException("Invalid string offset");
            int at=begin+relative,n;
            if(utf8){
                at+=(b.get(at)&128)!=0?2:1;
                if(at>=end)throw new IOException("Missing UTF-8 length");
                n=b.get(at++)&255;
                if((n&128)!=0){
                    if(at>=end)throw new IOException("Invalid UTF-8 length");
                    n=((n&127)<<8)|(b.get(at++)&255);
                }
            }else{
                if(at>end-2)throw new IOException("Missing UTF-16 length");
                n=u16(b,at);at+=2;
                if((n&0x8000)!=0){
                    if(at>end-2)throw new IOException("Invalid UTF-16 length");
                    n=((n&0x7fff)<<16)|u16(b,at);at+=2;
                }
                if(n>(end-at)/2)throw new IOException("Invalid UTF-16 length");
                n*=2;
            }
            if(n<0||n>end-at)throw new IOException("Truncated string");
            return new String(b.array(),at,n,utf8?StandardCharsets.UTF_8:StandardCharsets.UTF_16LE);
        }
    }
}
