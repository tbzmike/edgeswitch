package za.co.edgeswitch.sidebar;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Pure helpers for MIME scoping and a bounded read-only text preview. */
final class FileOpenPolicy {
    // Keep decoding and TextView layout small even for enormous files.
    static final int PREVIEW_LIMIT=128*1024;
    private static final String BINARY="application/octet-stream";
    private FileOpenPolicy() {}

    // Android PackageManager.COMPONENT_ENABLED_STATE_* constants:
    // DEFAULT=0 uses manifest state, ENABLED=1; DISABLED, DISABLED_USER and DISABLED_UNTIL_USED are not enabled.
    static boolean enabled(boolean manifestEnabled,int override) {
        return override==1 || (override==0 && manifestEnabled);
    }

    static String extension(String name) {
        if(name==null) return "";
        int dot=name.lastIndexOf('.');
        if(dot<1 || dot==name.length()-1 || name.length()-dot>17) return "";
        String ext=name.substring(dot+1).toLowerCase(Locale.ROOT);
        return ext.matches("[a-z0-9_-]{1,16}")?ext:"";
    }

    static String mime(String supplied,String byExtension,String name) {
        String type=cleanMime(supplied);
        String ext=extension(name);
        boolean markdownName="md".equals(ext)||"markdown".equals(ext);
        if(markdownName && ("text/plain".equals(type)||"text/x-markdown".equals(type)
                ||"application/markdown".equals(type)||"application/x-markdown".equals(type)))
            return "text/markdown";
        if(type==null || BINARY.equals(type) || "application/x-empty".equals(type)) {
            if("txt".equals(ext)) return "text/plain";
            if(markdownName) return "text/markdown";
            String known=cleanMime(byExtension);
            return known==null?BINARY:known;
        }
        return type;
    }

    static String cleanMime(String supplied) {
        if(supplied==null || supplied.length()>120) return null;
        String type=supplied.trim().toLowerCase(Locale.ROOT);
        int semicolon=type.indexOf(';');
        if(semicolon>=0) type=type.substring(0,semicolon).trim();
        return type.matches("[a-z0-9][a-z0-9.+_-]*/[a-z0-9][a-z0-9.+_-]*")?type:null;
    }

    static boolean fileMime(String type) {
        return type!=null && type.equals(cleanMime(type)) && !type.startsWith("vnd.android.cursor.")
                && !type.startsWith("inode/") && !"application/vnd.android.document/directory".equals(type);
    }

    static String receivedMime(String requested,String actual,String byExtension,String name) {
        // Some camera apps omit the MIME or use image/* / */*. Infer from the
        // provider or filename, but still reject known non-file MIME types.
        requested=cleanMime(requested);
        if((requested!=null&&!fileMime(requested))||(actual!=null&&!fileMime(actual)))return null;
        if(actual!=null&&!BINARY.equals(actual)&&!"application/x-empty".equals(actual))
            return mime(actual,byExtension,name);
        return mime(requested,byExtension,name);
    }

    static boolean markdown(String mime,String filename) {
        if("text/markdown".equals(mime)||"text/x-markdown".equals(mime)) return true;
        String ext=extension(filename);
        return "text/plain".equals(mime)&&("md".equals(ext)||"markdown".equals(ext));
    }

    static boolean canPreview(String mime,String filename) {
        return "text/plain".equals(mime)||markdown(mime,filename)||image(mime);
    }

    static boolean image(String mime) {
        if(mime==null)return false;
        switch(mime) {
            case "image/jpeg": case "image/png": case "image/webp": case "image/gif":
            case "image/bmp": case "image/x-ms-bmp": case "image/heic": case "image/heif": case "image/avif":
                return true;
            default:return false;
        }
    }

    static String defaultKey(String type,String filename) {
        if(markdown(type,filename)) return "text/markdown";
        // Never remember a single handler globally for unrelated, unidentified files.
        if(BINARY.equals(type)) {
            String ext=extension(filename);
            return ext.isEmpty()?null:BINARY+":"+ext;
        }
        return type;
    }

    static Preview readPreview(InputStream in) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream(8192);
        byte[] buffer=new byte[8192];
        while(out.size()<=PREVIEW_LIMIT) {
            if(Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Preview closed");
            int n=in.read(buffer,0,Math.min(buffer.length,PREVIEW_LIMIT+1-out.size()));
            if(n==-1) break;
            if(n==0) {
                int one=in.read();
                if(one<0) break;
                out.write(one);
            } else out.write(buffer,0,n);
        }
        byte[] b=out.toByteArray();
        boolean truncated=b.length>PREVIEW_LIMIT;
        int start=0, len=Math.min(b.length,PREVIEW_LIMIT);
        Charset encoding=StandardCharsets.UTF_8;
        if(len>=3 && (b[0]&255)==0xEF && (b[1]&255)==0xBB && (b[2]&255)==0xBF) start=3;
        else if(len>=2 && (b[0]&255)==0xFE && (b[1]&255)==0xFF) {
            start=2;encoding=StandardCharsets.UTF_16BE;
        } else if(len>=2 && (b[0]&255)==0xFF && (b[1]&255)==0xFE) {
            start=2;encoding=StandardCharsets.UTF_16LE;
        } else {
            for(int i=0;i<len;i++) if(b[i]==0) throw new IOException("Not a text file");
        }
        String value=new String(b,start,len-start,encoding);
        return new Preview(value,truncated);
    }

    static final class Preview {
        final String text;
        final boolean truncated;
        Preview(String text,boolean truncated) { this.text=text;this.truncated=truncated; }
    }
}
