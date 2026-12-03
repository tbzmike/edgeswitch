package za.co.edgeswitch.sidebar;
import java.util.function.Function;
public final class ExpressiveMotionTest {
    public static void main(String[] args) {
        check(ExpressiveMotion::spatial);
        check(ExpressiveMotion::fast);
        System.out.println("Expressive motion curves passed.");
    }
    private static void check(Function<Float,Float> f) {
        if(f.apply(0f)!=0f || f.apply(1f)!=1f) throw new AssertionError("endpoints");
        boolean overshoots=false;
        for(int i=0;i<=1000;i++){
            float v=f.apply(i/1000f);
            if(!Float.isFinite(v) || v<0f || v>1.08f) throw new AssertionError("unsafe displacement: "+v);
            if(v>1.01f) overshoots=true;
        }
        if(!overshoots || Math.abs(f.apply(.99f)-1f)>.002f) throw new AssertionError("settling");
    }
}
