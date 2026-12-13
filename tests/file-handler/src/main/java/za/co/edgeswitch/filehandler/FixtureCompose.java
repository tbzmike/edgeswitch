package za.co.edgeswitch.filehandler;
public final class FixtureCompose extends android.app.Activity {
    @Override protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        android.content.Intent i=getIntent();
        android.widget.TextView view=new android.widget.TextView(this);
        view.setPadding(24,140,24,24);
        boolean clean=i.getClipData()==null&&!i.hasExtra(android.content.Intent.EXTRA_STREAM)
            &&!i.hasExtra("untrusted")&&"android.intent.action.SENDTO".equals(i.getAction());
        view.setText((clean?"COMPOSE_OK ":"COMPOSE_UNSAFE ")+i.getDataString()
            +" | "+i.getStringExtra(android.content.Intent.EXTRA_SUBJECT));
        setContentView(view);
    }
}
