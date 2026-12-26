package za.co.edgeswitch.sidebar;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Metadata-only reader of ordinary DEX tables. Recover the exact constant returned
 * by a Settings fragment's getPreferenceScreenResId() when it is a single const
 * followed by return. Never loads Settings classes, executes code or attempts to
 * access protected search providers. Ambiguous, oversized or unknown DEX is skipped.
 */
final class SettingsDexXml {
    private static final int MAX_DEX=24*1024*1024, MAX_TOTAL=96*1024*1024;
    private SettingsDexXml(){}

    static Map<String,Integer> find(Collection<String> apks,Set<String> fragments,Runnable check){
        Map<String,Integer> result=new HashMap<>();
        long remaining=MAX_TOTAL;
        for(String path:apks){
            check.run();
            if(path==null||remaining<=0||result.keySet().containsAll(fragments))break;
            try(ZipFile zip=new ZipFile(path)){
                for(Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();){
                    check.run();
                    ZipEntry item=it.nextElement();
                    if(!item.getName().matches("classes(?:[0-9]+)?\\.dex"))continue;
                    long size=item.getSize();
                    if(size<112||size>MAX_DEX||size>remaining)continue;
                    remaining-=size;
                    byte[] bytes=new byte[(int)size];
                    try(InputStream in=zip.getInputStream(item)){
                        int offset=0;
                        while(offset<bytes.length){
                            check.run();
                            int n=in.read(bytes,offset,Math.min(65536,bytes.length-offset));
                            if(n<=0)break;
                            offset+=n;
                        }
                        if(offset!=bytes.length)continue;
                    }
                    try{result.putAll(new Dex(bytes).find(fragments,check));}
                    catch(IllegalArgumentException|IndexOutOfBoundsException|ArithmeticException badDex){ /* No guessing a route. */ }
                    if(result.keySet().containsAll(fragments))return result;
                }
            }catch(IOException|SecurityException unavailable){}
        }
        return result;
    }

    private static final class Dex {
        private final byte[] b;
        final int strings,stringOff,types,typeOff,protos,protoOff,methods,methodOff,classes,classOff;
        Dex(byte[] b){
            this.b=b;
            if(b.length<112||b[0]!='d'||b[1]!='e'||b[2]!='x'||b[3]!='\n'
                    ||word(32)!=b.length||word(36)!=112||word(40)!=0x12345678)
                throw new IllegalArgumentException("Unsupported DEX");
            strings=word(56);stringOff=word(60);types=word(64);typeOff=word(68);
            protos=word(72);protoOff=word(76);methods=word(88);methodOff=word(92);
            classes=word(96);classOff=word(100);
            table(stringOff,strings,4);table(typeOff,types,4);table(protoOff,protos,12);
            table(methodOff,methods,8);table(classOff,classes,32);
        }
        Map<String,Integer> find(Set<String> fragments,Runnable check){
            Map<String,String> wanted=new HashMap<>();
            for(String name:fragments)wanted.put("L"+name.replace('.','/')+";",name);
            Map<String,Integer> result=new HashMap<>();
            for(int i=0;i<classes;i++){
                if((i&127)==0)check.run();
                int p=classOff+i*32;
                String fragment=wanted.get(type(word(p)));
                if(fragment==null)continue;
                int data=word(p+24);
                if(data==0)continue;
                int [] cursor={data};
                int fields=uleb(cursor), instance=uleb(cursor), direct=uleb(cursor), virtual=uleb(cursor);
                if(fields<0||instance<0||direct<0||virtual<0
                        ||(long)fields+instance+direct+virtual>100000)continue;
                for(int j=0;j<fields+instance;j++){uleb(cursor);uleb(cursor);}
                Integer value=matchingMethods(cursor,direct);
                Integer other=matchingMethods(cursor,virtual);
                if(value==null&&other!=null)result.put(fragment,other);
                else if(value!=null&&other==null)result.put(fragment,value);
            }
            return result;
        }
        Integer matchingMethods(int[] cursor,int n){
            int index=0;
            for(int i=0;i<n;i++){
                index=Math.addExact(index,uleb(cursor));
                uleb(cursor);int code=uleb(cursor);
                if(index<0||index>=methods||code==0)continue;
                int p=methodOff+index*8;
                if(!"getPreferenceScreenResId".equals(string(word(p+4))))continue;
                int proto=half(p+2);
                if(proto>=protos)continue;
                int pr=protoOff+proto*12;
                if(!"I".equals(type(word(pr+4)))||word(pr+8)!=0)continue;
                // Continue traversing after the match because the caller also reads virtual methods.
                Integer value=constant(code);
                for(int j=i+1;j<n;j++){uleb(cursor);uleb(cursor);uleb(cursor);}
                return value;
            }
            return null;
        }
        Integer constant(int p){
            int length=word(p+12),registers=half(p),first=half(p+16),op=first&255;
            if(half(p+6)!=0||registers<1||length<2||length>4)return null;
            int reg, value;
            if(op==0x12&&length==2){reg=(first>>>8)&15;value=(short)(first&0xf000)>>12;}
            else if(op==0x13&&length==3){reg=first>>>8;value=(short)half(p+18);}
            else if(op==0x14&&length==4){reg=first>>>8;value=word(p+18);}
            else if(op==0x15&&length==3){reg=first>>>8;value=half(p+18)<<16;}
            else return null;
            int ret=half(p+16+(length-1)*2);
            return reg<registers&&ret==(0x0f|(reg<<8))&&value>0?value:null;
        }
        String type(int i){
            return i<0||i>=types?null:string(word(typeOff+i*4));
        }
        String string(int i){
            if(i<0||i>=strings)return null;
            int [] at={word(stringOff+i*4)};
            int size=uleb(at);
            if(size<1||size>512)return null;
            // DEX descriptors and method names we inspect are ASCII. Skip non-ASCII.
            int p=at[0];
            if(p<0||p+(long)size>=b.length||b[p+size]!=0)return null;
            for(int j=0;j<size;j++)if(b[p+j]<=0)return null;
            return new String(b,p,size,java.nio.charset.StandardCharsets.US_ASCII);
        }
        int uleb(int[] cursor){
            int result=0;
            for(int i=0;i<5;i++){
                int value=b[cursor[0]++]&255;
                if(i==4&&value>7)throw new IllegalArgumentException("ULEB128 overflow");
                result|=(value&127)<<(7*i);
                if((value&128)==0)return result;
            }
            throw new IllegalArgumentException("ULEB128 too long");
        }
        int half(int p){return (b[p]&255)|((b[p+1]&255)<<8);}
        int word(int p){return half(p)|(half(p+2)<<16);}
        void table(int off,int count,int unit){
            if(off<0||count<0||(long)off+(long)count*unit>b.length)
                throw new IllegalArgumentException("DEX table outside file");
        }
    }
}
