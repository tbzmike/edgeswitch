package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.CancellationSignal;

/** Process-local snapshot. Refreshed only from an open panel or an explicit settings action. */
final class ManualData {
    private ManualData() {}
    static final class Snapshot {
        final SidebarService.Catalog catalog;
        final ContactSearch.Index contacts;
        final String iconKey;
        final IconPacks.Pack icons;
        final boolean contactIssue;
        Snapshot(SidebarService.Catalog catalog,ContactSearch.Index contacts,String iconKey,IconPacks.Pack icons) {
            this(catalog,contacts,iconKey,icons,false);
        }
        Snapshot(SidebarService.Catalog catalog,ContactSearch.Index contacts,String iconKey,
                 IconPacks.Pack icons,boolean contactIssue) {
            this.catalog=catalog;this.contacts=contacts;this.iconKey=iconKey;this.icons=icons;
            this.contactIssue=contactIssue;
        }
    }
    static volatile Snapshot current=new Snapshot(null,ContactSearch.Index.EMPTY,"",null);
    private static int requested;
    // UI owns writes. Reads never launch background work.
    static int reserve() {return ++requested;}
    static boolean isCurrentRevision(int revision){return revision==requested;}
    static void commit(Context c,int revision,Snapshot snapshot) {
        commit(c,revision,snapshot,false);
    }
    static void commit(Context c,int revision,Snapshot snapshot,boolean saveSearchIndex) {
        if(revision!=requested) return;
        if(saveSearchIndex && snapshot.catalog!=null && snapshot.catalog.searchIndexUpdated) {
            AppFeatureSearch.commit(c,snapshot.catalog.appFeatures);
            SystemPages.commit(c,snapshot.catalog.deepSettings);
        }
        current=ContactSearch.allowed(c)?snapshot:
                new Snapshot(snapshot.catalog,ContactSearch.Index.EMPTY,snapshot.iconKey,snapshot.icons);
    }
    static void releaseSnapshot() {
        SavedShortcuts.clearReadCache();
        current=new Snapshot(null,ContactSearch.Index.EMPTY,"",null);
    }

    static void clearContacts() {
        Snapshot prior=current;
        if(prior.contacts!=ContactSearch.Index.EMPTY)
            current=new Snapshot(prior.catalog,ContactSearch.Index.EMPTY,prior.iconKey,prior.icons);
    }

    static boolean interactive(Context context) {
        android.os.PowerManager power=context.getSystemService(android.os.PowerManager.class);
        return power!=null&&power.isInteractive();
    }

    static Snapshot refreshShortcuts(Context c,Snapshot previous,CancellationSignal cancel){
        cancel.throwIfCanceled();
        SidebarService.Catalog catalog=SidebarService.refreshShortcutCatalog(c,previous.catalog,cancel);
        cancel.throwIfCanceled();
        return new Snapshot(catalog,previous.contacts,previous.iconKey,previous.icons,previous.contactIssue);
    }

    static Snapshot collect(Context c,boolean full,CancellationSignal cancel) {
        cancel.throwIfCanceled();
        SidebarService.Catalog catalog=SidebarService.buildCatalog(c,full,cancel);
        cancel.throwIfCanceled();
        if(full)try{LinkSupportIndex.refresh(c,cancel);}
        catch(android.os.OperationCanceledException stop){throw stop;}
        catch(RuntimeException unavailable){
            android.util.Log.w("EdgeSwitch","App link inventory refresh unavailable");
        }
        cancel.throwIfCanceled();
        ContactSearch.Index contacts=ContactSearch.Index.EMPTY;
        boolean contactIssue=false;
        if(full&&ContactSearch.allowed(c)) {
            try {contacts=ContactSearch.index(c,catalog.labels,cancel);}
            catch(android.os.OperationCanceledException interrupted) {throw interrupted;}
            catch(RuntimeException unavailable) {contactIssue=ContactSearch.allowed(c);}
        }
        cancel.throwIfCanceled();
        String choice=IconPacks.selected(c);
        IconPacks.Pack pack=IconPacks.load(c,choice);
        cancel.throwIfCanceled();
        return new Snapshot(catalog,contacts,choice,pack,contactIssue);
    }
}
