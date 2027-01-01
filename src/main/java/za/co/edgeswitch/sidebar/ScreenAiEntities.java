package za.co.edgeswitch.sidebar;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Offline, validated patterns. Does not guess an entity, execute a command or send anything. */
final class ScreenAiEntities {
    static final class Item {
        final String type,value;
        Item(String type,String value){this.type=type;this.value=value;}
    }
    private static final Pattern URL=Pattern.compile("(?i)\\bhttps?://[^\\s<>\\\"']{3,500}");
    private static final Pattern EMAIL=Pattern.compile("(?i)\\b[A-Z0-9.!#$%&'*+/=?^_\\x60{|}~-]{1,100}@[A-Z0-9](?:[A-Z0-9.-]{0,150})\\.[A-Z]{2,30}\\b");
    private static final Pattern PHONE=Pattern.compile("(?<![\\w@])(?:\\+[0-9][0-9 .()\\-]{5,22}|\\(?[0-9]{2,4}\\)?[ .-][0-9 .()\\-]{5,20})(?![\\w@])");
    private static final Pattern DATE=Pattern.compile("\\b(?:[0-9]{4}-[0-9]{2}-[0-9]{2}|[0-9]{1,2}/[0-9]{1,2}/[0-9]{4})\\b");
    private static final Pattern TASK=Pattern.compile("(?im)^\\s*(?:todo|action item|task)\\s*:\\s*([^\\n\\r]{2,240})");
    private static final DateTimeFormatter DAY_FIRST=new DateTimeFormatterBuilder().appendPattern("d/M/uuuu").toFormatter(Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private ScreenAiEntities(){}
    static List<Item> extract(String text){
        Map<String,Item> results=new LinkedHashMap<>();
        text=ScreenAiPrivacy.clean(text);
        if(ScreenAiPrivacy.sensitiveText(text))return new ArrayList<>();
        Matcher m=URL.matcher(text);
        while(m.find()&&results.size()<32){
            String value=m.group().replaceAll("[.,;:!?)]$","");
            try{
                URI u=new URI(value);
                if(u.getHost()!=null&&u.getUserInfo()==null)add(results,"Web address",value);
            }catch(Exception ignored){}
        }
        m=EMAIL.matcher(text);
        while(m.find()&&results.size()<32)add(results,"Email",m.group());
        m=DATE.matcher(text);
        while(m.find()&&results.size()<32){
            String v=m.group();
            try{
                LocalDate date=v.contains("/")?LocalDate.parse(v,DAY_FIRST):LocalDate.parse(v);
                if(date.getYear()>=1900&&date.getYear()<=2200)add(results,"Date",v);
            }catch(RuntimeException ignored){}
        }
        m=PHONE.matcher(text);
        while(m.find()&&results.size()<32){
            String v=m.group().trim();String digits=v.replaceAll("[^0-9]","");
            if(v.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")||digits.length()<7||digits.length()>15)continue;
            // Unformatted local digit sequences (including possible OTPs) are not guessed as phone numbers.
            if(v.startsWith("+")||v.matches(".*[ .()\\-].*"))add(results,"Phone",v);
        }
        m=TASK.matcher(text);
        while(m.find()&&results.size()<32)add(results,"Task",m.group(1).trim());
        return new ArrayList<>(results.values());
    }
    private static void add(Map<String,Item> results,String type,String value){
        if(value!=null&&!value.isEmpty()&&!ScreenAiPrivacy.sensitiveText(value))
            results.putIfAbsent(type+"\\u0000"+value,new Item(type,value));
    }
}
