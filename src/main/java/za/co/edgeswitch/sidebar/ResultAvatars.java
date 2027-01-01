package za.co.edgeswitch.sidebar;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.ContactsContract.Contacts;
import android.widget.ImageView;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Visible-result icons only. Never scans other apps' files or opens contact
 * photos without the existing opt-in. Cached, bounded artwork is RAM-only and
 * released when the panel closes. */
final class ResultAvatars {
    private static final int SIZE=128, MAX_CACHED=64, MAX_QUEUED=24;
    private static final int PUBLIC=0, CONTACT=1, LAUNCHER=2, NOTIFICATION=3;
    static final class Picture {
        final Bitmap bitmap;
        final int source;
        Picture(Bitmap bitmap,int source){this.bitmap=bitmap;this.source=source;}
    }
    private final Context context;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final android.util.LruCache<String,Picture> cache=new android.util.LruCache<>(MAX_CACHED);
    private static final class Pending {
        final List<WeakReference<ImageView>> views=new ArrayList<>();
        java.util.concurrent.Future<?> work;
    }
    private final Map<String,Pending> pending=new HashMap<>();
    private static final class Binding {
        final String identity;final Drawable fallback;
        Binding(String identity,Drawable fallback){this.identity=identity;this.fallback=fallback;}
    }
    private final java.util.WeakHashMap<ImageView,Binding> bound=new java.util.WeakHashMap<>();
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,
            new LinkedBlockingQueue<>(),r->new Thread(r,"EdgeSwitch result icons"));
    private boolean closed;
    private int generation;
    ResultAvatars(Context context){this.context=context.getApplicationContext();}

    void bind(ImageView view,SearchAction action,Drawable fallback){
        view.setImageDrawable(fallback);
        view.setTag(null);
        bound.remove(view);
        if(closed||action==null||(!action.contact&&action.shortcutId()==null))return;
        if(!action.contact&&AppLockController.suppressNotification(context,action.packageName))return;
        // Device art comes directly from the publisher APK, not from the
        // quota-limited launcher APIs or an app process. Older versions fall back.
        if("pulse-provider".equals(action.publisherSource)&&PulseLinks.publishedId(action.packageName,action.shortcutId())
                &&action.publisherIcon().isEmpty())return;
        final String identity=action.contact?action.key:ShortcutSearch.key(action.packageName,action.shortcutId());
        view.setTag(identity);
        bound.put(view,new Binding(identity,fallback));
        if(action.contact&&!ContactSearch.allowed(context))return;
        Picture hit=cache.get(identity);
        if(hit!=null&&allowed(context,hit)){if(hit.bitmap!=null)view.setImageBitmap(hit.bitmap);return;}
        Pending previous=pending.get(identity);
        if(previous!=null){
            previous.views.removeIf(ref->ref.get()==null||ref.get()==view);
            if(previous.views.size()<MAX_QUEUED)previous.views.add(new WeakReference<>(view));
            return;
        }
        if(pending.size()>=MAX_QUEUED)return;
        Pending ticket=new Pending();ticket.views.add(new WeakReference<>(view));pending.put(identity,ticket);
        final int requested=generation;
        ticket.work=worker.submit(()->{
            Picture picture=load(context,action);
            main.post(()->{
                if(closed||requested!=generation||pending.get(identity)!=ticket)return;
                pending.remove(identity);
                if(!allowed(context,picture)||!action.contact&&AppLockController.suppressNotification(context,action.packageName))return;
                cache.put(identity,picture);
                if(picture.bitmap!=null)for(WeakReference<ImageView> ref:ticket.views){
                    ImageView image=ref.get();
                    if(image!=null&&identity.equals(image.getTag()))image.setImageBitmap(picture.bitmap);
                }
            });
        });
    }
    /** A notification callback invalidates its exact shortcut identity only,
     * avoiding address-book thumbnail reloads on ordinary notification posts. */
    boolean invalidate(String key){
        if(key==null){
            // Notification access changed/revoked. Discard only shortcut
            // artwork (including pending work); contact photos have their own grant.
            boolean changed=false;
            java.util.Set<String> keys=new java.util.HashSet<>(cache.snapshot().keySet());
            keys.addAll(pending.keySet());
            for(String row:keys)if(row.startsWith("shortcut:"))changed|=invalidate(row);
            return changed;
        }
        Picture prior=cache.remove(key);
        // Revocation must remove already-painted private artwork immediately,
        // even if ListView defers ordinary visual refresh until scrolling ends.
        for(Map.Entry<ImageView,Binding> row:bound.entrySet()){
            ImageView image=row.getKey();Binding binding=row.getValue();
            if(image!=null&&key.equals(binding.identity)&&key.equals(image.getTag()))
                image.setImageDrawable(binding.fallback);
        }
        Pending task=pending.remove(key);
        if(task!=null&&task.work!=null){task.work.cancel(false);worker.purge();}
        return prior!=null||task!=null;
    }
    void clear(){
        generation++;
        for(Pending ticket:pending.values())if(ticket.work!=null)ticket.work.cancel(true);
        pending.clear();worker.getQueue().clear();cache.evictAll();
        for(Map.Entry<ImageView,Binding> row:bound.entrySet()){
            ImageView image=row.getKey();Binding binding=row.getValue();
            if(image!=null&&binding.identity.equals(image.getTag()))image.setImageDrawable(binding.fallback);
        }
        bound.clear();
    }
    void close(){closed=true;clear();worker.shutdownNow();}

    private static boolean host(Context c){
        try{
            LauncherApps apps=c.getSystemService(LauncherApps.class);
            return apps!=null&&apps.hasShortcutHostPermission();
        }catch(RuntimeException unavailable){return false;}
    }
    private static boolean allowed(Context c,Picture image){
        if(image.source==NOTIFICATION)return PanelNotifications.readable(c);
        if(image.source==CONTACT){
            KeyguardManager lock=c.getSystemService(KeyguardManager.class);
            return ContactSearch.allowed(c)&&lock!=null&&!lock.isKeyguardLocked();
        }
        return image.source!=LAUNCHER||host(c);
    }
    private static Picture bitmap(Drawable drawable,int source){
        if(drawable==null)return null;
        Bitmap b=Bitmap.createBitmap(SIZE,SIZE,Bitmap.Config.ARGB_8888);
        drawable.setBounds(0,0,SIZE,SIZE);
        drawable.draw(new Canvas(b));
        return new Picture(b,source);
    }

    static Picture load(Context c,SearchAction action){
        if(action.contact){
            Picture missing=new Picture(null,CONTACT);
            if(!allowed(c,missing)||action.contactPhoto()==null)return missing;
            // Android supplies the bounded thumbnail, not the full contact photo.
            try(InputStream in=Contacts.openContactPhotoInputStream(c.getContentResolver(),action.contactPhoto(),false)){
                if(in!=null){
                    // Reject malformed or oversized thumbnails before allocating.
                    java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
                    byte[] chunk=new byte[4096];int n;
                    while((n=in.read(chunk))!=-1){
                        if(Thread.currentThread().isInterrupted()||bytes.size()+n>256*1024)return missing;
                        bytes.write(chunk,0,n);
                    }
                    byte[] encoded=bytes.toByteArray();
                    BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
                    BitmapFactory.decodeByteArray(encoded,0,encoded.length,opts);
                    if(opts.outWidth<=0||opts.outHeight<=0||opts.outWidth>4096||opts.outHeight>4096)return missing;
                    opts.inJustDecodeBounds=false;opts.inSampleSize=1;
                    while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>SIZE*2)opts.inSampleSize*=2;
                    Bitmap photo=BitmapFactory.decodeByteArray(encoded,0,encoded.length,opts);
                    if(photo!=null){
                        Bitmap resized=Bitmap.createScaledBitmap(photo,SIZE,SIZE,true);
                        if(resized!=photo)photo.recycle();
                        return new Picture(resized,CONTACT);
                    }
                }
            }catch(java.io.IOException|RuntimeException unavailable){/* Normal missing or revoked contact photo. */}
            return missing;
        }
        if(action.shortcutId()==null)return new Picture(null,PUBLIC);
        if("pulse-provider".equals(action.publisherSource)&&PulseLinks.publishedId(action.packageName,action.shortcutId())){
            Picture device=bitmap(PulseLinks.icon(c,action.publisherIcon()),PUBLIC);
            return device==null?new Picture(null,PUBLIC):device;
        }
        if(PanelNotifications.readable(c))try{
            Icon avatar=PanelNotifications.conversationAvatar(c,action.packageName,action.shortcutId());
            Picture result=avatar==null?null:bitmap(avatar.loadDrawable(c),NOTIFICATION);
            if(result!=null)return result;
        }catch(RuntimeException unavailable){/* Still try the published resource. */}
        if(host(c))try{
            LauncherApps apps=c.getSystemService(LauncherApps.class);
            LauncherApps.ShortcutQuery q=new LauncherApps.ShortcutQuery().setPackage(action.packageName)
                    .setShortcutIds(Collections.singletonList(action.shortcutId())).setQueryFlags(
                            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC|LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                                    |LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            List<ShortcutInfo> list=apps.getShortcuts(q,Process.myUserHandle());
            if(list!=null)for(ShortcutInfo info:list)
                if(action.packageName.equals(info.getPackage())&&action.shortcutId().equals(info.getId())){
                    Picture result=bitmap(apps.getShortcutIconDrawable(info,c.getResources().getDisplayMetrics().densityDpi),LAUNCHER);
                    if(result!=null)return result;
                }
        }catch(RuntimeException unavailable){/* No Android launcher permission. */}
        try{
            int icon=action.declaredIcon();
            // Cached/pinned identities loaded after a cold start do not carry
            // resource IDs. Re-read the exact publisher declaration, not a
            // different shortcut or an arbitrary app icon.
            if(icon==0){
                SearchAction published=ShortcutSearch.staticAction(c,action.packageName,action.shortcutId(),
                        SearchAction.frozen(c,action.packageName));
                if(published!=null)icon=published.declaredIcon();
            }
            Picture result=icon==0?null:bitmap(c.getPackageManager().getDrawable(action.packageName,icon,null),PUBLIC);
            if(result!=null)return result;
        }catch(RuntimeException unavailable){/* App update or freeze may remove icon. */}
        return new Picture(null,PUBLIC);
    }
}
