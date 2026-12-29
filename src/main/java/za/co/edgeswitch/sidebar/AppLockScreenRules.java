package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.*;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;

/** Exact, local keyed digests. Neither plaintext headers nor screenshot/notification content are stored. */
final class AppLockScreenRules {
    static final String ENABLED="screen_headers_enabled", RULES="screen_header_rules";
    private static final String KEY_ALIAS="edgeswitch-app-lock-header-v1", PREFIX=".header:";
    private AppLockScreenRules(){}
    static boolean enabled(Context c){return AppLockConfig.advanced(c)&&AppLockConfig.prefs(c).getBoolean(ENABLED,false);}
    static Set<String> rules(Context c){return new HashSet<>(AppLockConfig.prefs(c).getStringSet(RULES,Collections.emptySet()));}
    static Set<String> validRules(Context c,Set<String> excluded){
        Set<String> keys=rules(c);
        keys.removeIf(k->{Rule r=parse(k);return r==null||!AppLockConfig.eligible(c,r.pkg,excluded)||!AppLockConfig.declared(c,r.pkg,r.cls);});
        return keys;
    }
    static boolean protectedPackage(Context c,String pkg){
        if(!enabled(c))return false;
        for(String k:rules(c)){Rule r=parse(k);if(r!=null&&r.pkg.equals(pkg))return true;}
        return false;
    }
    static final class Rule {
        final String key,pkg,cls,id,digest;
        Rule(String k,String p,String a,String i,String h){key=k;pkg=p;cls=a;id=i;digest=h;}
    }
    static Rule parse(String key){
        if(key==null||key.length()>700)return null;
        String[] p=key.split("\\|",-1);
        if(p.length!=3||!p[0].contains(PREFIX))return null;
        String route=p[0].substring(0,p[0].lastIndexOf(PREFIX));int slash=route.indexOf('/');
        if(slash<=0||slash==route.length()-1)return null;
        String pkg=route.substring(0,slash),cls=route.substring(slash+1);
        if(!p[2].matches("[A-Za-z0-9_-]{43}")||!validId(pkg,p[1]))return null;
        return new Rule(key,pkg,cls,p[1],p[2]);
    }
    /** Restrict explicit ID choice to plausible header/title identifiers, never body/message fields. */
    static boolean validId(String pkg,String id){
        if(pkg==null||id==null||!id.startsWith(pkg+":id/")||id.length()>220)return false;
        String field=id.substring((pkg+":id/").length());
        if(!field.matches("[A-Za-z0-9_]+"))return false;
        String f=field.toLowerCase(Locale.ROOT);
        if(f.contains("message")||f.contains("body")||f.contains("notification")||f.contains("preview")
                ||f.contains("input")||f.contains("edit")||f.contains("subtitle")||f.contains("status"))return false;
        return f.equals("title")||f.equals("header")||f.equals("name")||f.endsWith("_title")
                ||f.endsWith("_header")||f.endsWith("_contact_name")||f.equals("contact_name")
                ||f.equals("toolbarname")||f.equals("toolbartitle")||f.equals("headertitle")||f.equals("conversation_contact_name");
    }
    static String create(String pkg,String cls,String id,CharSequence visibleHeader){
        String hash=digest(pkg,cls,id,visibleHeader,true);
        return hash==null?null:AppLockPolicy.feature(pkg,cls)+PREFIX+"v1|"+id+"|"+hash;
    }
    static boolean matches(Rule r,CharSequence header){
        String candidate=digest(r.pkg,r.cls,r.id,header,false);
        return candidate!=null&&MessageDigest.isEqual(r.digest.getBytes(StandardCharsets.US_ASCII),candidate.getBytes(StandardCharsets.US_ASCII));
    }
    private static String digest(String pkg,String cls,String id,CharSequence header,boolean create){
        if(!validId(pkg,id)||cls==null||header==null||header.length()==0||header.length()>160)return null;
        String value=header.toString().trim();
        if(value.isEmpty()||value.length()>160||value.contains("\n")||value.contains("\r"))return null;
        try{
            KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
            java.security.Key key=ks.getKey(KEY_ALIAS,null);
            if(key==null&&create){
                KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256,"AndroidKeyStore");
                generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
                    .setDigests(KeyProperties.DIGEST_SHA256).build());key=generator.generateKey();
            }
            if(key==null)return null;
            Mac mac=Mac.getInstance("HmacSHA256");mac.init(key);mac.update((pkg+"\0"+cls+"\0"+id+"\0").getBytes(StandardCharsets.UTF_8));
            return Base64.encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)),Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING);
        }catch(Exception unavailable){return null;}
    }
    static synchronized boolean add(Context c,String rule){
        if(rule==null||parse(rule)==null)return false;
        Set<String> existing=rules(c);if(existing.size()>=100&&!existing.contains(rule))return false;
        existing.add(rule);return AppLockConfig.prefs(c).edit().putStringSet(RULES,existing).commit();
    }
    static synchronized void remove(Context c,String key){
        Set<String> existing=rules(c);existing.remove(key);AppLockConfig.prefs(c).edit().putStringSet(RULES,existing).apply();
    }
}
