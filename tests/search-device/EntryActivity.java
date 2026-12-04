package za.co.edgeswitch.searchfixture;

import android.app.Activity;
import android.content.ContentProviderOperation;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.CommonDataKinds.StructuredName;
import android.provider.ContactsContract.Data;
import android.provider.ContactsContract.RawContacts;
import android.widget.TextView;
import java.util.ArrayList;

public final class EntryActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        TextView note=new TextView(this);
        note.setText("Search fixture");
        setContentView(note);
        if(!getIntent().getBooleanExtra("seed",false)) return;
        new Thread(()->{
            String status;
            try {
                ArrayList<ContentProviderOperation> ops=new ArrayList<>();
                ops.add(ContentProviderOperation.newInsert(RawContacts.CONTENT_URI).build());
                ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI)
                        .withValueBackReference(Data.RAW_CONTACT_ID,0).withValue(Data.MIMETYPE,StructuredName.CONTENT_ITEM_TYPE)
                        .withValue(StructuredName.GIVEN_NAME,"EdgeProbe").withValue(StructuredName.FAMILY_NAME,"Testperson").build());
                ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI)
                        .withValueBackReference(Data.RAW_CONTACT_ID,0).withValue(Data.MIMETYPE,Phone.CONTENT_ITEM_TYPE)
                        .withValue(Phone.NUMBER,"+15550102030").build());
                ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI)
                        .withValueBackReference(Data.RAW_CONTACT_ID,0).withValue(Data.MIMETYPE,"vnd.android.cursor.item/vnd.za.co.edgeswitch.searchfixture.chat")
                        .withValue(Data.DATA1,"fixture-id").build());
                getContentResolver().applyBatch(ContactsContract.AUTHORITY,ops);
                status="SEARCH_FIXTURE_SEEDED";
            } catch(Exception error) { status="SEARCH_FIXTURE_ERROR:"+error; }
            android.util.Log.i("EdgeSearchFixture",status);
            String label=status;
            runOnUiThread(()->note.setText(label));
        }).start();
    }
}
