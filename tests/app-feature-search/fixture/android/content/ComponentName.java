package android.content;
public final class ComponentName {
    private final String pkg,cls;
    public ComponentName(String p,String c){pkg=p;cls=c;}
    public static ComponentName createRelative(String p,String c){return new ComponentName(p,c.startsWith(".")?p+c:c);}
    @Override public boolean equals(Object other){
        if(!(other instanceof ComponentName))return false;
        ComponentName o=(ComponentName)other; return pkg.equals(o.pkg)&&cls.equals(o.cls);
    }
    @Override public int hashCode(){return java.util.Objects.hash(pkg,cls);}
    public String getPackageName(){return pkg;}
    public String getClassName(){return cls;}
    public String flattenToString(){return pkg+"/"+cls;}
}
