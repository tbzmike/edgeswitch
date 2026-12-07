package android.content;
public final class SharedPreferences {
    private final java.util.Map<String,String> data=new java.util.HashMap<>();
    public String getString(String key,String fallback){return data.getOrDefault(key,fallback);}
    public SharedPreferences edit(){return this;}
    public SharedPreferences putString(String key,String value){data.put(key,value);return this;}
    public void apply(){}
}
