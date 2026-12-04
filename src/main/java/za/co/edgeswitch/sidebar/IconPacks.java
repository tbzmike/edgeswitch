package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads installed apps' icon resources without loading their code. */
final class IconPacks {
    static final String PREF = "icon_pack";
    static final String[] ACTIONS = {
        "org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.anddoes.launcher.THEME",
        "com.teslacoilsw.launcher.THEME", "com.fede.launcher.THEME_ICONPACK",
        "com.gau.go.launcherex.theme", "com.actionlauncher.THEME", "com.tsf.shell.themes"
    };
    private static final int MAX_PARSE_EVENTS = 240_000;
    private static final int MAX_ASSET_BYTES = 5 * 1024 * 1024;

    private IconPacks() {}

    static String selected(Context c) { return Ui.prefs(c).getString(PREF,""); }

    static void choose(Activity activity) {
        final String selected = selected(activity);
        AlertDialog loading = new AlertDialog.Builder(activity)
                .setTitle("Icon pack").setMessage("Looking for installed icon packs…")
                .setNegativeButton("Cancel",null).create();
        loading.show();
        new Thread(() -> {
            final Map<String,String> packs = installed(activity.getApplicationContext());
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed() || !loading.isShowing()) return;
                loading.dismiss();
                List<String> keys = new ArrayList<>(packs.keySet());
                Collator sorter = Collator.getInstance();
                keys.sort((a,b) -> {
                    int cmp = sorter.compare(packs.get(a),packs.get(b));
                    return cmp == 0 ? a.compareTo(b) : cmp;
                });
                keys.add(0,"");
                if (!selected.isEmpty() && !packs.containsKey(selected)) {
                    keys.add(selected);
                    packs.put(selected,selected+" (unavailable)");
                }
                String[] names = new String[keys.size()];
                names[0] = "System icons";
                for (int i=1;i<names.length;i++) names[i] = packs.get(keys.get(i));
                AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
                        .setTitle(packs.isEmpty() ? "Icon pack — none installed" : "Icon pack")
                        .setSingleChoiceItems(names,keys.indexOf(selected),(d,which) -> {
                            if (which == 0) Ui.prefs(activity).edit().remove(PREF).apply();
                            else if (!keys.get(which).equals(selected))
                                Ui.prefs(activity).edit().putString(PREF,keys.get(which)).apply();
                            d.dismiss();
                        })
                        .setNegativeButton("Cancel",null);
                dialog.show();
            });
        },"EdgeSwitch icon packs").start();
    }

    private static Map<String,String> installed(Context c) {
        Map<String,String> labels = new LinkedHashMap<>();
        PackageManager pm = c.getPackageManager();
        for (String theme : ACTIONS) {
            discover(pm,new Intent(theme),labels);
            discover(pm,new Intent(Intent.ACTION_MAIN).addCategory(theme),labels);
        }
        return labels;
    }

    private static void discover(PackageManager pm, Intent probe, Map<String,String> out) {
        try {
            for (ResolveInfo info : pm.queryIntentActivities(probe,0)) {
                if (info.activityInfo == null) continue;
                String pkg = info.activityInfo.packageName;
                if (out.containsKey(pkg)) continue;
                try {
                    Resources res = pm.getResourcesForApplication(info.activityInfo.applicationInfo);
                    if (res.getIdentifier("appfilter","xml",pkg) == 0) {
                        try (InputStream asset = res.getAssets().open("appfilter.xml")) {
                            // Some established packs store the map as an asset instead.
                            if (asset.read() == -1) continue;
                        } catch (IOException unsupported) { continue; }
                    }
                    out.put(pkg,String.valueOf(info.activityInfo.applicationInfo.loadLabel(pm)));
                } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
                    // A candidate can disappear during discovery; keep looking.
                }
            }
        } catch (RuntimeException ignored) { /* Visibility or query unavailable. */ }
    }

    static Pack load(Context c, String pkg) {
        if (pkg.isEmpty()) return null;
        try {
            Resources res = c.getPackageManager().getResourcesForApplication(pkg);
            IconPackMapping mapping = new IconPackMapping();
            int id = res.getIdentifier("appfilter","xml",pkg);
            if (id != 0) {
                try (XmlResourceParser xml = res.getXml(id)) { read(xml,mapping); }
            } else {
                try (InputStream raw = res.getAssets().open("appfilter.xml");
                     InputStream bounded = new CappedInput(raw)) {
                    XmlPullParser xml = Xml.newPullParser();
                    xml.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
                    xml.setInput(bounded,null);
                    read(xml,mapping);
                }
            }
            return mapping.isEmpty() ? null : new Pack(pkg,res,mapping);
        } catch (Exception ignored) { return null; }
    }

    private static void read(XmlPullParser xml, IconPackMapping mapping) throws Exception {
        int events = 0;
        for (int t=xml.getEventType();t != XmlPullParser.END_DOCUMENT;t=xml.next()) {
            if (++events > MAX_PARSE_EVENTS || Thread.currentThread().isInterrupted())
                throw new IOException("Icon map exceeds budget or was interrupted.");
            if (t == XmlPullParser.START_TAG && "item".equals(xml.getName()))
                mapping.add(xml.getAttributeValue(null,"component"),xml.getAttributeValue(null,"drawable"));
        }
    }

    static final class Pack {
        private final String pkg;
        private final Resources resources;
        private final IconPackMapping mapping;
        private final LruCache<String,Integer> ids = new LruCache<>(128);
        private final LruCache<String,Drawable.ConstantState> states = new LruCache<>(64);

        Pack(String pkg, Resources resources, IconPackMapping mapping) {
            this.pkg=pkg; this.resources=resources; this.mapping=mapping;
        }

        Drawable resolve(String app, String cls) {
            String name = mapping.get(app,cls);
            if (name == null) return null;
            try {
                Drawable.ConstantState state = states.get(name);
                if (state != null) return state.newDrawable(resources).mutate();
                Integer id = ids.get(name);
                if (id == null) {
                    id=resources.getIdentifier(name,"drawable",pkg);
                    if (id == 0) id=resources.getIdentifier(name,"mipmap",pkg);
                    ids.put(name,id);
                }
                if (id == 0) return null;
                Drawable icon = resources.getDrawable(id,null);
                state=icon.getConstantState();
                if (state != null) states.put(name,state);
                return icon.mutate();
            } catch (RuntimeException unavailable) { return null; }
        }
    }

    private static final class CappedInput extends FilterInputStream {
        private int left = MAX_ASSET_BYTES;
        CappedInput(InputStream stream) { super(stream); }
        @Override public int read() throws IOException {
            if (left <= 0) throw new IOException("Icon map too large");
            int value = super.read();
            if (value >= 0) left--;
            return value;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (left <= 0) throw new IOException("Icon map too large");
            int n = super.read(b,off,Math.min(left,len));
            if (n > 0) left-=n;
            return n;
        }
    }
}
