package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONObject;

/** Android JSON/transport contract and local library test. In-process synthetic mock only. */
public final class CloudMockTest extends Instrumentation {
    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        final Bundle result=new Bundle();
        java.io.File isolated=new java.io.File(getTargetContext().getCacheDir(),"screen_ai_fixture_"+java.util.UUID.randomUUID());
        ScreenAiCloudLibrary library=new ScreenAiCloudLibrary(isolated);
        try{
            require(isolated.mkdirs(),"Fixture directory");
            test();
            testPopup();
            testAutomaticPublicPopup();
            library.clearTemplates();library.clearCards();library.clearVault();library.clearChats();
            require(library.editTemplate(null,"Lesson","✦","Explain plainly."),"Save template");
            require(library.editTemplate(null,"Draft","✎","Reply politely."),"Second template");
            List<ScreenAiCloudLibrary.Template> templates=library.templates();
            require(templates.size()==2&&library.moveTemplate(templates.get(1).id,-1),"Reorder prompt");
            require(library.templates().get(0).name.equals("Draft"),"Order persisted");
            String exported=library.exportTemplates();
            require(exported!=null&&library.importTemplates(exported),"Explicit JSON roundtrip");
            require(!library.importTemplates("{\"version\":1,\"templates\":[{\"name\":\"X\",\"icon\":\"✦\",\"prompt\":\"OTP: 123456\"}]}")
                    &&library.templates().size()==2,"Failed import preserves originals");
            List<ScreenAiCloudProtocol.Pair> cards=Collections.singletonList(new ScreenAiCloudProtocol.Pair("What is a noun?","A word that names a person or thing."));
            require(library.saveCards(cards)&&library.saveCards(cards)&&library.cards().size()==1,"Explicit deduplicated flashcard save");
            require(!ScreenAiCloudLibrary.hint(cards.get(0).second).equals(cards.get(0).second),"Hint is partial reveal");
            require(library.deleteCard(cards.get(0))&&library.cards().isEmpty(),"Local study delete");
            require(library.vault().isEmpty()&&library.chats().isEmpty(),"No implicit vault or chat storage");
            require(library.editVault(null,"Writing style","Professional and concise."),"Explicit local vault save");
            require(!library.editVault(null,"Secret","OTP: 123456"),"Sensitive vault values refused");
            ScreenAiCloudLibrary reopened=new ScreenAiCloudLibrary(isolated);
            require(reopened.vault().size()==1&&reopened.vault().get(0).value.equals("Professional and concise."),"Vault persisted");
            require(reopened.editVault(reopened.vault().get(0).id,"Writing style","Short and clear."),"Edit local vault item");
            require(reopened.deleteVault(reopened.vault().get(0).id)&&reopened.vault().isEmpty(),"Delete vault item");
            List<ScreenAiCloudPolicy.Turn> turns=java.util.Arrays.asList(new ScreenAiCloudPolicy.Turn("user","Summarize the article."),new ScreenAiCloudPolicy.Turn("assistant","The library opens on Friday."));
            require(library.saveChat(null,"Library discussion",turns),"Explicit local chat save");
            List<ScreenAiCloudLibrary.SavedChat> saved=reopened.chats();
            require(saved.size()==1&&saved.get(0).turns.size()==2&&saved.get(0).turns.get(1).text.contains("Friday"),"Saved chat reload");
            require(reopened.saveChat(saved.get(0).id,"Updated discussion",turns)&&reopened.chats().size()==1,"Resume updates same chat");
            require(reopened.deleteChat(saved.get(0).id)&&reopened.chats().isEmpty(),"Delete saved chat");
            result.putString("stream","\nPASS: Screen AI exact mocked session and all text modes, consent/history, response validation, cancellation, templates/import, private flashcards, optional screenshots, retained popup session and account-free public UI. No HTTP or provider calls.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            // Generic diagnostic, never print raw requests, responses, or tokens.
            result.putString("stream","\nFAIL: "+failure.getClass().getSimpleName()+
                    (failure instanceof AssertionError?" · "+failure.getMessage():"")+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }finally{library.clearTemplates();library.clearCards();isolated.delete();}
    }
    private static android.widget.TextView find(android.view.View v,String target){
        if(v instanceof android.widget.TextView&&target.contentEquals(((android.widget.TextView)v).getText()))return (android.widget.TextView)v;
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){android.widget.TextView found=find(g.getChildAt(i),target);if(found!=null)return found;}
        }
        return null;
    }
    private static android.app.Dialog dialog(Activity owner)throws Exception{
        java.lang.reflect.Field open=ScreenAiCloudSheet.class.getDeclaredField("OPEN");
        open.setAccessible(true);
        Object sheet=((java.util.Map<?,?>)open.get(null)).get(owner);
        require(sheet!=null,"Cloud popup open");
        java.lang.reflect.Field field=ScreenAiCloudSheet.class.getDeclaredField("dialog");field.setAccessible(true);
        return (android.app.Dialog)field.get(sheet);
    }
    private static boolean secure(android.view.Window w){return (w.getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0;}
    private void testPopup()throws Exception{
        android.content.Context c=getTargetContext();
        android.content.SharedPreferences p=c.getSharedPreferences("screen_ai_controls",0);
        android.content.SharedPreferences cloud=c.getSharedPreferences("screen_ai_cloud_controls",0);
        boolean oldEnabled=ScreenAiPrefs.enabled(c),oldCapture=ScreenAiPrefs.captureAllowed(c),oldProtected=ScreenAiPrefs.screenshotProtected(c),oldCloud=cloud.getBoolean("allow_cloud",false);
        try{
            ScreenAiPrefs.enable(c,true);
            p.edit().remove("protect_screenshots").commit();
            cloud.edit().putBoolean("allow_cloud",true).commit();
            android.content.Intent intent=new android.content.Intent(c,ScreenAiSettingsActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            Activity a=startActivitySync(intent);
            final Throwable[] fail={null};
            runOnMainSync(()->{
                try{
                    require(!secure(a.getWindow()),"Default settings screenshot allowed");
                    android.widget.TextView toggle=find(a.getWindow().getDecorView(),"Protect Screen AI from screenshots");
                    require(toggle!=null,"Screenshot protection switch visible");
                    toggle.performClick();
                    require(ScreenAiPrefs.screenshotProtected(c)&&secure(a.getWindow()),"Protection enabled immediately");
                    ScreenAiCloudSheet.settings(a);
                    require(secure(dialog(a).getWindow()),"Protection reaches cloud popup");
                    android.widget.TextView dialogToggle=find(dialog(a).getWindow().getDecorView(),"Protect Screen AI from screenshots");
                    require(dialogToggle!=null,"Cloud popup has optional screenshot control");
                    dialogToggle.performClick();
                    require(!secure(dialog(a).getWindow())&&!secure(a.getWindow())&&!ScreenAiPrefs.screenshotProtected(c),"Protection off restores screenshots");
                    // Synthetic token only; no real key, invitation or HTTP.
                    ScreenAiCloudClient.Session token=new ScreenAiCloudClient.Session(new ScreenAiCloudProtocol.Auth("synthetic_session_only_for_fixture",60),ScreenAiCloudConfig.origin());
                    ScreenAiCloudSheet.rememberAuthentication(a,token);
                    require(ScreenAiCloudSheet.signedIn(),"Authentication established");
                    ScreenAiCloudSheet.close(a);
                    require(token.ready()&&ScreenAiCloudSheet.signedIn(),"Closing popup retains valid authentication");
                    ScreenAiCloudSheet.open(a,"Synthetic text","summary",null);
                    require(find(dialog(a).getWindow().getDecorView(),"Sign in with invitation")==null,"Reopened action does not request sign-in");
                    ScreenAiCloudSheet.close(a);
                    ScreenAiCloudSheet.settings(a);
                    require(find(dialog(a).getWindow().getDecorView(),"Sign out and clear chat")!=null,"Reopened settings display signed-in state");
                    find(dialog(a).getWindow().getDecorView(),"Sign out and clear chat").performClick();
                    require(!token.ready()&&!ScreenAiCloudSheet.signedIn(),"Explicit sign-out erases shared token");
                    ScreenAiCloudSheet.close(a);
                    ScreenAiCloudClient.Session expired=new ScreenAiCloudClient.Session(new ScreenAiCloudProtocol.Auth("synthetic_expired_session_for_fixture",0),ScreenAiCloudConfig.origin());
                    ScreenAiCloudSheet.rememberAuthentication(a,expired);
                    require(!ScreenAiCloudSheet.signedIn()&&!expired.ready(),"Expired authentication erased");
                }catch(Throwable x){fail[0]=x;}
                finally{ScreenAiCloudSheet.close(a);ScreenAiCloudSheet.clearAuthentication();a.finish();}
            });
            if(fail[0]!=null)throw new AssertionError("Popup UI: "+fail[0].getClass().getSimpleName()+": "+fail[0].getMessage());
        }finally{
            ScreenAiPrefs.screenshotProtected(c,oldProtected);
            ScreenAiPrefs.enable(c,oldEnabled);
            if(oldEnabled&&oldCapture)ScreenAiPrefs.capture(c,true);
            cloud.edit().putBoolean("allow_cloud",oldCloud).commit();
        }
    }
    private void testAutomaticPublicPopup()throws Exception{
        android.content.Context c=getTargetContext();
        android.content.SharedPreferences cloud=c.getSharedPreferences("screen_ai_cloud_controls",0);
        boolean before=cloud.getBoolean("allow_cloud",true),wasEnabled=ScreenAiPrefs.enabled(c);
        ScreenAiPrefs.enable(c,true);cloud.edit().remove("allow_cloud").commit();
        Activity a=startActivitySync(new android.content.Intent(c,ScreenAiSettingsActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        java.util.concurrent.atomic.AtomicInteger sessions=new java.util.concurrent.atomic.AtomicInteger(),assists=new java.util.concurrent.atomic.AtomicInteger();
        String token="synthetic_public_session_for_fixture_012345";
        ScreenAiCloudClient mock=new ScreenAiCloudClient("https://aaaaaaaaaaaaaaaaaaaa.supabase.co/functions/v1/screen-ai","sb_publishable_SYNTHETIC_PUBLIC_ONLY_do_not_use",(origin,route,headers,bytes,control,timeout)->{
            JSONObject request=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            if("/v1/public-session".equals(route)){
                require(ScreenAiCloudProtocol.keys(request,"consent")&&request.getBoolean("consent")&&headers.size()==1,"Public auth uses only explicit consent and gateway key");
                sessions.incrementAndGet();
                return new ScreenAiCloudClient.WireResponse(200,new JSONObject().put("accessToken",token).put("expiresIn",900).toString());
            }
            require("/v1/assist".equals(route)&&token.equals(headers.get("X-EdgeSwitch-Session"))&&request.getBoolean("consent"),"Automatic authorized inference");
            require("Synthetic public text".equals(request.getString("text")),"Reviewed text unchanged");
            assists.incrementAndGet();
            return new ScreenAiCloudClient.WireResponse(200,new JSONObject().put("requestId",request.getString("requestId")).put("kind","text").put("result","Synthetic public answer").put("usage",new JSONObject().put("chargedNeurons",0).put("estimated",true)).toString());
        });
        final Throwable[] fail={null};
        try{
            for(int round=0;round<2;round++){
                final int expected=round;
                runOnMainSync(()->{
                    try{
                        ScreenAiCloudSheet.close(a);
                        if(expected==0)ScreenAiCloudSheet.clearAuthentication();
                        ScreenAiCloudSheet.openWithClient(a,"Synthetic public text","summary",null,mock);
                        require(sessions.get()==Math.min(expected,1)&&assists.get()==expected,"Opening screen makes no network request");
                        android.widget.TextView review=find(dialog(a).getWindow().getDecorView(),"Review cloud request");
                        require(review!=null,"Public action accessible immediately");review.performClick();
                        require(assists.get()==expected&&sessions.get()==Math.min(expected,1),"Preview makes no network request");
                        android.widget.TextView send=find(dialog(a).getWindow().getDecorView(),"Send to cloud AI");
                        require(send!=null,"No invitation blocker");send.performClick();
                    }catch(Throwable x){fail[0]=x;}
                });
                if(fail[0]!=null)throw new AssertionError("Public UI: "+fail[0].getMessage());
                boolean success=false;
                for(int x=0;x<100;x++){
                    final boolean[] visible={false};
                    runOnMainSync(()->{
                        try{visible[0]=find(dialog(a).getWindow().getDecorView(),"Synthetic public answer")!=null;}
                        catch(Exception ignored){}
                    });
                    if(visible[0]){success=true;break;}
                    Thread.sleep(50);
                }
                require(success&&sessions.get()==1&&assists.get()==expected+1,"Public preview + send automatically authorizes, result arrives, session reused");
            }
        }finally{
            runOnMainSync(()->{ScreenAiCloudSheet.close(a);ScreenAiCloudSheet.clearAuthentication();a.finish();});
            cloud.edit().putBoolean("allow_cloud",before).commit();ScreenAiPrefs.enable(c,wasEnabled);
        }
    }
    private static ScreenAiCloudPolicy.Draft draft(String mode,List<ScreenAiCloudPolicy.Turn> history){
        return new ScreenAiCloudPolicy.Draft(mode,"Synthetic lesson","Explain the main idea.","translate".equals(mode)?"English":"",history);
    }
    private static void test()throws Exception{
        // Configuration inspection only. NEVER construct or submit via real HTTPS transport in tests.
        require(ScreenAiCloudConfig.configured(),"Canonical configured private pilot");
        ScreenAiCloudClient disabled=new ScreenAiCloudClient("","",(o,r,h,b,x,y)->{throw new AssertionError("Disabled transport contacted");});
        require(!disabled.configured(),"Blank config remains disabled");
        try{disabled.signIn("synthetic_invitation_code_for_fixture",true,new ScreenAiCloudClient.Control());throw new AssertionError("Disabled login accepted");}
        catch(ScreenAiCloudClient.Failure expected){require(expected.status==503,"Disabled login refused before networking");}
        final int[] calls={0};
        final String approved="https://aaaaaaaaaaaaaaaaaaaa.supabase.co/functions/v1/screen-ai";
        final String other="https://bbbbbbbbbbbbbbbbbbbb.supabase.co/functions/v1/screen-ai";
        final String publicKey="sb_publishable_SYNTHETIC_FIXTURE_ONLY";
        final String privateSession="synthetic_fixture_token_for_mock_only";
        ScreenAiCloudClient unapproved=new ScreenAiCloudClient("https://evil.invalid/functions/v1/screen-ai",publicKey,(o,r,t,b,x,y)->{throw new AssertionError("Unapproved destination contacted");});
        require(!unapproved.configured(),"Unapproved destination disabled");
        try{unapproved.signIn("synthetic_invitation_code_for_fixture",true,new ScreenAiCloudClient.Control());throw new AssertionError("Unapproved destination accepted");}
        catch(ScreenAiCloudClient.Failure expected){require(expected.status==503,"Unapproved login blocked");}
        ScreenAiCloudClient noGateway=new ScreenAiCloudClient(approved,"",(o,r,h,b,x,y)->{throw new AssertionError("Unconfigured gateway contacted");});
        require(!noGateway.configured(),"Missing gateway credential disables cloud");
        try{noGateway.signIn("synthetic_invitation_code_for_fixture",true,new ScreenAiCloudClient.Control());throw new AssertionError("Missing gateway credential used");}
        catch(ScreenAiCloudClient.Failure expected){require(expected.status==503,"Missing gateway blocked");}
        ScreenAiCloudClient mock=new ScreenAiCloudClient(approved,publicKey,(origin,route,headers,bytes,control,timeout)->{
            calls[0]++;control.check();
            require(approved.equals(origin),"Exact approved origin");
            require((approved+route).equals(ScreenAiCloudPolicy.requestUrl(approved,origin,route)),"Exact function request path");
            require(publicKey.equals(headers.get("apikey"))&&!headers.containsKey("Authorization"),"Public gateway header only");
            JSONObject request=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            require(!request.toString().contains(publicKey)&&!request.toString().contains(privateSession),"Credentials not put in request body");
            if("/v1/session".equals(route)){
                require(headers.size()==1&&!headers.containsKey("X-EdgeSwitch-Session")&&ScreenAiCloudProtocol.keys(request,"inviteCode"),"Invitation schema and no private session");
                return new ScreenAiCloudClient.WireResponse(200,new JSONObject().put("accessToken",privateSession)
                        .put("expiresIn",900).toString());
            }
            require(headers.size()==2&&privateSession.equals(headers.get("X-EdgeSwitch-Session")),"Private session in dedicated header only");
            if("/v1/cancel".equals(route)){
                require(ScreenAiCloudProtocol.keys(request,"requestId"),"Cancel sends no screen content");
                return new ScreenAiCloudClient.WireResponse(200,new JSONObject().put("state","cancelled").toString());
            }
            require("/v1/assist".equals(route)&&Boolean.TRUE.equals(request.get("consent"))
                    &&ScreenAiCloudPolicy.uuid(request.getString("requestId")),"Exact explicit request contract");
            String mode=request.getString("mode"),kind="extract".equals(mode)||"flashcards".equals(mode)?mode:"text";
            Object content="Synthetic output.";
            if("extract".equals(kind))content=new JSONObject().put("fields",new JSONArray().put(new JSONObject().put("label","Topic").put("value","Grammar")));
            if("flashcards".equals(kind))content=new JSONObject().put("cards",new JSONArray().put(new JSONObject().put("front","Question?").put("back","Answer.")));
            if("chat".equals(mode))require(request.getJSONArray("history").length()==1,"Explicitly previewed history");
            return new ScreenAiCloudClient.WireResponse(200,new JSONObject().put("requestId",request.getString("requestId"))
                    .put("kind",kind).put("result",content).put("usage",new JSONObject().put("chargedNeurons",0).put("estimated",true)).toString());
        });
        ScreenAiCloudClient.Control c=new ScreenAiCloudClient.Control();
        try{mock.signIn("synthetic_invitation_code_for_fixture",false,c);throw new AssertionError("Sign in without consent");}
        catch(ScreenAiCloudClient.Failure expected){require(calls[0]==0,"Unconsented login did not call transport");}
        ScreenAiCloudClient.Session session=mock.signIn("synthetic_invitation_code_for_fixture",true,c);
        require(session.ready(),"Short-lived in-memory session");
        try{
            ScreenAiCloudClient anotherProject=new ScreenAiCloudClient(other,publicKey,(o,r,t,b,x,y)->{throw new AssertionError("Session credential leaked across projects");});
            ScreenAiCloudPolicy.Draft summary=draft("summary",Collections.emptyList());
            try{anotherProject.assist(session,summary,summary.requestId(),true,c);throw new AssertionError("Cross-project credential accepted");}
            catch(ScreenAiCloudClient.Failure expected){require(expected.status==401,"Cross-project session refused");}
            anotherProject.cancel(session,summary.requestId(),c);
            try{mock.assist(session,summary,summary.requestId(),false,c);throw new AssertionError("Submit without consent");}
            catch(org.json.JSONException expected){require(calls[0]==1,"No transport before confirmed preview");}
            for(String mode:ScreenAiCloudPolicy.MODES){
                if("visual".equals(mode)||"transcribe".equals(mode))continue;
                List<ScreenAiCloudPolicy.Turn> history="chat".equals(mode)?Collections.singletonList(new ScreenAiCloudPolicy.Turn("user","Older synthetic question")):Collections.emptyList();
                ScreenAiCloudPolicy.Draft d=draft(mode,history);
                ScreenAiCloudProtocol.Result r=mock.assist(session,d,d.requestId(),true,new ScreenAiCloudClient.Control());
                require(!r.plain().isEmpty()&&r.neurons==0&&r.estimated,"Validated result");
            }
            int before=calls[0];ScreenAiCloudClient.Control stopped=new ScreenAiCloudClient.Control();stopped.cancel();
            try{mock.assist(session,summary,summary.requestId(),true,stopped);throw new AssertionError("Stopped request submitted");}
            catch(InterruptedException expected){require(calls[0]==before,"Cancellation gate");}
            mock.cancel(session,summary.requestId(),new ScreenAiCloudClient.Control());
            JSONObject invalid=new JSONObject().put("requestId",summary.requestId()).put("kind","extract").put("result","bad")
                    .put("usage",new JSONObject().put("chargedNeurons",0).put("estimated",true));
            try{ScreenAiCloudProtocol.result(invalid,summary.requestId(),"summary");throw new AssertionError("Wrong response identity/kind accepted");}
            catch(org.json.JSONException expected){}
            ScreenAiCloudClient fail=new ScreenAiCloudClient(approved,publicKey,(o,r,t,b,x,y)->{
                calls[0]++;return new ScreenAiCloudClient.WireResponse(429,"{}");
            });
            before=calls[0];
            try{fail.assist(session,summary,summary.requestId(),true,new ScreenAiCloudClient.Control());throw new AssertionError("Quota error not surfaced");}
            catch(ScreenAiCloudClient.Failure expected){require(expected.status==429&&calls[0]==before+1,"No retry on quota error");}
        }finally{session.close();}
        require(!session.ready()&&session.access(approved)==null,"Token erased on close");
    }
}
