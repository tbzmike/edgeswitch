package za.co.edgeswitch.sidebar;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;

final class NotificationArchiveSchedule {
    static final int ARCHIVE_JOB_ID = 0x45534e41;

    private NotificationArchiveSchedule() {}

    static boolean update(Context context,boolean optedIn) {
        JobScheduler scheduler=context.getSystemService(JobScheduler.class);
        if(scheduler==null)return false;
        if(!optedIn||!NotificationArchiveImport.supported()){
            scheduler.cancel(ARCHIVE_JOB_ID);
            return !optedIn;
        }
        int hours=NotificationArchiveStore.intervalHours(context);
        JobInfo pending=scheduler.getPendingJob(ARCHIVE_JOB_ID);
        if(pending!=null && NotificationArchiveInterval.same(
                pending.getIntervalMillis(),pending.getFlexMillis(),hours))return true;
        try {
            JobInfo job=new JobInfo.Builder(ARCHIVE_JOB_ID,
                    new ComponentName(context,NotificationArchiveJob.class))
                    .setPeriodic(NotificationArchiveInterval.interval(hours),NotificationArchiveInterval.flex(hours))
                    .setPersisted(true)
                    .setRequiresBatteryNotLow(true)
                    .build();
            return scheduler.schedule(job)==JobScheduler.RESULT_SUCCESS;
        } catch(IllegalArgumentException | SecurityException unsupported){return false;}
    }
}
