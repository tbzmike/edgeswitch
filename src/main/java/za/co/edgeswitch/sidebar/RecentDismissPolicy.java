package za.co.edgeswitch.sidebar;

final class RecentDismissPolicy {
    static final int UNDECIDED=0,HORIZONTAL=1,VERTICAL=2;
    private RecentDismissPolicy(){}
    static int axis(float dx,float dy,float slop){
        float x=Math.abs(dx),y=Math.abs(dy);
        if(x>=slop&&x>y*1.45f)return HORIZONTAL;
        if(y>=slop&&y>=x)return VERTICAL;
        return UNDECIDED;
    }
    static boolean completed(float dx,float dy,float minimum){
        return Math.abs(dx)>=minimum&&Math.abs(dx)>Math.abs(dy)*1.45f;
    }
    static boolean validPackage(String pkg){
        return pkg!=null&&pkg.length()<=255&&pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
                &&!"za.co.edgeswitch.sidebar".equals(pkg)&&!"com.android.systemui".equals(pkg);
    }
    static boolean eligible(int taskUser,int user,int activityType,int display,int mode,
                            boolean running,boolean visible,boolean focused,String base,String top,String pkg){
        return validPackage(pkg)&&taskUser==user&&activityType==1&&display==0&&mode==1
                &&running&&!visible&&!focused&&pkg.equals(base)&&pkg.equals(top);
    }
}
