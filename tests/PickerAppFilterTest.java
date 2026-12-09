package za.co.edgeswitch.sidebar;

public final class PickerAppFilterTest {
    public static void main(String[] args) {
        ok(true,"PDF Reader com.example.reader","reader pdf");
        ok(true,"PDF Reader com.example.reader","COM.EXAMPLE");
        ok(true,"Café 写真","CAFE 写真");
        ok(true,"PDF Reader com.example.reader","  ");
        ok(true,"PDF Reader com.example.reader","---");
        ok(false,"PDF Reader com.example.reader","video");
        ok(false,"PDF Reader com.example.reader","pdf browser");
        System.out.println("PASS: picker filters labels and package names without changing candidate eligibility.");
    }
    private static void ok(boolean expected,String app,String q) {
        boolean actual=PickerAppFilter.matches(PickerAppFilter.key(app),PickerAppFilter.terms(q));
        if(actual!=expected)throw new AssertionError(app+" / "+q+" => "+actual);
    }
}
