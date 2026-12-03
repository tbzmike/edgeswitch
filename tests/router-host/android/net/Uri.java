package android.net;
public class Uri {
    private final String value;
    private Uri(String value) { this.value=value; }
    public static Uri fromParts(String scheme,String part,String unused) { return new Uri(scheme+":"+part); }
    @Override public String toString() { return value; }
}
