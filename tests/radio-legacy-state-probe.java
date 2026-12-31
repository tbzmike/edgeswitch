import android.os.IBinder;
import java.lang.reflect.Method;
/** Disposable emulator shell probe: integer state only, no cell identifiers. */
class LegacyRadioStateProbe {
 public static void main(String[] args) throws Exception {
  int sub=Integer.parseInt(args[0]);
  Class<?> sm=Class.forName("android.os.ServiceManager");
  IBinder b=(IBinder) sm.getMethod("getService",String.class).invoke(null,"phone");
  Class<?> type=Class.forName("com.android.internal.telephony.ITelephony");
  Object proxy=Class.forName(type.getName()+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,b);
  Class<?>[] sig={int.class,String.class,String.class};
  for(String n:new String[]{"getVoiceNetworkTypeForSubscriber","getDataNetworkTypeForSubscriber","getNetworkTypeForSubscriber"}){
   try{System.out.println(n+"="+type.getMethod(n,sig).invoke(proxy,sub,"com.android.shell",null));}
   catch(Exception e){System.out.println(n+"=UNAVAILABLE:"+e.getClass().getSimpleName());}
  }
 }
}
