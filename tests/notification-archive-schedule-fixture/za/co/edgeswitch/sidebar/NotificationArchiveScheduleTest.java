package za.co.edgeswitch.sidebar;
import android.content.Context;
public final class NotificationArchiveScheduleTest {
    public static void main(String[] args){
        Context c=new Context();
        check(NotificationArchiveSchedule.update(c,false));check(c.jobs.pending==null&&c.jobs.attempts==0);
        check(NotificationArchiveSchedule.update(c,true));
        check(c.jobs.pending.getIntervalMillis()==43200000L&&c.jobs.pending.getFlexMillis()==3600000L);
        check(c.jobs.pending.persisted&&c.jobs.pending.battery&&c.jobs.pending.component.target==NotificationArchiveJob.class);
        check(NotificationArchiveSchedule.update(c,true)&&c.jobs.attempts==1);
        for(int h=1;h<=12;h++){
            NotificationArchiveStore.hours=h;
            check(NotificationArchiveSchedule.update(c,true));
            check(c.jobs.pending.getIntervalMillis()==h*3600000L);
            check(c.jobs.pending.getFlexMillis()==h*300000L);
        }
        check(c.jobs.attempts==13);
        NotificationArchiveStore.hours=4;
        c.jobs.fail=true;
        check(!NotificationArchiveSchedule.update(c,true));
        check(c.jobs.pending.getIntervalMillis()==43200000L);
        check(NotificationArchiveSchedule.update(c,false)&&c.jobs.pending==null);
        NotificationArchiveImport.supported=false;
        check(!NotificationArchiveSchedule.update(c,true)&&c.jobs.pending==null);
        check(!NotificationArchiveInterval.valid(0)&&!NotificationArchiveInterval.valid(13));
        check(NotificationArchiveInterval.normalized(-1)==12);
        check("1 hour".equals(NotificationArchiveInterval.label(1))&&"2 hours".equals(NotificationArchiveInterval.label(2)));
        System.out.println("Archive schedule: all 12 choices, replacement, duplicate job prevention, rejection and opt-in passed.");
    }
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
}
