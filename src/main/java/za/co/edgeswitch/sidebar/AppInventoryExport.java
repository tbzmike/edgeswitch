package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Explicit export to a user-selected document, never a background collection or upload. */
final class AppInventoryExport {
    private AppInventoryExport() {}

    private static final class Row {
        final String label,pkg,version;
        final long code;
        final boolean system,disabled;
        Row(String label,String pkg,String version,long code,boolean system,boolean disabled){
            this.label=label;this.pkg=pkg;this.version=version;this.code=code;this.system=system;this.disabled=disabled;
        }
    }

    static int save(Context context,Uri destination) throws IOException {
        if(destination==null||!"content".equals(destination.getScheme()))throw new IOException("Missing document");
        PackageManager pm=context.getPackageManager();
        List<Row> rows=new ArrayList<>();
        for(PackageInfo pkg:pm.getInstalledPackages(PackageManager.MATCH_DISABLED_COMPONENTS
                |PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS)){
            ApplicationInfo app=pkg.applicationInfo;
            if(app==null||pkg.packageName==null||(app.flags&ApplicationInfo.FLAG_INSTALLED)==0)continue;
            try{
                CharSequence display=app.loadLabel(pm);
                String label=display==null?pkg.packageName:display.toString();
                boolean disabled=AppLaunch.isDisabled(pm,app);
                boolean system=(app.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0;
                rows.add(new Row(clean(label),pkg.packageName,clean(pkg.versionName),pkg.getLongVersionCode(),system,disabled));
            }catch(RuntimeException ignored){/* An application may disappear during export. */}
        }
        rows.sort(Comparator.comparing((Row row)->row.system)
                .thenComparing(row->row.label,String.CASE_INSENSITIVE_ORDER).thenComparing(row->row.pkg));
        try(OutputStream out=context.getContentResolver().openOutputStream(destination,"wt")){
            if(out==null)throw new IOException("Document unavailable");
            write(out,"EdgeSwitch installed app inventory\nApp name\tPackage name\tVersion\tVersion code\tApp type\tPackage state\n");
            for(Row row:rows)write(out,row.label+"\t"+row.pkg+"\t"+row.version+"\t"+row.code+"\t"
                    +(row.system?"System":"User")+"\t"+(row.disabled?"Disabled/frozen":"Enabled")+"\n");
        }
        return rows.size();
    }
    private static void write(OutputStream out,String line)throws IOException {
        out.write(line.getBytes(StandardCharsets.UTF_8));
    }
    private static String clean(String value){
        if(value==null)return "";
        String text=value.replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();
        return text.length()<=180?text:text.substring(0,180);
    }
}
