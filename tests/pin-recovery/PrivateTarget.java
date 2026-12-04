package za.co.edgeswitch.recoveryfixture;
public final class PrivateTarget extends android.app.Activity {
 @Override protected void onCreate(android.os.Bundle state) {
  super.onCreate(state);
  if("fixture://private/Defrost".equals(getIntent().getDataString()))
   android.util.Log.i("EdgePinFixture","ExactPrivateDefrost");
  finish();
 }
}
