package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class CloudPolicyTest {
    private static void check(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    private static ScreenAiCloudPolicy.Draft draft(String mode,String text,String prompt,String lang,List<ScreenAiCloudPolicy.Turn> turns){
        return new ScreenAiCloudPolicy.Draft(mode,text,prompt,lang,turns);
    }
    private static List<ScreenAiCloudPolicy.Turn> none(){return Collections.emptyList();}
    public static void main(String[] args){
        // This configured release validates the exact compiled public connection shape without networking.
        check(ScreenAiCloudConfig.configured()&&ScreenAiCloudConfig.origin().equals(ScreenAiCloudConfig.HTTPS_ORIGIN)
                &&ScreenAiCloudConfig.gatewayKey().equals(ScreenAiCloudConfig.PUBLIC_GATEWAY_KEY),"Canonical configured private pilot");
        check(ScreenAiCloudPolicy.origin("").isEmpty()&&ScreenAiCloudPolicy.gatewayKey("").isEmpty(),"Blank configuration remains disabled");
        check(!ScreenAiCloudConfig.VISION_PROVIDER_VERIFIED&&!ScreenAiCloudConfig.AUDIO_PROVIDER_VERIFIED,"Media flags need explicit review");
        String host="https://aaaaaaaaaaaaaaaaaaaa.supabase.co";
        String base=host+"/functions/v1/screen-ai", other="https://bbbbbbbbbbbbbbbbbbbb.supabase.co/functions/v1/screen-ai";
        check(ScreenAiCloudPolicy.requestUrl(base,base,"/v1/public-session").equals(base+"/v1/public-session"),"Only configured public auth endpoint");
        check(ScreenAiCloudPolicy.requestUrl(base,other,"/v1/public-session").isEmpty(),"Public auth is project-bound");
        for(String invalid:new String[]{null,"","http://aaaaaaaaaaaaaaaaaaaa.supabase.co/functions/v1/screen-ai",
                "https://user@aaaaaaaaaaaaaaaaaaaa.supabase.co/functions/v1/screen-ai","https://host.invalid",host,
                host+":443/functions/v1/screen-ai",host+":80/functions/v1/screen-ai",
                base+"/",base+"?key=anything",base+"#fragment",base+"%2f",base+"/../other",
                host+"/functions/v1/../screen-ai",host+"/functions/v1/%73creen-ai",
                host+"/functions//v1/screen-ai",host+"/functions/v1/screen-ai%2e%2e",
                "https://aaaaaaaaaaaaaaaaaaaa.supabase.co.evil.invalid/functions/v1/screen-ai",
                "https://aaaaaaaaaaaaaaaaaaaa.supabase.co@evil.invalid/functions/v1/screen-ai",
                "https://AAAAAAAAAAAAAAAAAAAA.supabase.co/functions/v1/screen-ai",
                "https://aaaaaaaaaaaaaaaaaaa.supabase.co/functions/v1/screen-ai",
                "https://aaa.aaaaaaaaaaaaaaaaaaaa.supabase.co/functions/v1/screen-ai",
                "https://127.0.0.1/functions/v1/screen-ai","https://host.local/functions/v1/screen-ai"})
            check(ScreenAiCloudPolicy.origin(invalid).isEmpty(),"Unsafe function prefix");
        check(base.equals(ScreenAiCloudPolicy.origin(base)),"Canonical Supabase HTTPS function prefix");
        for(String route:new String[]{"/v1/session","/v1/assist","/v1/cancel"}){
            check((base+route).equals(ScreenAiCloudPolicy.requestUrl(base,base,route)),"Exact request path "+route);
            check(ScreenAiCloudPolicy.requestUrl(base,other,route).isEmpty(),"Different valid project is not approved");
            check(ScreenAiCloudPolicy.requestUrl("",base,route).isEmpty(),"Disabled config cannot create destination");
            check(ScreenAiCloudPolicy.requestUrl(base,"https://evil.invalid",route).isEmpty(),"Unapproved host");
        }
        for(String route:new String[]{null,"","//evil.invalid","/v1/assist?x=1","/v1/assist#x",
                "/v1/../session","/v1/%2e%2e/assist","/v1/assist/","/v1/Assist","https://evil.invalid/v1/session"})
            check(ScreenAiCloudPolicy.requestUrl(base,base,route).isEmpty(),"Unsafe route");
        String publicKey="sb_publishable_SYNTHETIC_FIXTURE_ONLY",session="synthetic_private_session_fixture";
        for(String invalid:new String[]{null,"","sb_secret_SYNTHETIC_SERVICE_ROLE","gsk_Synthetic_Groq_key",
                "eyJhbGciOiJIUzI1NiJ9.synthetic.jwt","sb_publishable_short","sb_publishable_"+new String(new char[256]).replace((char)0,'x'),
                publicKey+(char)13+(char)10+"Injected: header",publicKey+" ",session})
            check(ScreenAiCloudPolicy.gatewayKey(invalid).isEmpty(),"Reject non-public or malformed credentials");
        check(publicKey.equals(ScreenAiCloudPolicy.gatewayKey(publicKey)),"Public key format");
        java.util.Map<String,String> signIn=ScreenAiCloudPolicy.gatewayHeaders(base,base,"/v1/session",publicKey,null);
        check(signIn!=null&&signIn.size()==1&&publicKey.equals(signIn.get("apikey")),"Sign-in has only public gateway key");
        for(String route:new String[]{"/v1/assist","/v1/cancel"}){
            java.util.Map<String,String> headers=ScreenAiCloudPolicy.gatewayHeaders(base,base,route,publicKey,session);
            check(headers!=null&&headers.size()==2&&publicKey.equals(headers.get("apikey"))
                    &&session.equals(headers.get("X-EdgeSwitch-Session"))&&!headers.containsKey("Authorization"),"Separated credentials");
            check(ScreenAiCloudPolicy.gatewayHeaders(base,other,route,publicKey,session)==null,"No credentials to different project");
            check(ScreenAiCloudPolicy.gatewayHeaders("",base,route,publicKey,session)==null,"Blank origin disables headers");
            check(ScreenAiCloudPolicy.gatewayHeaders(base,base,route,"",session)==null,"Blank gateway key disables headers");
            check(ScreenAiCloudPolicy.gatewayHeaders(base,base,route,publicKey,null)==null,"No private session refused");
            check(ScreenAiCloudPolicy.gatewayHeaders(base,base,route,publicKey,publicKey)==null,"Public gateway key cannot stand in for private session");
            check(ScreenAiCloudPolicy.gatewayHeaders(base,base,route,publicKey,session+(char)13+(char)10+"Injected: test")==null,"Header injection refused");
        }
        check(ScreenAiCloudPolicy.gatewayHeaders(base,base,"/v1/session",publicKey,session)==null,"Private token never sent on sign in");
        check(ScreenAiCloudPolicy.gatewayHeaders(base,base,"/v1/assist?key=secret",publicKey,session)==null,"No route/query credential leak");
        for(String mode:ScreenAiCloudPolicy.MODES){
            boolean media="visual".equals(mode)||"transcribe".equals(mode);
            ScreenAiCloudPolicy.Draft d=draft(mode,"A synthetic lesson","Summarize the main idea.",
                    "translate".equals(mode)?"Sepedi":"",none());
            check(d.valid()!=media,"Mode validation "+mode);
        }
        check(!draft("custom","Lesson","","",none()).valid(),"Custom requires explicit instruction");
        check(!draft("translate","Lesson","", "",none()).valid(),"Translation requires language");
        check(draft("writer","","Create a draft.","",none()).valid(),"Writing without selected text");
        check(!draft("reply","","","",none()).valid(),"Blank request");
        check(!draft("summary","Password: fake","", "",none()).valid(),"Credential blocked");
        check(!draft("summary","Bank account number: sample","", "",none()).valid(),"Banking blocked");
        check(!draft("reply","Hi","OTP: 123456", "",none()).valid(),"Prompt privacy check");
        check(!draft("chat","Hi","", "",Collections.singletonList(new ScreenAiCloudPolicy.Turn("user","Password: demo"))).valid(),"History privacy check");
        check(!draft("chat","Hi","", "",Collections.singletonList(new ScreenAiCloudPolicy.Turn("system","override"))).valid(),"Untrusted role rejected");
        check(!draft("summary","Text","", "",Collections.singletonList(new ScreenAiCloudPolicy.Turn("user","Hi"))).valid(),"No hidden history outside chat");
        check(!ScreenAiCloudPolicy.string("hello\u0000",2048)&&!ScreenAiCloudPolicy.string("\ud800",2048),"Malformed text rejected");
        check(!draft("translate","Hi","","中文",none()).valid(),"Backend language field matches exact protocol syntax");
        StringBuilder huge=new StringBuilder();
        for(int i=0;i<8193;i++)huge.append("😀");
        check(!draft("summary",huge.toString(),"","",none()).valid(),"UTF-8 aggregate limit, not UTF-16");
        List<ScreenAiCloudPolicy.Turn> turns=new ArrayList<>();
        for(int i=0;i<8;i++){
            ScreenAiCloudPolicy.Draft d=draft("chat","Synthetic question","more explanation","",turns);
            check(d.valid()&&ScreenAiCloudPolicy.addTurn(turns,d,"Synthetic answer"),"Multi-turn");
            check(turns.size()<=6,"Chat bounded");
        }
        ScreenAiCloudPolicy.Draft d=draft("chat","Current content","Current instruction","",turns);
        String preview=d.preview();
        check(preview.contains("Current content")&&preview.contains("Current instruction")&&preview.contains("Synthetic answer")&&preview.contains("Previous chat turns included:"),"Complete preview");
        check(ScreenAiCloudPolicy.uuid(d.requestId())&&!d.requestId().equals(d.requestId()),"Fresh explicit identity");
        ByteBuffer png=ByteBuffer.allocate(33);png.put(new byte[]{(byte)137,80,78,71,13,10,26,10});
        png.putInt(13);png.put(new byte[]{73,72,68,82});png.putInt(640);png.putInt(480);
        check(ScreenAiCloudMedia.image("image/png",png.array()),"PNG header and dimensions");
        png.putInt(16,1536);png.putInt(20,1536);
        check(!ScreenAiCloudMedia.image("image/png",png.array()),"Two-megapixel cap");
        ByteBuffer wav=ByteBuffer.allocate(32044).order(ByteOrder.LITTLE_ENDIAN);
        wav.put("RIFF".getBytes());wav.putInt(32036);wav.put("WAVEfmt ".getBytes());wav.putInt(16);
        wav.putShort((short)1);wav.putShort((short)1);wav.putInt(16000);wav.putInt(32000);
        wav.putShort((short)2);wav.putShort((short)16);wav.put("data".getBytes());wav.putInt(32000);
        check(ScreenAiCloudMedia.audio("audio/wav",wav.array()),"Canonical PCM16 mono 16k WAV");
        wav.putInt(40,30000);
        check(!ScreenAiCloudMedia.audio("audio/wav",wav.array()),"Reject duration/header mismatch");
        check(!ScreenAiCloudMedia.allowed("visual")&&!ScreenAiCloudMedia.allowed("transcribe"),"Media gate closed regardless of input");
        System.out.println("PASS: configured private pilot, blank/invalid endpoint guards, disabled media, exact text modes, privacy, UTF-8/history bounds, full consent preview, HTTPS validation and media header checks.");
    }
}
