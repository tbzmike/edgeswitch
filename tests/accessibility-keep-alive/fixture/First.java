package za.co.edgeswitch.a11yfixture;
import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
public class First extends AccessibilityService {
 @Override protected void onServiceConnected(){super.onServiceConnected();android.util.Log.i("EdgeKeepAliveFixture","Bound "+getPackageName()+"/"+getClass().getName());}
 @Override public void onAccessibilityEvent(AccessibilityEvent e){}
 @Override public void onInterrupt(){}
}
