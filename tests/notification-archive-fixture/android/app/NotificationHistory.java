package android.app;
public final class NotificationHistory {
    private int read;
    public boolean hasNextNotification(){return read<2;}
    public HistoricalNotification getNextNotification(){return new HistoricalNotification(read++);}
    public static final class HistoricalNotification {
        private final int user;
        HistoricalNotification(int index){user=index==0?0:10;}
        public int getUserId(){return user;}
        public int getUid(){return user*100000+10123;}
        public long getPostedTimeMs(){return 1_797_000_000_000L;}
        public String getPackage(){return "example.fixture";}
        public String getChannelId(){return "test";}
        public String getTitle(){return user==0?"Owner sample":"Do not export";}
        public String getText(){return "Synthetic payload";}
    }
}
