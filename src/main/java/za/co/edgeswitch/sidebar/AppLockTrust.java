package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.app.KeyguardManager;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.SupplicantState;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Optional trust, never a biometric or credential grant. It is local-only and fail-locked. */
final class AppLockTrust {
    private static final String FILE="private_app_lock_trust", RECORD="sealed", ON="enabled", KEY_ALIAS="edgeswitch_applock_trust_v1";
    private static final int MAX_RULES=20;
    private static final byte[] AAD="EdgeSwitch App Lock trust record v1".getBytes(StandardCharsets.UTF_8);
    private static volatile Cached cached;
    private static volatile Monitor activeMonitor;
    private AppLockTrust(){}

    static final class Place {
        final double lat,lon; final int radius;
        Place(double lat,double lon,int radius){this.lat=lat;this.lon=lon;this.radius=radius;}
        boolean valid(){return AppLockTrustPolicy.validCoordinates(lat,lon)&&radius>=AppLockTrustPolicy.MIN_RADIUS_M&&radius<=AppLockTrustPolicy.MAX_RADIUS_M;}
    }
    static final class Rules {
        final Set<String> wifi;
        final Map<String,String> bluetooth;
        final Place place;
        Rules(Set<String> wifi,Map<String,String> bluetooth,Place place){
            this.wifi=Collections.unmodifiableSet(new LinkedHashSet<>(wifi));
            this.bluetooth=Collections.unmodifiableMap(new LinkedHashMap<>(bluetooth));
            this.place=place;
        }
        static Rules empty(){return new Rules(Collections.emptySet(),Collections.emptyMap(),null);}
        boolean nonempty(){return !wifi.isEmpty()||!bluetooth.isEmpty()||place!=null;}
    }
    private static final class Cached {
        final String token; final Rules rules;
        Cached(String token,Rules rules){this.token=token;this.rules=rules;}
    }
    static SharedPreferences prefs(Context c){return c.getApplicationContext().getSharedPreferences(FILE,Context.MODE_PRIVATE);}
    static boolean enabled(Context c){try{return prefs(c).getBoolean(ON,false)&&prefs(c).contains(RECORD);}catch(RuntimeException invalid){return false;}}
    static boolean secure(Context c){
        try {
            KeyguardManager k=c.getSystemService(KeyguardManager.class);
            PowerManager p=c.getSystemService(PowerManager.class);
            return k!=null&&p!=null&&AppLockTrustPolicy.eligibleDevice(k.isDeviceSecure(),k.isDeviceLocked(),p.isInteractive());
        } catch(RuntimeException unavailable){return false;}
    }
    private static SecretKey key(boolean create)throws Exception{
        KeyStore s=KeyStore.getInstance("AndroidKeyStore");s.load(null);
        if(s.containsAlias(KEY_ALIAS))return (SecretKey)s.getKey(KEY_ALIAS,null);
        if(!create)return null;
        KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setUnlockedDeviceRequired(true).build());
        return g.generateKey();
    }
    static synchronized Rules rules(Context c){
        if(!secure(c))return Rules.empty();
        String token;try{token=prefs(c).getString(RECORD,null);}catch(RuntimeException invalid){return Rules.empty();}
        if(token==null)return Rules.empty();
        Cached current=cached;
        if(current!=null&&token.equals(current.token))return current.rules;
        try{
            String[] bits=token.split("\\.",-1);
            if(bits.length!=2||token.length()>65536)return Rules.empty();
            SecretKey k=key(false);if(k==null)return Rules.empty();
            byte[] iv=Base64.decode(bits[0],Base64.NO_WRAP);
            if(iv.length!=12)return Rules.empty();
            Cipher d=Cipher.getInstance("AES/GCM/NoPadding");
            d.init(Cipher.DECRYPT_MODE,k,new GCMParameterSpec(128,iv));d.updateAAD(AAD);
            JSONObject data=new JSONObject(new String(d.doFinal(Base64.decode(bits[1],Base64.NO_WRAP)),StandardCharsets.UTF_8));
            LinkedHashSet<String>w=new LinkedHashSet<>();LinkedHashMap<String,String>b=new LinkedHashMap<>();
            JSONArray ws=data.optJSONArray("w"),bs=data.optJSONArray("b");
            if(ws!=null)for(int i=0;i<Math.min(MAX_RULES,ws.length());i++){String x=ws.optString(i,"");if(x.length()>0&&x.length()<200)w.add(x);}
            if(bs!=null)for(int i=0;i<Math.min(MAX_RULES,bs.length());i++){
                JSONObject item=bs.optJSONObject(i);if(item==null)continue;
                String a=AppLockTrustPolicy.address(item.optString("address",""));String label=item.optString("label","Device");
                if(a!=null)b.put(a,label.length()>100?label.substring(0,100):label);
            }
            Place p=null;JSONObject ps=data.optJSONObject("p");
            if(ps!=null){Place candidate=new Place(ps.optDouble("lat"),ps.optDouble("lon"),ps.optInt("radius"));if(candidate.valid())p=candidate;}
            Rules result=new Rules(w,b,p);cached=new Cached(token,result);return result;
        }catch(Exception invalid){cached=null;return Rules.empty();}
    }
    /** Caller must already have passed native owner authentication. The Activity is non-exported. */
    static synchronized boolean save(Context c,boolean on,Rules rules){
        if(!secure(c)||rules.wifi.size()>MAX_RULES||rules.bluetooth.size()>MAX_RULES||rules.place!=null&&!rules.place.valid())return false;
        try{
            JSONObject o=new JSONObject();JSONArray w=new JSONArray(),b=new JSONArray();
            for(String id:rules.wifi)w.put(id);
            for(Map.Entry<String,String> e:rules.bluetooth.entrySet()){
                JSONObject item=new JSONObject();item.put("address",e.getKey());item.put("label",e.getValue());b.put(item);
            }
            o.put("w",w);o.put("b",b);
            if(rules.place!=null){JSONObject p=new JSONObject();p.put("lat",rules.place.lat);p.put("lon",rules.place.lon);p.put("radius",rules.place.radius);o.put("p",p);}
            Cipher encrypt=Cipher.getInstance("AES/GCM/NoPadding");encrypt.init(Cipher.ENCRYPT_MODE,key(true));encrypt.updateAAD(AAD);
            String record=Base64.encodeToString(encrypt.getIV(),Base64.NO_WRAP)+"."+Base64.encodeToString(encrypt.doFinal(o.toString().getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
            boolean ok=prefs(c).edit().putBoolean(ON,on&&rules.nonempty()).putString(RECORD,record).commit();
            cached=ok?new Cached(record,rules):null;return ok;
        }catch(Exception unavailable){cached=null;return false;}
    }
    static synchronized boolean clear(Context c){
        if(!secure(c))return false;cached=null;
        boolean ok=prefs(c).edit().clear().commit();
        if(ok)try{KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);ks.deleteEntry(KEY_ALIAS);}catch(Exception ignored){}
        return ok;
    }
    static boolean locationPermitted(Context c){
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    static boolean btPermitted(Context c){
        return Build.VERSION.SDK_INT<31||c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;
    }
    @SuppressWarnings("deprecation") static String connectedWifi(Context c){
        if(Build.VERSION.SDK_INT<31||!locationPermitted(c))return null;
        try{
            LocationManager lm=c.getSystemService(LocationManager.class);
            if(lm==null||!lm.isLocationEnabled())return null;
            ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
            WifiManager wm=c.getApplicationContext().getSystemService(WifiManager.class);
            if(cm==null||wm==null||!wm.isWifiEnabled())return null;
            Network network=cm.getActiveNetwork();NetworkCapabilities cap=network==null?null:cm.getNetworkCapabilities(network);
            if(cap==null||!cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                    ||!cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))return null;
            WifiInfo i=wm.getConnectionInfo();
            if(i==null||i.getNetworkId()<0||i.getSupplicantState()!=SupplicantState.COMPLETED)return null;
            if(cap.getTransportInfo() instanceof WifiInfo){
                int id=((WifiInfo)cap.getTransportInfo()).getNetworkId();
                if(id>=0&&id!=i.getNetworkId())return null;
            }
            int type=i.getCurrentSecurityType();
            boolean auth=type==WifiInfo.SECURITY_TYPE_PSK||type==WifiInfo.SECURITY_TYPE_SAE
                    ||type==WifiInfo.SECURITY_TYPE_EAP||type==WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE
                    ||type==WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT;
            return AppLockTrustPolicy.wifiIdentity(i.getSSID(),i.getBSSID(),type,auth,true,true);
        }catch(RuntimeException unavailable){return null;}
    }
    static BluetoothAdapter adapter(Context c){
        if(!btPermitted(c))return null;
        try{BluetoothManager m=c.getSystemService(BluetoothManager.class);return m==null?null:m.getAdapter();}
        catch(RuntimeException unavailable){return null;}
    }
    static Map<String,String> bonded(Context c){
        LinkedHashMap<String,String> found=new LinkedHashMap<>();
        try{
            BluetoothAdapter a=adapter(c);if(a==null)return found;
            List<BluetoothDevice> devices=new ArrayList<>(a.getBondedDevices());
            for(BluetoothDevice d:devices){
                if(d.getBondState()!=BluetoothDevice.BOND_BONDED)continue;
                String id=AppLockTrustPolicy.address(d.getAddress()),label=d.getName();
                if(id!=null)found.put(id,label==null||label.isEmpty()?"Bluetooth device":label.substring(0,Math.min(100,label.length())));
            }
        }catch(RuntimeException unavailable){found.clear();}
        return found;
    }
    @SuppressWarnings("deprecation") static Location validLocation(Location l){
        if(l==null||!l.hasAccuracy()||!AppLockTrustPolicy.validCoordinates(l.getLatitude(),l.getLongitude()))return null;
        boolean mock=Build.VERSION.SDK_INT>=31?l.isMock():l.isFromMockProvider();
        long fixMs=l.getElapsedRealtimeNanos()/1_000_000L;
        return AppLockTrustPolicy.validFix(SystemClock.elapsedRealtime(),fixMs,l.getAccuracy(),mock)?l:null;
    }
    /** Cached platform location only. No new location requests from a service. */
    static Location currentCachedLocation(Context c){
        if(!locationPermitted(c))return null;
        try{
            LocationManager m=c.getSystemService(LocationManager.class);if(m==null||!m.isLocationEnabled())return null;
            Location newest=null;
            for(String provider:m.getProviders(true)){
                if(!LocationManager.GPS_PROVIDER.equals(provider)&&!LocationManager.NETWORK_PROVIDER.equals(provider)&&!LocationManager.PASSIVE_PROVIDER.equals(provider)&&!"fused".equals(provider))continue;
                Location l=validLocation(m.getLastKnownLocation(provider));
                if(l!=null&&(newest==null||l.getElapsedRealtimeNanos()>newest.getElapsedRealtimeNanos()))newest=l;
            }
            return newest;
        }catch(RuntimeException unavailable){return null;}
    }
    static boolean trusted(Context c){
        if(!enabled(c)||!secure(c))return false;
        Rules r=rules(c);
        Monitor m=activeMonitor;
        if(m==null||!m.running)return false;
        if(m.networkRegistered&&!r.wifi.isEmpty()){
            String net=connectedWifi(c);if(net!=null&&r.wifi.contains(net))return true;
        }
        if(!r.bluetooth.isEmpty()&&m.connectedBond(r.bluetooth.keySet()))return true;
        // Location proof must expire even if an Activity remains open; without an active monitor
        // the trust decision fails closed. A successful result arms one deadline, never a poller.
        if(r.place!=null){
            Location l=currentCachedLocation(c);
            if(l!=null){
                float[] distance=new float[1];Location.distanceBetween(l.getLatitude(),l.getLongitude(),r.place.lat,r.place.lon,distance);
                if(AppLockTrustPolicy.inside(distance[0],l.getAccuracy(),r.place.radius)){
                    m.expireLocationAt(l.getElapsedRealtimeNanos()/1_000_000L+AppLockTrustPolicy.MAX_FIX_AGE_MS);
                    return true;
                }
            }
        }
        return false;
    }

    /** Runs only for active App Lock rules. Registers callbacks, never scans or polls. */
    static final class Monitor {
        final Context c;
        final Runnable changed;
        final Handler main=new Handler(Looper.getMainLooper());
        volatile BluetoothProfile a2dp,headset;
        private BluetoothAdapter profileAdapter;
        private volatile boolean running,networkRegistered,registered;
        private boolean profileStarted;
        private volatile int receiverMask;
        private int generation;
        private final Runnable notify=()->{if(running)signalChanged();};
        private final Runnable locationExpired=()->{expiry=-1;if(running)signalChanged();};
        private long expiry=-1;
        private final SharedPreferences.OnSharedPreferenceChangeListener prefListener=(p,k)->{
            if(Looper.myLooper()==Looper.getMainLooper())refresh();else main.post(this::refresh);
        };
        private final ConnectivityManager.NetworkCallback network=makeNetworkCallback();
        private ConnectivityManager.NetworkCallback makeNetworkCallback(){
            if(Build.VERSION.SDK_INT>=31)return new ConnectivityManager.NetworkCallback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO){
                @Override public void onAvailable(Network n){signal();}
                @Override public void onLost(Network n){signal();}
                @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities caps){signal();}
            };
            return new ConnectivityManager.NetworkCallback(){
                @Override public void onAvailable(Network n){signal();}
                @Override public void onLost(Network n){signal();}
                @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities caps){signal();}
            };
        }
        private final BroadcastReceiver radio=new BroadcastReceiver(){
            @Override public void onReceive(Context ctx,Intent intent){
                if(!running||intent==null)return;
                String a=intent.getAction();
                if(Intent.ACTION_USER_PRESENT.equals(a)){refresh();return;}
                if(BluetoothAdapter.ACTION_STATE_CHANGED.equals(a)){
                    stopProfiles();if(enabled(c)&&!rules(c).bluetooth.isEmpty())startProfiles();
                }
                if(Intent.ACTION_SCREEN_OFF.equals(a)){
                    cached=null;main.removeCallbacks(locationExpired);expiry=-1;
                    stopProfiles();setWifiMonitoring(false);setReceiverMask(enabled(c)?1:0);
                }
                signal(); // recheck actual current state, never trust a broadcast payload.
            }
        };
        Monitor(Context context,Runnable changed){this.c=context.getApplicationContext();this.changed=changed;}
        void start(){
            if(running)return;
            Monitor prior=activeMonitor;if(prior!=null&&prior!=this)prior.stop();
            running=true;activeMonitor=this;
            prefs(c).registerOnSharedPreferenceChangeListener(prefListener);refresh();
        }
        private void signalChanged(){changed.run();}
        private void signal(){main.removeCallbacks(notify);main.post(notify);}
        private void setReceiverMask(int mask){
            if(mask==receiverMask&&(mask==0||registered))return;
            if(registered)try{c.unregisterReceiver(radio);}catch(RuntimeException ignored){}
            registered=false;receiverMask=0;
            if(mask==0)return;
            IntentFilter f=new IntentFilter();
            f.addAction(Intent.ACTION_SCREEN_OFF);f.addAction(Intent.ACTION_USER_PRESENT);
            if((mask&(2|8))!=0)f.addAction(LocationManager.MODE_CHANGED_ACTION);
            if((mask&2)!=0)f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
            if((mask&4)!=0){
                f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
                f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
                f.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);f.addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
            }
            try{
                if(Build.VERSION.SDK_INT>=33)c.registerReceiver(radio,f,Context.RECEIVER_EXPORTED);else c.registerReceiver(radio,f);
                registered=true;receiverMask=mask;
            }catch(RuntimeException ignored){}
        }
        private void setWifiMonitoring(boolean wanted){
            ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
            if(wanted&&!networkRegistered&&cm!=null){
                try{cm.registerDefaultNetworkCallback(network);networkRegistered=true;}catch(RuntimeException ignored){}
            }else if(!wanted&&networkRegistered){
                if(cm!=null)try{cm.unregisterNetworkCallback(network);}catch(RuntimeException ignored){}
                networkRegistered=false;
            }
        }
        private void refresh(){
            if(!running)return;
            boolean on=enabled(c);
            // rules() returns empty when not securely unlocked and interactive. Keep only
            // the unlock/screen receiver in that state; no radio/profile bindings when idle.
            Rules r=on?rules(c):Rules.empty();
            setReceiverMask(on?(1|(!r.wifi.isEmpty()?2:0)|(!r.bluetooth.isEmpty()?4:0)|(r.place!=null?8:0)):0);
            setWifiMonitoring(registered&&Build.VERSION.SDK_INT>=31&&locationPermitted(c)&&!r.wifi.isEmpty());
            if(registered&&!r.bluetooth.isEmpty())startProfiles();else stopProfiles();
            if(r.place==null){main.removeCallbacks(locationExpired);expiry=-1;}
            signal();
        }
        private void startProfiles(){
            if(profileStarted||!running)return;
            BluetoothAdapter a=adapter(c);
            try{if(a==null||!a.isEnabled())return;}catch(RuntimeException unavailable){return;}
            profileAdapter=a;profileStarted=true;final int gen=++generation;
            BluetoothProfile.ServiceListener listener=new BluetoothProfile.ServiceListener(){
                @Override public void onServiceConnected(int profile,BluetoothProfile proxy){
                    if(!running||gen!=generation){try{a.closeProfileProxy(profile,proxy);}catch(RuntimeException ignored){}return;}
                    if(profile==BluetoothProfile.A2DP)a2dp=proxy;else if(profile==BluetoothProfile.HEADSET)headset=proxy;
                    signal();
                }
                @Override public void onServiceDisconnected(int profile){
                    if(!running||gen!=generation)return;
                    if(profile==BluetoothProfile.A2DP)a2dp=null;else if(profile==BluetoothProfile.HEADSET)headset=null;
                    signal();
                }
            };
            try{a.getProfileProxy(c,listener,BluetoothProfile.A2DP);}catch(RuntimeException ignored){}
            try{a.getProfileProxy(c,listener,BluetoothProfile.HEADSET);}catch(RuntimeException ignored){}
        }
        private void stopProfiles(){
            ++generation;profileStarted=false;
            BluetoothProfile p=a2dp,q=headset;a2dp=null;headset=null;
            BluetoothAdapter a=profileAdapter;profileAdapter=null;
            if(a!=null){
                if(p!=null)try{a.closeProfileProxy(BluetoothProfile.A2DP,p);}catch(RuntimeException ignored){}
                if(q!=null)try{a.closeProfileProxy(BluetoothProfile.HEADSET,q);}catch(RuntimeException ignored){}
            }
        }
        boolean connectedBond(Set<String> ids){
            if(!running||!registered||(receiverMask&4)==0||!btPermitted(c))return false;
            BluetoothAdapter a=adapter(c);
            try{
                if(a==null||!a.isEnabled())return false;
                for(BluetoothProfile p:new BluetoothProfile[]{a2dp,headset}){
                    if(p==null)continue;
                    for(BluetoothDevice d:p.getConnectedDevices()){
                        if(d.getBondState()==BluetoothDevice.BOND_BONDED&&p.getConnectionState(d)==BluetoothProfile.STATE_CONNECTED
                                &&ids.contains(AppLockTrustPolicy.address(d.getAddress())))return true;
                    }
                }
            }catch(RuntimeException unavailable){return false;}
            return false;
        }
        void expireLocationAt(long at){
            if(!running)return;
            if(expiry==at)return;expiry=at;
            main.removeCallbacks(locationExpired);
            main.postDelayed(locationExpired,Math.max(1,at-SystemClock.elapsedRealtime()));
        }
        void stop(){
            if(!running)return;running=false;
            if(activeMonitor==this)activeMonitor=null;
            prefs(c).unregisterOnSharedPreferenceChangeListener(prefListener);
            setReceiverMask(0);setWifiMonitoring(false);stopProfiles();main.removeCallbacksAndMessages(null);expiry=-1;cached=null;
        }
    }
}
