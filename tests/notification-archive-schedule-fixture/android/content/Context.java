package android.content;
public class Context {
    public android.app.job.JobScheduler jobs=new android.app.job.JobScheduler();
    public <T> T getSystemService(Class<T> c){return c.cast(jobs);}
}
