package za.co.edgeswitch.a11yfixture;
import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
public class First extends AccessibilityService {
 static volatile First connected;
 @Override protected void onServiceConnected(){super.onServiceConnected();connected=this;android.util.Log.i("EdgeKeepAliveFixture","Bound "+getPackageName()+"/"+getClass().getName());}
 @Override public boolean onUnbind(android.content.Intent i){if(connected==this)connected=null;return super.onUnbind(i);}
 @Override public void onAccessibilityEvent(AccessibilityEvent e){}
 @Override public void onInterrupt(){}
}
