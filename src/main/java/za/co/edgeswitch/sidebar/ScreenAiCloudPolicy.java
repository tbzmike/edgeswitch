package za.co.edgeswitch.sidebar;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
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
    static String origin(String value){
        if(value==null||value.isEmpty()||value.length()>256)return "";
        try{
            URI uri=new URI(value);
            String host=uri.getHost();
            if(!"https".equals(uri.getScheme())||host==null||!host.matches("(?i)[a-z0-9][a-z0-9.-]*[a-z0-9]")
                    ||!host.contains(".")||host.matches("[0-9.]+")||host.toLowerCase(java.util.Locale.ROOT).endsWith(".local")||uri.getRawUserInfo()!=null
                    ||uri.getPort()!=-1&&uri.getPort()!=443
                    ||uri.getRawQuery()!=null||uri.getRawFragment()!=null
                    ||uri.getRawPath()!=null&&!uri.getRawPath().isEmpty()&&!"/".equals(uri.getRawPath()))return "";
            return "https://"+host.toLowerCase(java.util.Locale.ROOT);
        }catch(Exception malformed){return "";}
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
