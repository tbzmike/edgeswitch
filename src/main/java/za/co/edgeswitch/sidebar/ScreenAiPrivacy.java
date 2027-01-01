package za.co.edgeswitch.sidebar;

import java.util.Locale;
import java.util.regex.Pattern;

/** Implicit capture eligibility is deliberately conservative. An allowlist is additionally required. */
final class ScreenAiPrivacy {
    static final int MAX_TEXT=12000,MAX_NODES=300,MAX_DEPTH=30;
    private static final Pattern DENIED=Pattern.compile(
            "(bank|banking|wallet|payment|paytm|paypal|stripe|venmo|revolut|monzo|nedbank|capitec|fnb|absa|gotyme|standardbank|santander|wellsfargo|password|passkey|lastpass|bitwarden|keepass|authenticator|authentication|security|secure|crypto|fintech|credentials|identity|keyguard|systemui|launcher|inputmethod|keyboard|imei|dialer|emergency|permissioncontroller|packageinstaller|lockscreen|otp)");
    private static final Pattern CODE_CONTEXT=Pattern.compile(
            "(?i)\\b(otp|one[ -]?time (password|passcode|code)|verification (code|number)|security code|authentication code|login code|access code|recovery code|backup code|2fa|mfa|two[ -]?factor|cvv|cvc|passcode|password|pin)\\b");
    private static final Pattern SHORT_CODE=Pattern.compile("(?m)^\\s*[0-9]{4,10}\\s*$");
    private static final Pattern CREDENTIAL_VALUE=Pattern.compile("(?im)\\b(password|passcode|pin|secret key|recovery code)\\s*[:=]\\s*\\S+");
    private static final Pattern CARD=Pattern.compile("(?<![0-9])(?:[0-9][ -]?){13,19}(?![0-9])");

    private ScreenAiPrivacy(){}
    static boolean sensitivePackage(String pkg,String title,String own){
        if(pkg==null||pkg.isEmpty()||pkg.equals(own)||pkg.equals("android")
                ||pkg.equals("com.android.settings")||pkg.startsWith("com.android.systemui"))return true;
        String p=pkg.toLowerCase(Locale.ROOT),l=title==null?"":title.toLowerCase(Locale.ROOT);
        return DENIED.matcher(p).find()||DENIED.matcher(l).find();
    }
    static boolean sensitiveText(String text){
        if(text==null)return false;
        if(CODE_CONTEXT.matcher(text).find())return true;
        if(SHORT_CODE.matcher(text).find()||CREDENTIAL_VALUE.matcher(text).find())return true;
        java.util.regex.Matcher numbers=CARD.matcher(text);
        while(numbers.find()){
            String digits=numbers.group().replaceAll("[^0-9]","");
            int sum=0;
            boolean extra=false;
            for(int i=digits.length()-1;i>=0;i--){
                int n=digits.charAt(i)-'0';if(extra){n*=2;if(n>9)n-=9;}
                sum+=n;extra=!extra;
            }
            if(digits.length()>=13&&digits.length()<=19&&sum%10==0)return true;
        }
        return false;
    }
    static String clean(String value){
        if(value==null)return "";
        String s=value.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]"," ").trim();
        return s.length()<=MAX_TEXT?s:s.substring(0,MAX_TEXT);
    }
}
