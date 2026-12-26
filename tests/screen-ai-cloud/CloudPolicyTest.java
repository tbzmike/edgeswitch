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
        check(!ScreenAiCloudConfig.configured(),"No deployed endpoint may be bundled");
        check(!ScreenAiCloudConfig.VISION_PROVIDER_VERIFIED&&!ScreenAiCloudConfig.AUDIO_PROVIDER_VERIFIED,"Media flags need explicit review");
        for(String invalid:new String[]{"http://test.invalid","https://user@host.invalid","https://host.invalid/a","https://host.invalid?x=y","https://host.invalid#x",
                "https://localhost","https://127.0.0.1","https://host.LOCAL","https://host.invalid:80"})
            check(ScreenAiCloudPolicy.origin(invalid).isEmpty(),"Unsafe origin "+invalid);
        check("https://pilot.invalid".equals(ScreenAiCloudPolicy.origin("https://pilot.invalid:443/")),"HTTPS fixed origin");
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
        System.out.println("PASS: default-disabled endpoint/media, exact text modes, privacy, UTF-8/history bounds, full consent preview, HTTPS validation and media header checks.");
    }
}
