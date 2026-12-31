package za.co.edgeswitch.sidebar;
public final class PanelAppearanceTest {
    private static final class Clock implements PanelMotion.Clock {
        long now;
        Runnable queued;
        public long now(){return now;}
        public void postFrame(Runnable task){
            check(queued==null);
            queued=task;
        }
        public void remove(Runnable task){if(queued==task)queued=null;}
        void deliverAt(long time){
            check(queued!=null&&time>=now);
            now=time;
            Runnable task=queued;
            queued=null;
            task.run();
        }
    }

    private static void clockDrivenEntrance(){
        Clock clock=new Clock();
        java.util.ArrayList<Float> frames=new java.util.ArrayList<>();
        PanelMotion motion=new PanelMotion(clock,PanelEntrance.durationMs(1),frames::add);
        motion.start();
        motion.start();
        check(clock.queued!=null);
        clock.deliverAt(160);
        check(frames.size()==1&&Math.abs(frames.get(0)-160f/720f)<.0001f);
        check(clock.queued!=null);
        clock.deliverAt(720);
        check(frames.size()==2&&frames.get(1)==1f&&clock.queued==null);
        // A 120 Hz display's intermediate vsyncs must not be quantized to 16ms.
        Clock fast=new Clock();java.util.ArrayList<Float> fastFrames=new java.util.ArrayList<>();
        PanelMotion smooth=new PanelMotion(fast,360,fastFrames::add);smooth.start();
        fast.deliverAt(8);fast.deliverAt(17);fast.deliverAt(25);fast.deliverAt(42);
        check(fastFrames.size()==4&&fastFrames.get(0)>0&&fastFrames.get(1)>fastFrames.get(0));
        smooth.cancel();check(fast.queued==null);

        PanelMotion cancelled=new PanelMotion(clock,PanelEntrance.durationMs(6),frames::add);
        cancelled.start();
        check(clock.queued!=null);
        cancelled.cancel();
        cancelled.start();
        check(clock.queued==null&&frames.size()==2);
    }

    public static void main(String[] args) {
        clockDrivenEntrance();
        for(int direction:new int[]{PanelEntrance.TOP,PanelEntrance.LEFT,PanelEntrance.RIGHT,PanelEntrance.FADE}){
            check(PanelEntrance.cardProgress(.1f,0,4,direction)>0);
            check(PanelEntrance.cardProgress(.1f,3,4,direction)==0);
            check(PanelEntrance.cardProgress(.4f,0,4,direction)>PanelEntrance.cardProgress(.4f,1,4,direction));
            check(PanelEntrance.cardProgress(.4f,1,4,direction)>PanelEntrance.cardProgress(.4f,2,4,direction));
            for(int rank=0;rank<4;rank++)check(PanelEntrance.cardProgress(1f,rank,4,direction)==1f);
        }
        check(PanelEntrance.cardProgress(.1f,3,4,PanelEntrance.BOTTOM)>0);
        check(PanelEntrance.cardProgress(.1f,0,4,PanelEntrance.BOTTOM)==0);
        check(PanelEntrance.cardProgress(.5f,0,1,PanelEntrance.TOP)==.5f);

        check(SidebarIdle.MINUTES.length==SidebarIdle.LABELS.length);
        check("1 minute".equals(SidebarIdle.LABELS[SidebarIdle.selected(1)]));
        check("5 minutes".equals(SidebarIdle.LABELS[SidebarIdle.selected(5)]));
        check("10 minutes".equals(SidebarIdle.LABELS[SidebarIdle.selected(10)]));
        check("30 minutes".equals(SidebarIdle.LABELS[SidebarIdle.selected(SidebarIdle.DEFAULT_MINUTES)]));
        check("No sleep".equals(SidebarIdle.LABELS[SidebarIdle.selected(0)]));
        for(int minutes:new int[]{1,5,10,15,25,30,45,60,120}){
            long duration=minutes*60_000L;
            check(SidebarIdle.remaining(minutes,200,200)==duration);
            check(SidebarIdle.remaining(minutes,200,200+duration-1)==1L);
            check(SidebarIdle.remaining(minutes,200,200+duration)==0L);
        }
        check(SidebarIdle.remaining(0,200,99999)==-1L);
        check(SidebarIdle.remaining(999,200,200)==30*60_000L);
        eq(PanelEntrance.BOTTOM,PanelEntrance.selected(-1,false));
        eq(PanelEntrance.TOP,PanelEntrance.selected(-1,true));
        eq(PanelEntrance.LEFT,PanelEntrance.selected(PanelEntrance.LEFT,true));
        eq(PanelEntrance.NONE,PanelEntrance.selected(PanelEntrance.NONE,true));
        eq(-64,(int)PanelEntrance.offset(PanelEntrance.LEFT,true,64,0));
        eq(64,(int)PanelEntrance.offset(PanelEntrance.RIGHT,true,64,0));
        eq(-64,(int)PanelEntrance.offset(PanelEntrance.TOP,false,64,0));
        eq(64,(int)PanelEntrance.offset(PanelEntrance.BOTTOM,false,64,0));
        eq(0,(int)PanelEntrance.offset(PanelEntrance.LEFT,false,64,0));
        eq(0,(int)PanelEntrance.offset(PanelEntrance.TOP,true,64,0));
        for (int direction : new int[]{PanelEntrance.FADE,PanelEntrance.NONE}) {
            eq(0,(int)PanelEntrance.offset(direction,true,64,0));
            eq(0,(int)PanelEntrance.offset(direction,false,64,0));
        }
        eq(0,(int)PanelEntrance.offset(PanelEntrance.RIGHT,true,64,1));
        eq(0,(int)PanelEntrance.offset(PanelEntrance.BOTTOM,false,64,Float.NaN));
        int[] durations={720,360,240,180,144,120,103,90,80,72,65,60,55,51,48,45,42,40,38,36};
        eq(durations.length,PanelEntrance.SPEEDS.length);
        check(PanelEntrance.SPEEDS[19].equals("10×"));
        for(int i=0;i<durations.length;i++)eq(durations[i],PanelEntrance.durationMs(i+1));
        eq(240,PanelEntrance.travel(400));
        eq(120,(int)PanelEntrance.offset(PanelEntrance.RIGHT,true,240,.5f));
        check(PanelEntrance.fadeOpacity(.5f)==.5f);
        check(PanelEntrance.opensImmediately(20));
        check(!PanelEntrance.opensImmediately(1));
        check(!PanelEntrance.opensImmediately(19));
        for(int i=1;i<100;i++) {
            float before=PanelEntrance.offset(PanelEntrance.RIGHT,true,240,(i-1)/100f);
            float after=PanelEntrance.offset(PanelEntrance.RIGHT,true,240,i/100f);
            check(before>after&&after>0f);
        }
        check(!PanelEntrance.validSpeed(0));
        check(!PanelEntrance.validSpeed(21));
        eq(360,PanelEntrance.durationMs(0));
        eq(360,PanelEntrance.durationMs(21));
        check(PanelRefreshPolicy.keyboardDue(-1,50));
        check(!PanelRefreshPolicy.keyboardDue(100,120100));
        check(!PanelRefreshPolicy.keyboardDue(100,900099));
        check(PanelRefreshPolicy.keyboardDue(100,900100));
        eq(1200,PanelRefreshPolicy.SCROLL_RETRY_MS);
        check(PanelRefreshPolicy.keyboardDue(101,100));
        eq(3500,PanelRefreshPolicy.recentDelay(0));
        eq(6000,PanelRefreshPolicy.recentDelay(2));
        eq(10000,PanelRefreshPolicy.recentDelay(4));
        int base=0xff22282e, primary=0xffa9c7e8, text=0xffe0e6ed, secondary=0xffc5ced9;
        int tinted=PanelTones.tint(base,primary,.12,text,secondary);
        check(tinted!=base && PanelTones.contrast(tinted,text)>=4.5
                && PanelTones.contrast(tinted,secondary)>=4.5);
        int light=PanelTones.tint(0xffeaeef3,0xff375f92,.12,0xff18202b,0xff414955);
        check(light!=0xffeaeef3 && PanelTones.contrast(light,0xff18202b)>=4.5
                && PanelTones.contrast(light,0xff414955)>=4.5);
        int stress=PanelTones.tint(0xff232323,0xffffffff,.95,0xffffffff,0xffd5d5d5);
        check(PanelTones.contrast(stress,0xffd5d5d5)>=4.5);
        eq(0xff808080,PanelTones.blend(0xff000000,0xffffffff,.5));
        System.out.println("Panel entrance directions, preference migration, idle refresh cadence and contrast passed.");
    }
    private static void eq(int expected,int actual){ if(expected!=actual) throw new AssertionError(expected+" "+actual); }
    private static void check(boolean ok){if(!ok) throw new AssertionError();}
}
