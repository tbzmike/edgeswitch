package android.content;
public final class Intent {
    public static final String ACTION_MAIN="android.intent.action.MAIN";
    private final String action;
    private String pkg;
    private ComponentName component;
    public Intent(String name){action=name;}
    public String getAction(){return action;}
    public Intent setPackage(String value){pkg=value;return this;}
    public String getPackage(){return pkg;}
    public Intent setComponent(ComponentName value){component=value;return this;}
    public ComponentName getComponent(){return component;}
}
