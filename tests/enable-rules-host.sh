#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/android/content" "$tmp/android/os" "$tmp/android/util" "$tmp/android/widget" "$tmp/za/co/edgeswitch/sidebar"
cat >"$tmp/android/content/Context.java" <<'JAVA'
package android.content;
public class Context {
 public Context getApplicationContext(){return this;}
 public String getPackageName(){return "edge";}
}
JAVA
cat >"$tmp/android/os/Looper.java" <<'JAVA'
package android.os;
public class Looper { public static Looper getMainLooper(){return new Looper();} }
JAVA
cat >"$tmp/android/os/Handler.java" <<'JAVA'
package android.os;
import java.util.concurrent.ConcurrentLinkedQueue;
public class Handler {
 public static final ConcurrentLinkedQueue<Runnable> q=new ConcurrentLinkedQueue<>();
 public Handler(Looper ignored){}
 public void post(Runnable r){q.add(r);}
 public void postDelayed(Runnable r,long n){if(n==1700)q.add(r);}
 public void removeCallbacks(Runnable r){q.remove(r);}
 public static void run(){for(Runnable r;(r=q.poll())!=null;)r.run();}
}
JAVA
cat >"$tmp/za/co/edgeswitch/sidebar/Driver.java" <<'JAVA'
package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Handler;
import java.util.*;

final class ForegroundEnableService { static void confirmedRulesChanged(){} }
final class AutoFreeze { static void rememberChanged(Context c,String pkg){} static boolean rootFallback(Context c){return false;} }
final class RecentDismissPolicy { static boolean validPackage(String p){return p!=null;} }
final class AppLaunch {
 static final String ROOT_OPT_IN="root";
 static final int MATCH_INACTIVE=1;
 static boolean isDisabled(Object pm,Object info){return false;}
}
final class EnableCommand { static String[] forPackage(String a,int b){throw new AssertionError("root not requested");} static String[] forShell(String a,int b){return new String[0];} }
final class Ui {
 static boolean authorized=true;
 static Ui prefs(Context c){return new Ui();}
 String getString(String key,String def){return "test rule";}
 boolean getBoolean(String key,boolean d){return key.equals("shizuku")&&authorized;}
}
final class AccessibilityDemand {
 static final List<String> calls=new ArrayList<>();
 static boolean managed(Context c,String id,String signer){return true;}
 static boolean scopeOnly(Context c,String id){return "scope.owner/.Service".equals(id);}
 static String execute(Context c,Rule r,java.util.function.BooleanSupplier allowed){
   if(!allowed.getAsBoolean())return "cancelled";
   String pkg=AccessibilityKeepAlivePolicy.pkg(r.id);calls.add(pkg);
   return EnableRules.enabled(c,pkg)?null:"frozen";
 }
 static class Rule {
   final String id,signer="test",scope,scopeSigner;final boolean enable;
   Rule(String id,boolean enable){this(id,enable,null);}
   Rule(String id,boolean enable,String scope){this.id=id;this.enable=enable;this.scope=scope;scopeSigner=scope==null?null:String.join("",Collections.nCopies(64,"a"));}
   String token(){return id;} String label(){return id;}
   static Rule parse(String x){return null;}
 }
}
final class AccessibilityKeepAlive { static String signer(Context c,String pkg){return String.join("",Collections.nCopies(64,"a"));} }
final class EnableRules {
 static final Set<String> enabled=new HashSet<>();
 static final Set<String> installed=new HashSet<>(Arrays.asList("first","second","already","broken"));
 static boolean valid(Context c,String p){return p!=null;}
 static boolean allGames(Context c,String p){return false;}
 static Ui prefs(Context c){return new Ui();}
 static String rawRule(Context c,String p){return prefs(c).getString(p,"");}
 static boolean allGames(Context c,String p,String raw){return allGames(c,p);}
 static List<String> helpers(Context c,String p,String raw){return helpers(c,p);}
 static List<AccessibilityDemand.Rule> accessibility(Context c,String p,String raw){return accessibility(c,p);}
 static List<String> disabledGames(Context c,String p){return Arrays.asList("second","first");}
 static List<String> helpers(Context c,String p){return "test.owner".equals(p)||"scope.owner".equals(p)?Collections.emptyList():Arrays.asList("already","first","second","missing","broken");}
 static List<AccessibilityDemand.Rule> accessibility(Context c,String p){return "test.owner".equals(p)?Collections.singletonList(new AccessibilityDemand.Rule("test.owner/.Service",true)):"scope.owner".equals(p)?Collections.singletonList(new AccessibilityDemand.Rule("scope.owner/.Service",true,"shortcut:select_text")):Collections.emptyList();}
 static boolean enabled(Context c,String p){return enabled.contains(p);}
 static boolean installed(Context c,String p){return installed.contains(p);}
 enum HelperState { ENABLED, DISABLED, ABSENT, UNKNOWN }
 static HelperState state(Context c,String p){return enabled(c,p)?HelperState.ENABLED:installed(c,p)?HelperState.DISABLED:HelperState.ABSENT;}
}
final class DhizukuFreezer {
 static boolean owns(Context c,String pkg){return false;}
 static boolean change(Context c,String pkg,String label,boolean freeze,java.util.function.BooleanSupplier allowed){return false;}
}
final class ShizukuEnable {
 static final String OPT_IN="shizuku";
 static final List<String> calls=new ArrayList<>();
 static int binds;
 static boolean oldDisconnect;
 interface Result{void completed(boolean yes);}
 private final Result result;
 private final List<String> pkgs;
 private boolean cancelled;
 ShizukuEnable(Context c,List<String> pkgs,Result result){this.pkgs=pkgs;this.result=result;}
 static boolean automaticAllowed(Context c){return Ui.authorized;}
 static boolean allowed(){return true;}
 static boolean available(){return Ui.authorized;}
 static boolean automaticOptIn(Context c){return Ui.authorized;}
 void start(){binds++;calls.addAll(pkgs);new Handler(null).post(()->{
   if(cancelled)return;
   if(oldDisconnect){oldDisconnect=false;result.completed(false);return;}
   for(String pkg:pkgs)if(!pkg.equals("broken"))EnableRules.enabled.add(pkg);
   result.completed(true);
 });}
 void close(){cancelled=true;}
}
final class EnableRuleReport {
 static final String LAUNCH="launch",TEST="test",HANDOFF="handoff",DETECTION="detect",GAMES_FAILED="games",DHIZUKU_FAILED="dhizuku",
     NO_ACCESS="off",SHIZUKU_FAILED="shizuku",UNAVAILABLE="offline",PERMISSION="permission",
     NOT_FOUND="missing",ROOT_FAILED="root",TIMEOUT="timeout";
 static int lastVerified,lastSkipped;
 static String lastFailure;
 static boolean saved,cancelled;
 private int verified,skipped;
 private String failure;
 EnableRuleReport(String owner,String rule,String source){}
 void verified(){verified++;}
 void accessibilityVerified(){}
 void skipped(String name){skipped++;}
 void failed(String name,String why,int count){failure=why;}
 void save(Context c,boolean cancelled){saved=true;EnableRuleReport.cancelled=cancelled;lastVerified=verified;lastSkipped=skipped;lastFailure=failure;}
 static void clear(Context c,String owner){}
}
public final class Driver {
 public static void main(String[] args) throws Exception {
   Context c=new Context();
   EnableRules.enabled.add("already");
   List<String> pending=EnableRuleRun.needed(c,"example");
   if(!pending.equals(Arrays.asList("first","second","missing","broken")))throw new AssertionError(pending);
   int[] seen={-1};
   new EnableRuleRun(c,pending,n->{seen[0]=n;
      if(!EnableRules.enabled.containsAll(Arrays.asList("first","second")))throw new AssertionError("launched too early");
   }).start();
   Handler.run();
   if(ShizukuEnable.binds!=1||seen[0]!=2||!ShizukuEnable.calls.equals(Arrays.asList("first","second","broken")))throw new AssertionError();
   EnableRules.enabled.remove("first");
   EnableRuleRun cancelled=new EnableRuleRun(c,Arrays.asList("first"),n->{throw new AssertionError("launch after close");});
   cancelled.start();cancelled.close();Handler.run();
   Ui.authorized=false;
   int before=ShizukuEnable.calls.size();
   new EnableRuleRun(c,Arrays.asList("first"),n->seen[0]=n).start();Handler.run();
   if(seen[0]!=1||before!=ShizukuEnable.calls.size())throw new AssertionError("unexpected authorization");
   Ui.authorized=true;
   ShizukuEnable.calls.clear();
   EnableRules.enabled.remove("second");
   seen[0]=-1;
   new EnableRuleRun(c,Arrays.asList("first"),"any.owner",n->seen[0]=n).start();
   for(int i=0;i<60&&seen[0]<0;i++){Handler.run();Thread.sleep(5);}
   if(ShizukuEnable.binds!=2||seen[0]!=0||!ShizukuEnable.calls.equals(Arrays.asList("first","second")))throw new AssertionError("game discovery or dedupe");
   Ui.authorized=false;
   EnableRules.enabled.remove("first");
   EnableRules.enabled.add("missing");
   EnableRules.enabled.add("broken");
   EnableRuleRun.forRule(c,"test",EnableRuleReport.TEST,n->seen[0]=n).start();
   Handler.run();
   if(seen[0]!=1||!EnableRuleReport.saved||!EnableRuleReport.NO_ACCESS.equals(EnableRuleReport.lastFailure))
       throw new AssertionError("missing access diagnostic");
   Ui.authorized=true;
   EnableRuleRun.forLaunch(c,"test",n->seen[0]=n).start();
   Handler.run();
   if(seen[0]!=0||EnableRuleReport.lastVerified!=1||EnableRuleReport.lastFailure!=null)
       throw new AssertionError("verified success diagnostic");
   if(EnableRuleRun.forLaunch(c,"test",n->{throw new AssertionError();})!=null||EnableRuleReport.lastVerified!=0)
       throw new AssertionError("already enabled");
   EnableRules.enabled.remove("first");
   ShizukuEnable.oldDisconnect=true;
   int priorBinds=ShizukuEnable.binds;
   seen[0]=-1;
   EnableRuleRun.forRule(c,"test",EnableRuleReport.HANDOFF,n->seen[0]=n).start();
   Handler.run();
   if(seen[0]!=0||ShizukuEnable.binds!=priorBinds+2||!EnableRules.enabled.contains("first"))
       throw new AssertionError("handoff did not recover from the previous Shizuku bind disconnect");
   EnableRules.enabled.remove("missing");
   int beforeMissing=ShizukuEnable.binds;
   if(EnableRuleRun.forRule(c,"test",EnableRuleReport.DETECTION,n->{throw new AssertionError("unneeded worker");})!=null||
         EnableRuleReport.lastSkipped!=1||ShizukuEnable.binds!=beforeMissing)throw new AssertionError("missing passive helper must be skipped");
   seen[0]=-1;
   EnableRuleRun.forLaunch(c,"test",n->seen[0]=n).start();Handler.run();
   if(seen[0]!=1||!EnableRuleReport.NOT_FOUND.equals(EnableRuleReport.lastFailure))throw new AssertionError("explicit dependency safety regressed");
   EnableRules.enabled.remove("first");
   seen[0]=-1;
   EnableRuleRun.forRule(c,"test",EnableRuleReport.DETECTION,n->seen[0]=n).start();Handler.run();
   if(seen[0]!=0||EnableRuleReport.lastVerified!=1||EnableRuleReport.lastSkipped!=1)throw new AssertionError("mixed missing and disabled helpers");
   EnableRules.installed.add("test.owner");
   seen[0]=-1;
   EnableRuleRun.forRule(c,"test.owner",EnableRuleReport.TEST,n->seen[0]=n).start();
   for(int i=0;i<60&&seen[0]<0;i++){Handler.run();Thread.sleep(5);}
   if(seen[0]!=1||EnableRules.enabled(c,"test.owner"))throw new AssertionError("service rule test thawed app solely for access");
   seen[0]=-1;
   EnableRuleRun.forLaunch(c,"test.owner",n->seen[0]=n).start();
   for(int i=0;i<60&&seen[0]<0;i++){Handler.run();Thread.sleep(5);}
   if(seen[0]!=0||!EnableRules.enabled(c,"test.owner"))throw new AssertionError("real launch did not thaw owner before its service action");
   EnableRules.installed.add("scope.owner");
   int beforeScoped=AccessibilityDemand.calls.size();
   if(EnableRuleRun.forLaunch(c,"scope.owner","shortcut:other_tool",n->seen[0]=n)!=null
           ||EnableRuleRun.forRule(c,"scope.owner",EnableRuleReport.DETECTION,n->seen[0]=n)!=null
           ||AccessibilityDemand.calls.size()!=beforeScoped)throw new AssertionError("Scoped rule fell back to package-only trigger");
   seen[0]=-1;
   EnableRuleRun.forLaunch(c,"scope.owner","shortcut:select_text",n->seen[0]=n).start();
   for(int i=0;i<60&&seen[0]<0;i++){Handler.run();Thread.sleep(5);}
   if(seen[0]!=0||!EnableRules.enabled(c,"scope.owner")||AccessibilityDemand.calls.size()!=beforeScoped+1)throw new AssertionError("Exact scoped launch action did not run after thaw");
   System.out.println("PASS: scoped rule matches exact publisher ID, not unrelated tool or passive package event.");
   System.out.println("PASS: deliberate owner launch thaw precedes configured accessibility action; test action cannot thaw solely for accessibility.");
   System.out.println("PASS: missing passive helper skipped without a provider; explicit dependency remains fail-closed; real disabled helper still enabled.");
   System.out.println("PASS: incoming handoff retries the authorized helper once after a Shizuku disconnect.");
   System.out.println("PASS: one-way user rule order, verified enabled state, missing helper, cancellation, and no implicit permission.");
 }
}
JAVA
cat >"$tmp/android/os/Process.java" <<'JAVA'
package android.os;
public class Process { public static int myUid(){return 10000;} }
JAVA
cat >"$tmp/android/util/Log.java" <<'JAVA'
package android.util;
public class Log { public static int i(String tag,String text){return 0;} }
JAVA
cat >"$tmp/android/widget/Toast.java" <<'JAVA'
package android.widget;
public class Toast {
 public static final int LENGTH_LONG=1;
 public static Toast makeText(android.content.Context c,String t,int duration){return new Toast();}
 public void show(){}
}
JAVA
cat >"$tmp/android/os/SystemClock.java" <<'JAVA'
package android.os;
public class SystemClock { public static long elapsedRealtime(){return System.nanoTime()/1000000;} }
JAVA
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" "$tmp"/android/{content,os,util,widget}/*.java "$tmp"/za/co/edgeswitch/sidebar/Driver.java src/main/java/za/co/edgeswitch/sidebar/EnableRuleRun.java src/main/java/za/co/edgeswitch/sidebar/AccessibilityKeepAlivePolicy.java src/main/java/za/co/edgeswitch/sidebar/AccessibilityRuleScope.java
java -cp "$tmp" za.co.edgeswitch.sidebar.Driver
python3 - <<'PY'
from pathlib import Path
s=Path('src/main/java/za/co/edgeswitch/sidebar/SidebarService.java').read_text()
assert 'EnableRuleRun.forLaunch(this,pkg' in s and 'openAfterEnableRule(app,mode)' in s
assert 'runLaunchRule(item,()->openNativePopupAfterRule(item))' in s
assert 'cancelEnableRule();' in s.split('private void closePanelWithoutStopping() {',1)[1].split('private ',1)[0]
m=Path('src/main/AndroidManifest.xml').read_text()
assert '.EnableRulesActivity"' in m and 'android:exported="false"' in m.split('.EnableRulesActivity"',1)[1].split('/>',1)[0]
src=Path('src/main/java/za/co/edgeswitch/sidebar')
gate=(src/'EnableActivity.java').read_text()
assert 'EnableRuleRun.forRule(this,pkg,AccessibilityDemand.route(target,shortcut),EnableRuleReport.HANDOFF' in gate
assert 'EnableRuleRun.forLaunch(this,pkg,AccessibilityDemand.route(app.name,app.action)' in s
assert gate.index('if(awaitHandoffHelpers())return true;') < gate.index('if(!MailLinkRouting.open')
assert 'if(!fileStillAvailable()){finish();return true;}' in gate
assert 'handoffRule.close();' in gate and 'rule.equals(handoffRuleSnapshot)' in gate
for name in ('IncomingRouteActivity','ShareWithActivity','OpenWithActivity'):
    assert 'EnableRules.configured(this,' in (src/(name+'.java')).read_text()
print('PASS: panel and Android handoffs use configured rules; no exported rule runner.')
PY

if [[ -n ${ANDROID_JAR:-} ]]; then
    cat > "$tmp/GameMetadataTest.java" <<'JAVA'
package za.co.edgeswitch.sidebar;
import android.content.pm.ApplicationInfo;
public class GameMetadataTest {
 public static void main(String[] args) {
  if(!EnableRules.isGame(ApplicationInfo.CATEGORY_GAME,0))throw new AssertionError("current game marker");
  if(!EnableRules.isGame(ApplicationInfo.CATEGORY_UNDEFINED,ApplicationInfo.FLAG_IS_GAME))throw new AssertionError("old game marker");
  if(EnableRules.isGame(ApplicationInfo.CATEGORY_VIDEO,0))throw new AssertionError("non-game");
  if(EnableRules.isGame(ApplicationInfo.CATEGORY_UNDEFINED,0))throw new AssertionError("unmarked app");
  System.out.println("PASS: current and legacy Android game metadata, no name guesses.");
 }
}
JAVA
    mkdir "$tmp/metadata"
    java -m jdk.compiler/com.sun.tools.javac.Main -cp "$ANDROID_JAR:$tmp" -sourcepath "$tmp/metadata" -d "$tmp/metadata"       src/main/java/za/co/edgeswitch/sidebar/EnableRules.java "$tmp/GameMetadataTest.java"
    java -cp "$tmp/metadata:$ANDROID_JAR:$tmp" za.co.edgeswitch.sidebar.GameMetadataTest
fi
