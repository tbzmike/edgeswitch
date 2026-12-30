package android.content;
import android.net.Uri;
public class Intent {
    public static final String EXTRA_PACKAGE_NAME="android.intent.extra.PACKAGE_NAME";
    public static final int FLAG_ACTIVITY_NEW_TASK=0x10000000;
    private final String action;
    private Uri data;
    private final java.util.Map<String,String> extras=new java.util.HashMap<>();
    private ComponentName component;
    private int flags;
    public Intent(String action){this.action=action;}
    public Intent(Intent old){this.action=old.action;data=old.data;flags=old.flags;component=old.component;extras.putAll(old.extras);}
    public Intent putExtra(String key,String value){extras.put(key,value);return this;}
    public String getStringExtra(String key){return extras.get(key);}
    public Intent setData(Uri value){data=value;return this;}
    public Intent setComponent(ComponentName value){component=value;return this;}
    public Intent addFlags(int value){flags|=value;return this;}
    public String getAction(){return action;}
    public Uri getData(){return data;}
    public ComponentName getComponent(){return component;}
    public int getFlags(){return flags;}
}
