package za.co.edgeswitch.sidebar;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.UUID;
import java.util.regex.Pattern;

/** Wire limits and privacy guard independent of Android/network. Untrusted text is never executable. */
final class ScreenAiCloudPolicy {
    static final int INPUT=32768, PROMPT=2048, HISTORY=4096, OUTPUT=12288;
    static final List<String> MODES=Collections.unmodifiableList(Arrays.asList(
            "summary","writer","grammar","reply","post","translate","chat","extract","flashcards","custom","visual","transcribe"));
    private static final Pattern FINANCIAL=Pattern.compile(
            "(?i)\\b(bank(?:ing| account| statement| balance| transaction)|account (?:number|balance|statement)|routing number|sort code|iban|swift code|bic code|payment credentials|credit card number|debit card number|card number|mobile money pin|api[ -]?key|private key|seed phrase|recovery phrase|bearer token|access token|client secret|session token|social security number|identity number)\\b");
    private static final Pattern CONTROL=Pattern.compile("[\\x00-\\x08\\x0b\\x0c\\x0e-\\x1f\\x7f]");
    private ScreenAiCloudPolicy(){}
    static int bytes(String s){return s.getBytes(StandardCharsets.UTF_8).length;}
    static boolean safe(String s){
        return s!=null&&!ScreenAiPrivacy.sensitiveText(s)&&!FINANCIAL.matcher(s).find();
    }
    static boolean string(String value,int limit){
        if(value==null||value.length()>limit||bytes(value)>limit||CONTROL.matcher(value).find())return false;
        for(int i=0;i<value.length();i++){
            char c=value.charAt(i);
            if(Character.isHighSurrogate(c)){
                if(++i>=value.length()||!Character.isLowSurrogate(value.charAt(i)))return false;
            }else if(Character.isLowSurrogate(c))return false;
        }
        return true;
    }
    /** Only the canonical Supabase project-host function prefix is accepted. No normalising,
     * decoding, trailing slash, custom domain, explicit port, userinfo, or arbitrary path. */
    private static final Pattern SUPABASE_BASE=Pattern.compile(
            "https://[a-z0-9]{20}\\.supabase\\.co/functions/v1/screen-ai");
    static String origin(String value){
        return value!=null&&SUPABASE_BASE.matcher(value).matches()?value:"";
    }
    static boolean route(String route){
        return "/v1/session".equals(route)||"/v1/public-session".equals(route)||"/v1/assist".equals(route)||"/v1/cancel".equals(route);
    }
    /** Check the actual production-configured destination again before constructing any URL
     * or attaching session credentials. Test-only transports cannot change this allowlist. */
    static String requestUrl(String approved,String requested,String route){
        String base=origin(approved);
        return !base.isEmpty()&&base.equals(requested)&&route(route)?base+route:"";
    }
    /** Public modern project key only. Legacy JWT, secret/service-role and provider
     * credentials cannot be accidentally shipped through this configuration path. */
    static String gatewayKey(String value){
        return value!=null&&value.length()<=256&&value.matches("sb_publishable_[A-Za-z0-9_-]{16,242}")?value:"";
    }
    static boolean sessionToken(String token){
        return token!=null&&token.length()>=24&&token.length()<=4096&&token.matches("[A-Za-z0-9._~-]+");
    }
    /** Header construction is bound to the exact approved HTTPS function route.
     * The public project key is gateway admission only, not caller authentication.
     * Private invite-session token never appears in Authorization, apikey, URL or body. */
    static Map<String,String> gatewayHeaders(String approved,String requested,String route,String key,String token){
        if(requestUrl(approved,requested,route).isEmpty()||gatewayKey(key).isEmpty())return null;
        final boolean sessionRoute="/v1/session".equals(route)||"/v1/public-session".equals(route);
        if(sessionRoute?token!=null:!sessionToken(token)||key.equals(token)||token.startsWith("sb_publishable_")||token.startsWith("sb_secret_"))return null;
        Map<String,String> headers=new LinkedHashMap<>();
        headers.put("apikey",key);
        if(!sessionRoute)headers.put("X-EdgeSwitch-Session",token);
        return Collections.unmodifiableMap(headers);
    }
    static boolean invite(String code){return code!=null&&code.matches("[A-Za-z0-9_-]{24,128}");}
    static boolean uuid(String id){return id!=null&&id.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");}
    static final class Turn{
        final String role,text;
        Turn(String role,String text){this.role=role;this.text=text;}
    }
    static final class Draft{
        final String mode,text,prompt,language;
        final List<Turn> history;
        Draft(String mode,String text,String prompt,String language,List<Turn> history){
            this.mode=mode;this.text=text;this.prompt=prompt;this.language=language;
            this.history=Collections.unmodifiableList(new ArrayList<>(history));
        }
        boolean textual(){return !"visual".equals(mode)&&!"transcribe".equals(mode);}
        boolean valid(){
            if(!MODES.contains(mode)||!textual()||!string(text,INPUT)||!safe(text)
                    ||!string(prompt,PROMPT)||!safe(prompt)||!string(language,64)||!safe(language)
                    ||!language.isEmpty()&&!language.matches("[A-Za-z0-9 _-]{2,64}")
                    ||"translate".equals(mode)&&language.isEmpty()
                    ||"custom".equals(mode)&&prompt.trim().isEmpty()
                    ||text.trim().isEmpty()&&prompt.trim().isEmpty()
                    ||history.size()>6||!history.isEmpty()&&!"chat".equals(mode))return false;
            int total=bytes(text)+bytes(prompt)+bytes(language);
            for(Turn t:history){
                if(t==null||!("user".equals(t.role)||"assistant".equals(t.role))
                        ||!string(t.text,HISTORY)||!safe(t.text))return false;
                total+=bytes(t.text);
            }
            return total<=INPUT;
        }
        String requestId(){return UUID.randomUUID().toString();}
        /** Exact complete preview, omitting no fields that will be sent. */
        String preview(){
            StringBuilder b=new StringBuilder("Mode: ").append(mode).append("\n\nSelected text:\n").append(text)
                    .append("\n\nInstructions:\n").append(prompt).append("\n\nLanguage: ").append(language);
            if(!history.isEmpty()){
                b.append("\n\nPrevious chat turns included:");
                for(Turn t:history)b.append("\n\n").append(t.role).append(":\n").append(t.text);
            }
            return b.toString();
        }
    }
    static boolean addTurn(List<Turn> turns,Draft request,String response){
        String user=request.text+(request.prompt.isEmpty()?"":"\n"+request.prompt);
        if(!string(user,HISTORY)||!safe(user)||!string(response,HISTORY)||!safe(response))return false;
        while(turns.size()>4){turns.remove(0);turns.remove(0);}
        turns.add(new Turn("user",user));turns.add(new Turn("assistant",response));return true;
    }
    static boolean output(String s,int max){return string(s,max)&&!s.trim().isEmpty();}
}
