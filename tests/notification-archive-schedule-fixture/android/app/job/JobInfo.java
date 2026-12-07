package android.app.job;
import android.content.ComponentName;
public final class JobInfo {
    public int id;
    public ComponentName component;
    public boolean persisted,battery;
    long interval,flex;
    public long getIntervalMillis(){return interval;}
    public long getFlexMillis(){return flex;}
    public static final class Builder {
        private final JobInfo job=new JobInfo();
        public Builder(int i,ComponentName c){job.id=i;job.component=c;}
        public Builder setPeriodic(long i,long f){job.interval=i;job.flex=f;return this;}
        public Builder setPersisted(boolean v){job.persisted=v;return this;}
        public Builder setRequiresBatteryNotLow(boolean v){job.battery=v;return this;}
        public JobInfo build(){return job;}
    }
}
