package za.co.edgeswitch.sidebar;

import android.app.BroadcastOptions;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;

final class ShortcutMenuRequest {
    interface Reply {void received(int code,Bundle data);}
    private ShortcutMenuRequest() {}
    static void send(Context c,Handler main,String publisher,String id,Reply reply) {
        long issued=SystemClock.elapsedRealtime();
        try {
            BroadcastOptions options=BroadcastOptions.makeBasic();
            options.setShareIdentityEnabled(true);
            Intent request=new Intent("za.co.edgeswitch.sidebar.action."+(id==null?"LIST_APP_SHORTCUTS":"OPEN_APP_SHORTCUT"))
                    .setPackage(NativeSplitRequest.LAUNCHER).putExtra("publisher",publisher)
                    .putExtra("issued",issued);
            if(id!=null) request.putExtra("id",id);
            c.sendOrderedBroadcast(request,null,options.toBundle(),new BroadcastReceiver() {
                @Override public void onReceive(Context context,Intent ignored) {
                    if(SystemClock.elapsedRealtime()-issued<=3000) reply.received(getResultCode(),getResultExtras(false));
                    else reply.received(0,null);
                }
            },main,0,null,null);
        } catch(RuntimeException unavailable) { reply.received(0,null); }
    }
}
