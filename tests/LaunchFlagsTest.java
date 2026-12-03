package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Intent;

public final class LaunchFlagsTest {
    public static void main(String[] unused) {
        ComponentName name = new ComponentName("com.example.clock","com.example.clock.Start");
        Intent launch = AppLaunch.fromSidebar(name);
        if (launch.getComponent()!=name || !Intent.ACTION_MAIN.equals(launch.getAction())
                || !launch.hasCategory(Intent.CATEGORY_LAUNCHER)) throw new AssertionError("Wrong launcher entry");
        if ((launch.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK)==0) throw new AssertionError("Service launch requires NEW_TASK");
        if ((launch.getFlags() & Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)==0) throw new AssertionError("Normal launcher task behavior lost");
        if ((launch.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TASK)!=0) throw new AssertionError("Must not clear existing state");
        System.out.println("Launch flags: component, launcher intent, new task and no task clearing verified");
    }
}
