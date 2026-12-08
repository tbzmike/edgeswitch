package za.co.edgeswitch.sidebar;

import java.util.Locale;

/** Labels describe Android's declared handler, never an inferred feature from a store listing. */
final class PickerMatch {
    private PickerMatch() {}
    static int specificity(String declaration,String actual) {
        if(declaration==null||actual==null)return 0;
        String d=declaration.toLowerCase(Locale.ROOT), a=actual.toLowerCase(Locale.ROOT);
        // IntentFilter stores e.g. "video/*" internally as "video".
        if(!d.contains("/"))d+="/*";
        if(d.equals("*/*"))return 1;
        int slash=a.indexOf('/');
        if(slash<1 || a.equals("*/*"))return 0;
        if(d.equals(a)&&!a.endsWith("/*"))return 3;
        return d.equals(a.substring(0,slash)+"/*")?2:0;
    }

    static boolean link(String value) {
        if(value==null)return false;
        return value.trim().matches("(?i)https?://[^\\s<>]+");
    }

    static String content(String mime,boolean link) {
        if(link)return "link as text";
        if(mime==null)return "unknown file type";
        switch(mime){
            case "text/plain":return "plain text";
            case "text/markdown":return "Markdown document";
            case "application/pdf":return "PDF document";
            case "application/msword":
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document":return "Word document";
            case "application/vnd.ms-excel":
            case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet":return "Excel spreadsheet";
            case "application/vnd.ms-powerpoint":
            case "application/vnd.openxmlformats-officedocument.presentationml.presentation":return "PowerPoint presentation";
            case "image/jpeg":return "JPEG image";
            case "image/png":return "PNG image";
            case "image/webp":return "WebP image";
            case "video/mp4":return "MP4 video";
            case "audio/mpeg":return "MP3 audio";
            case "text/csv":return "CSV spreadsheet";
            case "application/zip":return "ZIP archive";
            case "application/octet-stream":return "unidentified file";
            case "*/*":return "mixed or unknown types";
        }
        if(mime.startsWith("image/"))return "image ("+mime+")";
        if(mime.startsWith("audio/"))return "audio ("+mime+")";
        if(mime.startsWith("video/"))return "video ("+mime+")";
        return mime;
    }

    static String explanation(boolean share,String mime,boolean link,int match) {
        if(match<2)return "Broad match only · not verified for "+content(mime,link);
        return (share?"Receives: ":"Opens: ")+content(mime,link)
                +(match==3?" · declared by app":" · format family declared");
    }
}
