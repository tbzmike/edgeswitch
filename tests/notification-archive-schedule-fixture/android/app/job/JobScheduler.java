package android.app.job;
public final class JobScheduler {
    public static final int RESULT_SUCCESS=1;
    public boolean fail;
    public JobInfo pending;
    public int attempts,cancels;
    public JobInfo getPendingJob(int id){return pending!=null&&pending.id==id?pending:null;}
    public void cancel(int id){if(getPendingJob(id)!=null)pending=null;cancels++;}
    public int schedule(JobInfo job){attempts++;if(fail)return 0;pending=job;return RESULT_SUCCESS;}
}
