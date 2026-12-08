#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/android/content" "$tmp/android/os" "$tmp/za/co/edgeswitch/sidebar"
cat >"$tmp/android/content/Context.java" <<'JAVA'
package android.content;
public class Context {
 public Context getApplicationContext(){return this;}
}
JAVA
cat >"$tmp/android/os/Looper.java" <<'JAVA'
package android.os;
public class Looper { public static Looper getMainLooper(){return new Looper();} }
JAVA
cat >"$tmp/android/os/Handler.java" <<'JAVA'
package android.os;
import java.util.ArrayDeque;
public class Handler {
 public static final ArrayDeque<Runnable> q=new ArrayDeque<>();
 public Handler(Looper ignored){}
 public void post(Runnable r){q.add(r);}
 public void postDelayed(Runnable r,long n){}
 public void removeCallbacks(Runnable r){q.remove(r);}
 public static void run(){while(!q.isEmpty())q.remove().run();}
}
JAVA
cat >"$tmp/za/co/edgeswitch/sidebar/Driver.java" <<'JAVA'
package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Handler;
import java.util.*;

final class AppLaunch { static final String ROOT_OPT_IN="root"; }
final class EnableCommand { static String[] forPackage(String a,int b){throw new AssertionError("root not requested");} }
final class Ui {
 static boolean authorized=true;
 static Ui prefs(Context c){return new Ui();}
 boolean getBoolean(String key,boolean d){return key.equals("shizuku")&&authorized;}
}
final class EnableRules {
 static final Set<String> enabled=new HashSet<>();
 static final Set<String> installed=new HashSet<>(Arrays.asList("first","second","already","broken"));
 static List<String> helpers(Context c,String p){return Arrays.asList("already","first","second","missing","broken");}
 static boolean enabled(Context c,String p){return enabled.contains(p);}
 static boolean installed(Context c,String p){return installed.contains(p);}
}
final class ShizukuEnable {
 static final String OPT_IN="shizuku";
 static final List<String> calls=new ArrayList<>();
 interface Result{void completed(boolean yes);}
 private final Result result;
 private final String pkg;
 private boolean cancelled;
 ShizukuEnable(Context c,String pkg,Result result){this.pkg=pkg;this.result=result;}
 static boolean allowed(){return true;}
 void start(){calls.add(pkg);new Handler(null).post(()->{
   if(cancelled)return;
   if(!pkg.equals("broken"))EnableRules.enabled.add(pkg);
   result.completed(true);
 });}
 void close(){cancelled=true;}
}
public final class Driver {
 public static void main(String[] args){
   Context c=new Context();
   EnableRules.enabled.add("already");
   List<String> pending=EnableRuleRun.needed(c,"example");
   if(!pending.equals(Arrays.asList("first","second","missing","broken")))throw new AssertionError(pending);
   int[] seen={-1};
   new EnableRuleRun(c,pending,n->{seen[0]=n;
      if(!EnableRules.enabled.containsAll(Arrays.asList("first","second")))throw new AssertionError("launched too early");
   }).start();
   Handler.run();
   if(seen[0]!=2||!ShizukuEnable.calls.equals(Arrays.asList("first","second","broken")))throw new AssertionError();
   EnableRules.enabled.remove("first");
   EnableRuleRun cancelled=new EnableRuleRun(c,Arrays.asList("first"),n->{throw new AssertionError("launch after close");});
   cancelled.start();cancelled.close();Handler.run();
   Ui.authorized=false;
   int before=ShizukuEnable.calls.size();
   new EnableRuleRun(c,Arrays.asList("first"),n->seen[0]=n).start();Handler.run();
   if(seen[0]!=1||before!=ShizukuEnable.calls.size())throw new AssertionError("unexpected authorization");
   System.out.println("PASS: one-way user rule order, verified enabled state, missing helper, cancellation, and no implicit permission.");
 }
}
JAVA
cat >"$tmp/android/os/Process.java" <<'JAVA'
package android.os;
public class Process { public static int myUid(){return 10000;} }
JAVA
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" "$tmp"/android/{content,os}/*.java "$tmp"/za/co/edgeswitch/sidebar/Driver.java src/main/java/za/co/edgeswitch/sidebar/EnableRuleRun.java
java -cp "$tmp" za.co.edgeswitch.sidebar.Driver
python3 - <<'PY'
from pathlib import Path
s=Path('src/main/java/za/co/edgeswitch/sidebar/SidebarService.java').read_text()
assert 'EnableRuleRun.needed(this,pkg)' in s and 'openAfterEnableRule(app,mode)' in s
assert 'private void closePanelWithoutStopping() {\n        cancelEnableRule();' in s
m=Path('src/main/AndroidManifest.xml').read_text()
assert '.EnableRulesActivity" android:exported="false"' in m
print('PASS: only the Sidebar launch path starts rule checks; helper settings are private.')
PY
