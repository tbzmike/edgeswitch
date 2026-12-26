package za.co.edgeswitch.sidebar;

import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** No threads or sockets until an explicit foreground request. No retries, redirects, logging or disk cache. */
final class ScreenAiCloudClient {
    static final class Failure extends Exception{
        final int status;
        Failure(int status){super(message(status));this.status=status;}
    }
    static String message(int status){
        switch(status){
            case 400:return "Check the selected content and instructions.";
            case 401:return "Cloud authorization expired or was refused. Review a new request to reconnect.";
            case 409:return "Request already completed or cancelled. Nothing was replayed.";
            case 413:return "Selected content is too large.";
            case 415:return "Unsupported request format.";
            case 429:return "Cloud allowance or rate limit reached. No automatic retry.";
            case 502:return "Cloud AI did not return a usable result. No action was taken.";
            case 503:return "Cloud AI is not configured or currently unavailable.";
            case 504:return "Cloud AI timed out. No automatic retry.";
            default:return "Cloud request could not complete. It may have counted toward the allowance; no automatic retry.";
        }
    }
    static final class WireResponse {
        final int status;final String body;
        WireResponse(int status,String body){this.status=status;this.body=body;}
    }
    /** Test-only transport injection; production constructor always uses compiled origin and native TLS. */
    interface Transport {
        WireResponse post(String origin,String route,Map<String,String> headers,byte[] body,Control control,int timeout) throws Exception;
    }
    static final class Control {
        private final AtomicBoolean stopped=new AtomicBoolean();
        private HttpURLConnection connection;
        synchronized void attach(HttpURLConnection c)throws InterruptedException{
            if(stopped.get()){c.disconnect();throw new InterruptedException();}
            connection=c;
        }
        synchronized void detach(HttpURLConnection c){if(connection==c)connection=null;}
        void check()throws InterruptedException{if(stopped.get()||Thread.currentThread().isInterrupted())throw new InterruptedException();}
        void cancel(){
            stopped.set(true);
            final HttpURLConnection active;
            synchronized(this){active=connection;connection=null;}
            if(active!=null){
                // Never block the UI thread on a socket's disconnect implementation.
                Thread shutdown=new Thread(active::disconnect,"Screen AI socket cancellation");
                shutdown.setDaemon(true);shutdown.start();
            }
        }
    }
    static final class Session implements AutoCloseable {
        private char[] token;
        private final long expires;
        private final String destination;
        Session(ScreenAiCloudProtocol.Auth auth,String destination){token=auth.token.toCharArray();this.destination=destination;expires=SystemClock.elapsedRealtime()+auth.seconds*1000L;}
        synchronized long remainingMs(){return token==null?0:Math.max(0,expires-SystemClock.elapsedRealtime()-5000);}
        synchronized boolean ready(){return remainingMs()>0;}
        synchronized String access(String requested){return ready()&&destination.equals(requested)?new String(token):null;}
        @Override public synchronized void close(){if(token!=null){Arrays.fill(token,'\0');token=null;}}
    }
    private final String origin,gatewayKey;
    private final Transport transport;
    ScreenAiCloudClient(){this(ScreenAiCloudConfig.origin(),ScreenAiCloudConfig.gatewayKey(),ScreenAiCloudClient::httpsPost);}
    ScreenAiCloudClient(String approvedTestOrigin,String publicGatewayKey,Transport mock){
        origin=ScreenAiCloudPolicy.origin(approvedTestOrigin);gatewayKey=ScreenAiCloudPolicy.gatewayKey(publicGatewayKey);transport=mock;
    }
    boolean configured(){return !origin.isEmpty()&&!gatewayKey.isEmpty();}
    private JSONObject post(String route,String token,JSONObject request,Control control,int timeout)throws Exception{
        if(!configured())throw new Failure(503);
        Map<String,String> headers=ScreenAiCloudPolicy.gatewayHeaders(origin,origin,route,gatewayKey,token);
        if(headers==null)throw new Failure(401);
        control.check();
        byte[] body=request.toString().getBytes(StandardCharsets.UTF_8);
        try{
            WireResponse response=transport.post(origin,route,headers,body,control,timeout);
            control.check();
            if(response==null||response.status!=200)throw new Failure(response==null?0:response.status);
            if(response.body==null||ScreenAiCloudPolicy.bytes(response.body)>128*1024)throw new Failure(502);
            return new JSONObject(response.body);
        }finally{Arrays.fill(body,(byte)0);}
    }
    Session signIn(String code,boolean reviewed,Control control)throws Exception{
        if(!reviewed)throw new Failure(400);
        return new Session(ScreenAiCloudProtocol.auth(post("/v1/session",null,ScreenAiCloudProtocol.login(code),control,20000)),origin);
    }
    Session publicSession(boolean reviewed,Control control)throws Exception{
        if(!reviewed)throw new Failure(400);
        return new Session(ScreenAiCloudProtocol.auth(post("/v1/public-session",null,ScreenAiCloudProtocol.publicLogin(true),control,20000)),origin);
    }
    ScreenAiCloudProtocol.Result assist(Session session,ScreenAiCloudPolicy.Draft draft,String id,boolean reviewed,Control control)throws Exception{
        String token=session==null?null:session.access(origin);
        if(token==null)throw new Failure(401);
        return ScreenAiCloudProtocol.result(post("/v1/assist",token,
                ScreenAiCloudProtocol.request(draft,id,reviewed),control,69000),id,draft.mode);
    }
    /** Optional, best effort on an explicit Stop. No retry/polling and no selected text. */
    void cancel(Session session,String id,Control control)throws Exception{
        String token=session==null?null:session.access(origin);
        if(token!=null)post("/v1/cancel",token,ScreenAiCloudProtocol.cancel(id),control,3000);
    }
    private static WireResponse httpsPost(String origin,String route,Map<String,String> headers,byte[] body,Control control,int timeout)throws Exception{
        String destination=ScreenAiCloudPolicy.requestUrl(ScreenAiCloudConfig.origin(),origin,route);
        if(destination.isEmpty()||headers==null)throw new Failure(503);
        Map<String,String> expected=ScreenAiCloudPolicy.gatewayHeaders(ScreenAiCloudConfig.origin(),origin,route,
                ScreenAiCloudConfig.gatewayKey(),headers.get("X-EdgeSwitch-Session"));
        if(expected==null||!expected.equals(headers))throw new Failure(401);
        HttpsURLConnection http=(HttpsURLConnection)new URL(destination).openConnection();
        control.attach(http);
        try{
            http.setInstanceFollowRedirects(false);http.setUseCaches(false);
            http.setConnectTimeout(Math.min(timeout,12000));http.setReadTimeout(timeout);
            http.setRequestMethod("POST");http.setDoOutput(true);http.setFixedLengthStreamingMode(body.length);
            http.setRequestProperty("Content-Type","application/json; charset=utf-8");
            http.setRequestProperty("Accept","application/json");http.setRequestProperty("Cache-Control","no-store");
            http.setRequestProperty("apikey",expected.get("apikey"));
            String session=expected.get("X-EdgeSwitch-Session");
            if(session!=null)http.setRequestProperty("X-EdgeSwitch-Session",session);
            control.check();
            try(OutputStream stream=http.getOutputStream()){stream.write(body);}
            control.check();
            int status=http.getResponseCode();
            if(status!=200)return new WireResponse(status,"");
            int declared=http.getContentLength();
            if(declared>128*1024)throw new Failure(502);
            String type=http.getContentType();
            if(type==null||!type.toLowerCase(java.util.Locale.ROOT).startsWith("application/json"))throw new Failure(502);
            try(InputStream stream=http.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] chunk=new byte[4096];int n;
                try{
                    while((n=stream.read(chunk))!=-1){
                        control.check();
                        if(out.size()+n>128*1024)throw new Failure(502);
                        out.write(chunk,0,n);
                    }
                    byte[] raw=out.toByteArray();
                    try{
                        String value=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();
                        return new WireResponse(status,value);
                    }finally{Arrays.fill(raw,(byte)0);}
                }finally{Arrays.fill(chunk,(byte)0);}
            }
        }finally{control.detach(http);http.disconnect();}
    }
}
