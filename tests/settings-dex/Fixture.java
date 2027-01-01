package fixture;

public class Fixture {
    public int getPreferenceScreenResId(){return 0x7f180123;}
    public static class Ambiguous {
        public int getPreferenceScreenResId(){return Boolean.getBoolean("setting")?0x7f180123:0x7f180124;}
    }
    public static class WrongSignature {
        public int getPreferenceScreenResId(int i){ return 0x7f180123; }
    }
    public static class High16 {
        public int getPreferenceScreenResId(){return 0x7f180000;}
    }
    public static class Negative {
        public int getPreferenceScreenResId(){return -1;}
    }
}
