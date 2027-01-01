package za.co.edgeswitch.filehandler;
public final class FixtureOpenWeb extends android.app.Activity {
    @Override protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        android.widget.TextView view=new android.widget.TextView(this);
        view.setPadding(24,140,24,24);
        view.setText("WEB_OPEN_OK "+getIntent().getDataString()+"\nBROWSABLE="+getIntent().hasCategory(android.content.Intent.CATEGORY_BROWSABLE)+"\nSCOPED="+(getIntent().getPackage()!=null));
        setContentView(view);
    }
}
