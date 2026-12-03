package android.content;

// Test double mirroring AOSP makeMainActivity(): MAIN + LAUNCHER and no task flags.
public class Intent {
    public static final String ACTION_MAIN="android.intent.action.MAIN";
    public static final String CATEGORY_LAUNCHER="android.intent.category.LAUNCHER";
    public static final int FLAG_ACTIVITY_NEW_TASK=0x10000000;
    public static final int FLAG_ACTIVITY_RESET_TASK_IF_NEEDED=0x00200000;
    public static final int FLAG_ACTIVITY_CLEAR_TASK=0x00008000;
    private ComponentName component;
    private String action,category;
    private int flags;
    public static Intent makeMainActivity(ComponentName component) {
        Intent i = new Intent();
        i.component=component;
        i.action=ACTION_MAIN;
        i.category=CATEGORY_LAUNCHER;
        return i;
    }
    public Intent addFlags(int value) { flags |= value; return this; }
    public ComponentName getComponent() { return component; }
    public int getFlags() { return flags; }
    public String getAction() { return action; }
    public boolean hasCategory(String value) { return value.equals(category); }
}
