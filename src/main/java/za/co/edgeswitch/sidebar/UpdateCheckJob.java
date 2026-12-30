package za.co.edgeswitch.sidebar;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.os.Handler;

/** The platform may delay this daily check during deep sleep or without connectivity. */
public final class UpdateCheckJob extends JobService {
    private JobParameters running;
    private Thread worker;
    @Override public boolean onStartJob(JobParameters params){
        if(!UpdateAlerts.enabled(this)||!UpdateAlerts.canNotify(this)||!UpdateAlerts.online(this))return false;
        running=params;
        worker=new Thread(()->{
            ReleaseUpdater.Result result=null;
            try{result=ReleaseUpdater.fetch(ReleaseUpdater.installed(getApplicationContext()));}
            catch(Exception unavailable){/* Regular schedule retries; no error notification. */}
            final ReleaseUpdater.Result checked=result;
            new Handler(getMainLooper()).post(()->{
                if(running!=params)return; // Cancelled work cannot post anything.
                try{
                    if(UpdateAlerts.online(this)){
                        if(!UpdateAutoDownloadJob.offer(this,checked))UpdateAlerts.deliver(this,checked);
                    }
                }finally{
                    running=null;worker=null;
                    jobFinished(params,false);
                }
            });
        },"EdgeSwitch periodic release check");
        worker.start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){
        if(running==params)cancelWork();
        return false; // rely on the next regular daily check, not a retry loop
    }
    private void cancelWork(){
        running=null;
        if(worker!=null){worker.interrupt();worker=null;}
    }
    @Override public void onDestroy(){cancelWork();super.onDestroy();}
}
