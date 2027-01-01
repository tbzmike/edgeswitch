package za.co.edgeswitch.sidebar;

import java.util.List;

public final class PolicyTest {
    private static void check(boolean condition,String label){if(!condition)throw new AssertionError(label);}
    public static void main(String[] args){
        check(ScreenAiPrivacy.sensitivePackage("com.example.wallet","Wallet","self"),"wallet");
        check(ScreenAiPrivacy.sensitivePackage("za.demo.app","Online Banking","self"),"bank label");
        check(ScreenAiPrivacy.sensitivePackage("com.android.settings","Settings","self"),"system");
        check(ScreenAiPrivacy.sensitivePackage("self","Our own app","self"),"EdgeSwitch");
        check(ScreenAiPrivacy.sensitivePackage("com.google.android.inputmethod.latin","Keyboard","self"),"keyboard");
        check(!ScreenAiPrivacy.sensitivePackage("org.example.reader","Text Reader","self"),"ordinary app");
        for(String blocked:new String[]{"Your OTP is 123456","Verification code: 9", "Password", "password: value",
                "123456","Card 4111 1111 1111 1111","PIN: 5432"}) {
            check(ScreenAiPrivacy.sensitiveText(blocked),"blocked "+blocked);
            check(ScreenAiEntities.extract(blocked).isEmpty(),"no extraction of sensitive text");
        }
        String ordinary="Meeting 2026-12-27\nContact reader@example.org\nhttps://example.org/news\n+27 82 123 4567\nTODO: Submit the report";
        check(!ScreenAiPrivacy.sensitiveText(ordinary),"ordinary text");
        List<ScreenAiEntities.Item> found=ScreenAiEntities.extract(ordinary);
        check(found.stream().anyMatch(e->e.type.equals("Date")&&e.value.equals("2026-12-27")),"valid date");
        check(found.stream().anyMatch(e->e.type.equals("Email")&&e.value.equals("reader@example.org")),"valid email");
        check(found.stream().anyMatch(e->e.type.equals("Web address")&&e.value.equals("https://example.org/news")),"valid URL");
        check(found.stream().anyMatch(e->e.type.equals("Phone")&&e.value.equals("+27 82 123 4567")),"valid formatted phone");
        check(found.stream().anyMatch(e->e.type.equals("Task")&&e.value.equals("Submit the report")),"labelled task");
        check(ScreenAiEntities.extract("2026-02-30").stream().noneMatch(e->e.type.equals("Date")),"invalid calendar date rejected");
        check(ScreenAiEntities.extract("https://user:secret@example.org").stream().noneMatch(e->e.type.equals("Web address")),"credentials in URL rejected");
        check(ScreenAiPrivacy.clean("x".repeat(13000)).length()==ScreenAiPrivacy.MAX_TEXT,"bounded text");
        System.out.println("PASS: Screen AI privacy, credential refusal, validated offline extraction and bounds.");
    }
}
