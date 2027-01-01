package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.OperationCanceledException;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.CommonDataKinds.StructuredName;
import android.provider.ContactsContract.Data;
import android.provider.ContactsContract.RawContacts;
import android.os.SystemClock;
import java.util.Collections;
import java.util.List;

/** Disposable-device fixture, changes only its own test contacts. */
public final class ContactIndexDeviceTest extends Instrumentation {
    private Context target;
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        target=getTargetContext();
        UiAutomation system=getUiAutomation();
        Bundle result=new Bundle();
        Uri first=null,second=null;
        boolean oldOptIn=Ui.prefs(target).getBoolean(ContactSearch.OPT_IN,false);
        int code=Activity.RESULT_CANCELED;
        try {
            system.adoptShellPermissionIdentity(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS);
            Ui.prefs(target).edit().putBoolean(ContactSearch.OPT_IN,true).commit();
            require(ContactSearch.allowed(target),"Run with READ_CONTACTS available");
            String firstName="Edgeswitch Test Walvis";
            String secondName="Edgeswitch Test Sedge";
            first=makeContact(firstName,"+1 202 555 0176");
            ContactSearch.Index snapshot=awaitIndex(firstName);
            require(!snapshot.find("2025550176",Collections.emptyMap()).isEmpty(),"Phone did not match in cached index");
            SearchAction contact=snapshot.find(SearchRank.key(firstName),Collections.emptyMap()).get(0).action;
            String captured=contact.key;
            ResultAvatars.Picture photo=ResultAvatars.load(target,contact);
            long photoUntil=SystemClock.elapsedRealtime()+10000;
            while(photo.bitmap==null&&SystemClock.elapsedRealtime()<photoUntil){
                SystemClock.sleep(200);photo=ResultAvatars.load(target,contact);
            }
            require(photo.bitmap!=null,"Contact artwork was not read from the actual Android Contacts provider");
            int pixel=photo.bitmap.getPixel(64,64);
            require(android.graphics.Color.blue(pixel)>150&&android.graphics.Color.red(pixel)<100,
                    "Incorrect contact photo pixels: "+Integer.toHexString(pixel));
            Ui.prefs(target).edit().putBoolean(ContactSearch.OPT_IN,false).commit();
            require(ResultAvatars.load(target,contact).bitmap==null,"Contact artwork was loaded after user opted out");
            Ui.prefs(target).edit().putBoolean(ContactSearch.OPT_IN,true).commit();
            require(!snapshot.find("tag fixture",Collections.singletonMap(captured,0)).isEmpty(),"Tag was not matched in memory");
            require(snapshot.recent(Collections.singletonList(captured)).size()==1,"Recent could not resolve saved action from index");
            second=makeContact(secondName,"+1 202 555 0194");
            require(snapshot.find(SearchRank.key(secondName),Collections.emptyMap()).isEmpty(),"Old snapshot unexpectedly queried provider");
            ContactSearch.Index refreshed=awaitIndex(secondName);
            require(!refreshed.find("2025550194",Collections.emptyMap()).isEmpty(),"Second phone was not indexed on refresh");
            CancellationSignal canceled=new CancellationSignal();
            canceled.cancel();
            try {
                ContactSearch.index(target,Collections.emptyMap(),canceled);
                throw new AssertionError("Canceled refresh completed");
            } catch(OperationCanceledException expected) {}
            result.putString("stream","\nPASS: Android Contacts provider → manual immutable RAM snapshot; phone, contact tags, contact thumbnail (opt-in only) and Recents; fresh contact visible on next index only; cancellation.\n");
            code=Activity.RESULT_OK;
        } catch(Throwable error) {
            result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(error));
        } finally {
            try {
                if(first!=null) target.getContentResolver().delete(first,null,null);
                if(second!=null) target.getContentResolver().delete(second,null,null);
            } finally {
                Ui.prefs(target).edit().putBoolean(ContactSearch.OPT_IN,oldOptIn).commit();
                system.dropShellPermissionIdentity();
            }
        }
        finish(code,result);
    }

    private ContactSearch.Index awaitIndex(String name) {
        long end=SystemClock.elapsedRealtime()+15000;
        do {
            ContactSearch.Index proof=ContactSearch.index(target,Collections.emptyMap(),new CancellationSignal());
            boolean exact=false;
            for(ContactSearch.Result item:proof.find(SearchRank.key(name),Collections.emptyMap()))
                if(item.action.label.equals(name)) {exact=true;break;}
            if(exact) return proof;
            SystemClock.sleep(200);
        } while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("Test contact did not reach index");
    }

    private Uri makeContact(String name,String number) {
        Uri raw=target.getContentResolver().insert(RawContacts.CONTENT_URI,new ContentValues());
        require(raw!=null,"Could not insert fixture raw contact");
        boolean ok=false;
        try {
            long rawId=ContentUris.parseId(raw);
            addData(rawId,StructuredName.CONTENT_ITEM_TYPE,StructuredName.DISPLAY_NAME,name);
            addData(rawId,Phone.CONTENT_ITEM_TYPE,Phone.NUMBER,number);
            // A generated fixture contact picture, never real address-book data.
            ContentValues photo=new ContentValues();
            photo.put(Data.RAW_CONTACT_ID,rawId);
            photo.put(Data.MIMETYPE,android.provider.ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE);
            android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(96,96,android.graphics.Bitmap.Config.ARGB_8888);
            b.eraseColor(0xff2457e7);
            java.io.ByteArrayOutputStream png=new java.io.ByteArrayOutputStream();
            b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,png);b.recycle();
            photo.put(android.provider.ContactsContract.CommonDataKinds.Photo.PHOTO,png.toByteArray());
            require(target.getContentResolver().insert(Data.CONTENT_URI,photo)!=null,"Could not insert fixture contact picture");
            ok=true;
            return raw;
        } finally {
            if(!ok) target.getContentResolver().delete(raw,null,null);
        }
    }
    private void addData(long rawId,String mime,String field,String value) {
        ContentValues row=new ContentValues();
        row.put(Data.RAW_CONTACT_ID,rawId);
        row.put(Data.MIMETYPE,mime);
        row.put(field,value);
        require(target.getContentResolver().insert(Data.CONTENT_URI,row)!=null,"Could not insert fixture "+mime);
    }
    private static void require(boolean pass,String why) {if(!pass) throw new AssertionError(why);}
}
