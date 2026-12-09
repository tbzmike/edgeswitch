package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;

public final class PickerDescriptionInstrumentation extends Instrumentation {
    private boolean enableMain;
    @Override public void onCreate(Bundle arguments){
        super.onCreate(arguments);
        enableMain=arguments!=null&&"yes".equals(arguments.getString("enableMain"));
        start();
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            String example="<meta property='og:description' content='Archiveproof tools &amp; offline documents.'>";
            String body=PickerStoreInfo.extract(example);
            if(!"Archiveproof tools & offline documents.".equals(body))
                throw new AssertionError("Failed to extract a store description");
            if(enableMain)Ui.prefs(getTargetContext()).edit().putBoolean(AppDescriptions.MAIN_SEARCH,true).commit();
            else if(Ui.prefs(getTargetContext()).getBoolean(AppDescriptions.MAIN_SEARCH,false))
                throw new AssertionError("Main-panel description matching is not off by default");
            AppDescriptions db=AppDescriptions.get(getTargetContext());
            db.save("za.co.edgeswitch.filehandler",body,"F-Droid");
            if(!body.equals(db.find("za.co.edgeswitch.filehandler")))
                throw new AssertionError("Description not saved in local index");
            result.putString("stream","PASS: seeded verified offline store description\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            result.putString("stream",failure.toString());
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
