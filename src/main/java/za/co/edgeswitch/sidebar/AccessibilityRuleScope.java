package za.co.edgeswitch.sidebar;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Exact selected route only; never infer a shortcut from package or label. */
final class AccessibilityRuleScope {
    private static final String SHORTCUT="shortcut:",ACTIVITY="activity:";
    private AccessibilityRuleScope(){}
    static String shortcut(String id){
        if(id==null||id.isEmpty()||id.length()>1024||id.matches("(?s).*[\\p{Cntrl}\\p{Zl}\\p{Zp}].*"))return null;
        return SHORTCUT+id;
    }
    static String activity(String cls){
        if(cls==null||cls.length()>512||!cls.matches("[A-Za-z_$][A-Za-z0-9_.$]*"))return null;
        return ACTIVITY+cls;
    }
    static String checked(String route){
        if(route==null)return null;
        if(route.startsWith(SHORTCUT))return shortcut(route.substring(SHORTCUT.length()));
        if(route.startsWith(ACTIVITY))return activity(route.substring(ACTIVITY.length()));
        return null;
    }
    static String encode(String route){
        return checked(route)==null?null:Base64.getUrlEncoder().withoutPadding().encodeToString(route.getBytes(StandardCharsets.UTF_8));
    }
    static String decode(String token){
        if(token==null||token.length()>6000||!token.matches("[A-Za-z0-9_-]+"))return null;
        try{String value=new String(Base64.getUrlDecoder().decode(token),StandardCharsets.UTF_8);
            return token.equals(encode(value))?checked(value):null;
        }catch(IllegalArgumentException invalid){return null;}
    }
    static boolean match(String expected,String actual,String priorSigner,String actualSigner){
        return expected==null||checked(expected)!=null&&expected.equals(actual)&&priorSigner!=null&&priorSigner.matches("[0-9a-f]{64}")&&priorSigner.equals(actualSigner);
    }
}
