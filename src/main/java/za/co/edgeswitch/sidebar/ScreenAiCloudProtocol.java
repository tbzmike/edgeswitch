package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Exact hosted pilot contract. Strict request/output validation; never execute returned text. */
final class ScreenAiCloudProtocol {
    private ScreenAiCloudProtocol(){}
    static JSONObject login(String invite) throws JSONException {
        if(!ScreenAiCloudPolicy.invite(invite))throw new JSONException("Invalid invitation");
        return new JSONObject().put("inviteCode",invite);
    }
    static JSONObject publicLogin(boolean reviewed)throws JSONException{
        if(!reviewed)throw new JSONException("Cloud consent required");
        return new JSONObject().put("consent",true);
    }
    static JSONObject request(ScreenAiCloudPolicy.Draft draft,String id,boolean reviewed) throws JSONException{
        if(!reviewed||!ScreenAiCloudPolicy.uuid(id)||!draft.valid())throw new JSONException("Invalid reviewed request");
        JSONObject b=new JSONObject().put("requestId",id).put("consent",true).put("mode",draft.mode).put("text",draft.text);
        if(!draft.prompt.isEmpty())b.put("prompt",draft.prompt);
        if(!draft.language.isEmpty())b.put("language",draft.language);
        if(!draft.history.isEmpty()){
            JSONArray history=new JSONArray();
            for(ScreenAiCloudPolicy.Turn t:draft.history)history.put(new JSONObject().put("role",t.role).put("text",t.text));
            b.put("history",history);
        }
        return b;
    }
    static JSONObject cancel(String id)throws JSONException{
        if(!ScreenAiCloudPolicy.uuid(id))throw new JSONException("Invalid identifier");
        return new JSONObject().put("requestId",id);
    }
    static final class Auth {
        final String token;
        final int seconds;
        Auth(String t,int s){token=t;seconds=s;}
    }
    static Auth auth(JSONObject value)throws JSONException{
        if(!keys(value,"accessToken","expiresIn"))throw new JSONException("Unexpected authentication response");
        String token=string(value,"accessToken");
        int seconds=integer(value,"expiresIn",1,900);
        if(token.length()<24||token.length()>4096||!token.matches("[A-Za-z0-9._~-]+"))throw new JSONException("Invalid token");
        return new Auth(token,seconds);
    }
    static final class Pair{
        final String first,second;
        Pair(String a,String b){first=a;second=b;}
    }
    static final class Result{
        final String kind,text;
        final List<Pair> pairs;
        final int neurons;
        final boolean estimated;
        Result(String kind,String text,List<Pair> pairs,int neurons,boolean estimated){
            this.kind=kind;this.text=text;this.pairs=Collections.unmodifiableList(new ArrayList<>(pairs));
            this.neurons=neurons;this.estimated=estimated;
        }
        String plain(){
            if("text".equals(kind))return text;
            StringBuilder out=new StringBuilder();
            for(Pair p:pairs){
                if(out.length()>0)out.append("\n\n");
                out.append(p.first).append("\n").append(p.second);
            }
            return out.toString();
        }
    }
    static Result result(JSONObject value,String id,String mode)throws JSONException{
        if(!keys(value,"requestId","kind","result","usage")||!id.equals(string(value,"requestId")))throw new JSONException("Unexpected response");
        String kind=string(value,"kind"),expected=("extract".equals(mode)||"flashcards".equals(mode))?mode:"text";
        if(!expected.equals(kind))throw new JSONException("Unexpected response kind");
        Object raw=value.get("result");
        String text="";
        List<Pair> pairs=new ArrayList<>();
        if("text".equals(kind)){
            if(!(raw instanceof String)||!ScreenAiCloudPolicy.output((String)raw,ScreenAiCloudPolicy.OUTPUT))
                throw new JSONException("Invalid text result");
            text=(String)raw;
        }else{
            if(!(raw instanceof JSONObject))throw new JSONException("Invalid structured result");
            JSONObject body=(JSONObject)raw;
            boolean extract="extract".equals(kind);
            String field=extract?"fields":"cards",a=extract?"label":"front",b=extract?"value":"back";
            if(!keys(body,field)||ScreenAiCloudPolicy.bytes(body.toString())>ScreenAiCloudPolicy.OUTPUT)throw new JSONException("Invalid result");
            JSONArray list=body.getJSONArray(field);
            if(list.length()>(extract?25:20))throw new JSONException("Too many result items");
            for(int i=0;i<list.length();i++){
                JSONObject row=list.getJSONObject(i);
                if(!keys(row,a,b))throw new JSONException("Invalid result entry");
                String first=string(row,a),second=string(row,b);
                if(!ScreenAiCloudPolicy.output(first,extract?128:1024)||!ScreenAiCloudPolicy.output(second,1024))
                    throw new JSONException("Invalid result entry");
                pairs.add(new Pair(first,second));
            }
        }
        JSONObject usage=value.getJSONObject("usage");
        if(!keys(usage,"chargedNeurons","estimated")||!(usage.get("estimated") instanceof Boolean))throw new JSONException("Invalid usage");
        return new Result(kind,text,pairs,integer(usage,"chargedNeurons",0,9000),usage.getBoolean("estimated"));
    }
    static boolean keys(JSONObject object,String... names){
        if(object==null||object.length()!=names.length)return false;
        for(String name:names)if(!object.has(name))return false;
        return true;
    }
    static String string(JSONObject object,String name)throws JSONException{
        Object x=object.get(name);
        if(!(x instanceof String))throw new JSONException("Invalid field");
        return (String)x;
    }
    static int integer(JSONObject object,String name,int min,int max)throws JSONException{
        Object x=object.get(name);
        if(!(x instanceof Number))throw new JSONException("Invalid number");
        double n=((Number)x).doubleValue();
        if(!Double.isFinite(n)||n!=(int)n||n<min||n>max)throw new JSONException("Invalid number");
        return (int)n;
    }
}
