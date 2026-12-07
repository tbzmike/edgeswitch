package za.co.edgeswitch.sidebar;

import android.app.job.JobParameters;
import android.app.job.JobService;
import java.util.concurrent.Future;

public final class NotificationArchiveJob extends JobService {
    private Future<?> work;
    private JobParameters running;
    @Override public boolean onStartJob(JobParameters params) {
        if(!NotificationArchiveImport.supported() ||
                !NotificationArchiveStore.prefs(this).getBoolean(NotificationArchiveStore.AUTO,false))
            return false;
        running=params;
        work=NotificationArchiveStore.WORK.submit(()->{
            try{NotificationArchiveStore.readAndSave(getApplicationContext(),true);}
            finally{new android.os.Handler(getMainLooper()).post(()->{
                if(running==params){running=null;work=null;jobFinished(params,false);}
            });}
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){
        if(running==params){
            running=null;
            if(work!=null){work.cancel(true);work=null;}
        }
        return false; // leave retry cadence to the regular schedule
    }
}
