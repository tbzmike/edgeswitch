package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import java.util.Collections;
import java.util.List;

public final class ExtendedSearchInstrumentation extends Instrumentation {
    private static final String FIXTURE="za.co.edgeswitch.searchfixture";

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    @Override public void onStart() {
        Context c=getTargetContext().getApplicationContext();
        Bundle result=new Bundle();
        Tags tags=new Tags(c);
        String taggedContact=null;
        try {
            SidebarService.Catalog catalog=SidebarService.buildCatalog(c);
            SearchAction feature=null;
            for(SidebarService.Entry item:catalog.items) {
                if(item.key.equals("shortcut:"+FIXTURE+":private")) throw new AssertionError("private action listed");
                if(item.key.equals("shortcut:"+FIXTURE+":public")) feature=item.action;
            }
            require(feature!=null,"published shortcut not discovered");
            require(feature.open(c),"published shortcut not launched");
            Ui.prefs(c).edit().putBoolean(ContactSearch.OPT_IN,false).commit();
            require(ContactSearch.index(c,catalog.labels,new CancellationSignal())
                    .find("edgeprobe",Collections.emptyMap()).isEmpty(),"opt-out performed contact lookup");
            require(ContactSearch.permitted(c),"emulator test must grant READ_CONTACTS");
            Ui.prefs(c).edit().putBoolean(ContactSearch.OPT_IN,true).commit();
            ContactSearch.Index contactIndex=ContactSearch.index(c,catalog.labels,new CancellationSignal());
            List<ContactSearch.Result> rows=contactIndex.find("edge chat fixture edgeprobe",Collections.emptyMap());
            require(rows.size()==1,"expected one app-exposed chat result, got "+rows.size());
            SearchAction contact=rows.get(0).action;
            require(FIXTURE.equals(contact.packageName)&&contact.open(c),"chat contact did not launch its owning app");
            taggedContact=contact.key;
            tags.add(taggedContact,Collections.singletonList("device-only-test-tag"));
            List<ContactSearch.Result> tagged=contactIndex.find("tag device only test tag",
                    Tags.matchingContacts("tag device only test tag",tags.snapshot()));
            require(tagged.size()==1&&taggedContact.equals(tagged.get(0).action.key),"tag did not resolve the exact contact action");
            // Inspect the chosen-share payload without sending it anywhere.
            Intent chooser=ApkShareProvider.prepare(c,FIXTURE);
            Intent send=chooser.getParcelableExtra(Intent.EXTRA_INTENT);
            Uri uri=send.getParcelableExtra(Intent.EXTRA_STREAM);
            require("application/vnd.android.package-archive".equals(send.getType()),"fixture is a single APK");
            try(ParcelFileDescriptor descriptor=c.getContentResolver().openFileDescriptor(uri,"r")) {
                require(descriptor!=null&&descriptor.getStatSize()>0,"APK payload could not be opened");
            }
            result.putString("stream","\nExtended Android search checks passed: static/private shortcut, opt-in, scoped chat, contact tags and APK share.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            result.putString("stream","\n"+android.util.Log.getStackTraceString(failure)+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }finally{
            if(taggedContact!=null) tags.remove(taggedContact,"device-only-test-tag");
            Ui.prefs(c).edit().putBoolean(ContactSearch.OPT_IN,false).commit();
        }
    }
    private static void require(boolean condition,String description) {
        if(!condition) throw new AssertionError(description);
    }
}
