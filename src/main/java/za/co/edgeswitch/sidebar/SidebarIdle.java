package za.co.edgeswitch.sidebar;

final class SidebarIdle {
    static final String PREF="sidebar_idle_sleep";
    static final int DEFAULT_MINUTES=30;
    static final long BLOCKED_RECHECK_MS=60_000L;
    static final int[] MINUTES={1,5,10,15,20,25,30,45,60,120,0};
    static final String[] LABELS={"1 minute","5 minutes","10 minutes","15 minutes","20 minutes","25 minutes","30 minutes","45 minutes",
            "1 hour","2 hours","No sleep"};

    private SidebarIdle() {}

    static int index(int minutes){
        for(int i=0;i<MINUTES.length;i++)if(MINUTES[i]==minutes)return i;
        return -1;
    }

    static int selected(int minutes){
        int i=index(minutes);
        return i<0?index(DEFAULT_MINUTES):i;
    }

    static long remaining(int minutes,long lastUsed,long now){
        int value=MINUTES[selected(minutes)];
        if(value==0||lastUsed<0)return -1;
        return Math.max(0,value*60_000L-Math.max(0,now-lastUsed));
    }
}
