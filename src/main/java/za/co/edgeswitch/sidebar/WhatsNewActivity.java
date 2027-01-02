package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Release guide with explicit links to existing settings and panel entry points. */
public final class WhatsNewActivity extends Activity {
    private Ui.Palette colors;
    private LinearLayout body;
    private TextView engineTip;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(colors.bg);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,20);body.setPadding(pad,pad,pad,pad);
        if(Build.VERSION.SDK_INT>=30)scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            body.setPadding(pad+safe.left,pad+safe.top,pad+safe.right,pad+safe.bottom);return insets;
        });else scroll.setFitsSystemWindows(true);
        scroll.addView(body);
        String version=WhatsNew.version(this);
        heading("What's new in EdgeSwitch "+version,26);
        info("Try the changes directly from the guide. You can return to What's new or Update log from EdgeSwitch Settings anytime.");
        button("Done",true,this::finish);
        button("Update log · all documented releases",false,()->startActivity(new Intent(this,ReleaseLogActivity.class)));
        if("1.0.84".equals(version)||"1.0.85".equals(version)||"1.0.86".equals(version)){
            button("Open Screen AI settings",false,()->startActivity(new Intent(this,ScreenAiSettingsActivity.class)));
            button("Open Recents",false,()->panel(true));
        }
        if(externalShizukuInstalled()){
            info("Separate Shizuku detected. Consider switching to our built-in engine. Test the built-in engine first before removing your separate manager.");
            button("Set up built-in engine",false,()->EmbeddedEngineEntry.open(this));
        }
        // Add a version-specific guide to this activity whenever a new release is prepared.
        // Other installed versions can still display their matching notes below without stale claims.
        if("1.0.134".equals(version)){
            heading("215 explained ADB command presets",19);
            info("Search the preset catalogue by a question, command or category. Choose an app or file path when requested, then review and tap Run. Search ADB presets directly from any panel mode; with the optional semantic model and phone features enabled, Exact and HNSW find commands by meaning without rebuilding the preset index.");
            button("Open ADB Shell",false,()->startActivity(new Intent(this,LocalShellActivity.class)));
        }
        if("1.0.133".equals(version)){
            heading("ADB Shell · Shizuku",19);
            info("Run local Android commands with your authorized Shizuku connection. Examples, live output, Logcat presets, bookmarks, optional local history, output filter, copy and text-file export. No PC or extra terminal app required. Commands only run explicitly and stop when you leave the shell.");
            button("Open ADB Shell",false,()->startActivity(new Intent(this,LocalShellActivity.class)));
        }
        if("1.0.132".equals(version)){
            heading("Window controls for every link",19);
            info("Popup and split-screen buttons remain visible and selectable in all link chooser rows, including frozen apps and browsers, while the authorized window engine connects. A tap requests that exact destination. The chooser retries unavailable task checks and reports the result; Android still determines whether a particular device and app can open in a separate window.");
        }
        if("1.0.131".equals(version)){
            heading("App Lock removed",19);
            info("App Lock is no longer included. Previously protected apps will open without EdgeSwitch App Lock authentication, and notifications previously hidden by App Lock may now be visible. Your Android screen lock, Lock Freezer on entry, existing freeze rules and other EdgeSwitch settings are unchanged.");
        }
        if("1.0.121".equals(version)){
            heading("Accessibility Keep Alive after ordinary thaw",19);
            info("Previously selected, authorized and connected services can keep their Android authorization while frozen. If the app genuinely thaws and the authorization is still unchanged, the existing opt-in one-time restart can reconnect a disconnected service; no separate revoke toggle or exact launch rule is required. Manual revocation, changed identity, unverified state and global accessibility off remain protected. Android controls actual binding; a sole or restricted service may still need manual reconnect.");
            button("Accessibility Keep Alive",false,()->startActivity(new Intent(this,AccessibilityKeepAliveActivity.class)));
        }
        if("1.0.120".equals(version)){
            heading("More reliable authorized engine on older Android",19);
            info("When Android removes the isolated engine manager process while its authorized built-in shell engine stays running, EdgeSwitch checks the existing manager identity and prepares only its existing binder for an approved user-service launch. No new permission, polling, or force-stop bypass.");
            heading("GPS and mobile data compatibility",19);
            info("Keep GPS on remains available on Android 11 and later. Keep mobile data on requires Android 13 or later: older releases cannot safely prove current cellular registration without access to location-bearing data. New mobile-data opt-ins are unavailable there; previously saved choices are paused and can be cleared. No data, roaming, Wi-Fi, SIM or administrative setting is changed when eligibility is unknown. Android 13 may require reopening EdgeSwitch after an update; its package-replacement and intentional stop exit reasons can be indistinguishable. Manufacturer-specific policies can still restrict both guards.");
            button("Keep GPS and mobile data on",false,()->startActivity(new Intent(this,KeepLocationActivity.class)));
        }
        if("1.0.119".equals(version)||"1.0.120".equals(version)){
            heading("More reliable System Auto Freeze",19);
            info("System apps are checked against Android’s critical roles before freezing: dialer, emergency calling, SMS, Home, input methods and administrators. Protected selections can be removed safely. Android package state is confirmed after a command; pending or unverified changes are not retried through another provider. A secure screen lock remains required for scheduled system-app freezing; ordinary user-app settings and all existing exceptions remain. Android restrictions may still prevent changes. Existing authorized thaw remains available.");
            button("Auto Freeze",false,()->startActivity(new Intent(this,AutoFreezeActivity.class)));
        }
        if("1.0.117".equals(version)||"1.0.118".equals(version)){
            heading("Keep GPS on",19);
            info("The optional default-off Keep GPS on switch uses already-authorized built-in Shizuku to restore Android’s master Location setting after you turn it off. No actual location readings or polling. Turn the guard off in Settings or its notification before intentionally keeping Location off. Android/OEM restrictions can prevent restoration.");
            button("Keep GPS on",false,()->startActivity(new Intent(this,KeepLocationActivity.class)));
            if("1.0.118".equals(version)){
                heading("Keep mobile data on",19);
                info("Independent default-off built-in Shizuku guard for the verified default active SIM. It may use mobile plan data; it never changes roaming, Wi-Fi, airplane mode or default SIM. Pauses when roaming, SIM identity or Android restrictions are uncertain. Idle sleep skips mobile data disable while this guard is enabled; other rules remain intact.");
                button("Keep mobile data on",false,()->startActivity(new Intent(this,KeepLocationActivity.class).putExtra("show_mobile_data",true)));
                heading("Recover sidebar after unexpected close",19);
                info("A previously enabled sidebar stays active after Recents dismissal and requests Android-managed recovery after unexpected process death. Search Recover sidebar after unexpected close to opt out. Existing optional authorized Shizuku watchdog remains separate. Manual Stop stays off; true Android Force stop prevents self-restart until explicitly reopening the app.");
                heading("Automatic sidebar recovery after app updates",19);
                info("Previously enabled sidebar resumes after an app update by default, without opening Settings. Search Resume sidebar after updates to opt out. Restart/boot settings, manual Stop, Android permissions and the existing embedded-engine recovery settings remain separate.");
            }
        }
        if("1.0.116".equals(version)||"1.0.117".equals(version)||"1.0.118".equals(version)){
            heading("Accessibility on demand",19);
            info("After you authorize a service in Android Settings, select its exact entry in Accessibility Keep Alive and allow on-demand management. Enable or disable it directly, or add the exact service as an Enable rule action. Optionally revoke only after the app really freezes, then restore on verified thaw or through a selected exact shortcut/activity rule. Other services and freezer exceptions are not changed. Cold Freezer entries register selected-service observation before capturing the actual freeze. If Android reports a restored scoped service disconnected, explicitly allow the optional one-time verified-thaw restart. Android policy or lost proof may require manual authorization again.");
            button("Accessibility Keep Alive",false,()->startActivity(new Intent(this,AccessibilityKeepAliveActivity.class)));
            button("Enable rules",false,()->startActivity(new Intent(this,EnableRulesActivity.class)));
            heading("Removable storage and file selection",19);
            info("Removable memory cards are listed in Files → Storage; select files individually or all in the current listing to share, archive, rename, copy, move, inspect or delete as supported. Swipe across non-running cards to change tabs; green-dot cards retain their existing eligible close gesture.");
            button("Open panel",false,()->panel(true));
        }
        if("1.0.115".equals(version)){
            heading("Memory cards in Files",19);
            info("Open Files, then the Storage menu (three horizontal lines). Android-reported removable storage is listed separately from internal storage. A mounted readable card opens directly. If Android restricts direct access, choose a folder on that card through Android's native picker. Removed or read-only media are handled without broadening access. Adopted private storage may appear as internal storage.");
            button("Open panel",false,()->panel(true));
        }
        if("1.0.112".equals(version)){
            heading("Swipe on cards to switch tabs",19);
            info("In Full and Compact, swipe left or right across the body of any card without a visible green running dot, even in a full Recents list. Left goes to the next visible tab; right goes to the previous one. Empty-space swipes still work. A green-dot card never changes tabs: it can close an eligible background task only, subject to the existing Android protection checks. If closing is unsupported or unsafe it does nothing. Buttons and shortcuts keep their taps, long presses and vertical scrolling; Simple has no hidden tabs.");
            button("Open Recents",false,()->panel(true));
        }
        if("1.0.111".equals(version)){
            heading("Smoother floating panel",19);
            info("The established entrance rendering, direction, speed, card style and icon sizes remain unchanged. Performance work is confined to reducing repeated row binding, layout and package-state reads around animation and scrolling. Frozen/running badges use bounded background package-state reads; explicit actions still verify Android state. Advisory background package checks wait until the entrance and active scrolling finish. Recycled rows retain their controls and normal icon artwork when unchanged, avoiding repeated allocations. Scrolling no longer performs viewport repair while a finger or fling is active. Existing history, settings and controls remain.");
            button("Open panel",false,()->panel(true));
        }
        if("1.0.110".equals(version)){
            heading("Fewer background helper checks",19);
            info("An uninstalled helper is marked not installed and skipped by automatic app-launch detection, with details in Enable rules instead of a repeated permission toast. The saved rule remains editable. Direct EdgeSwitch launches and manual tests still require every configured helper. Package changes re-enable immediate detection; duplicate window events and warnings are coalesced. Paused Keep Alive selections no longer run verification, and idle probes no longer bind Shizuku just to check an unused exception.");
            button("Enable rules",false,()->startActivity(new Intent(this,EnableRulesActivity.class)));
            heading("Freezer quick controls",19);
            info("The panel’s Freeze All and Defrost All now follow your Lock Freezer on entry option for user apps. If Off, no device credential is needed while the phone is unlocked; if On, Android authentication is still required. Independently protected system apps still require native authentication.");
            button("Auto Freeze",false,()->startActivity(new Intent(this,AutoFreezeActivity.class)));
        }
        if("1.0.109".equals(version)||"1.0.110".equals(version)){
            heading("Optional one-time accessibility restart",19);
            info("For an armed selected service, you can explicitly allow one disable/re-enable if Android still reports it disconnected after a verified thaw. Another authorized service must already be connected; Android policy, consent and the exact authorization list must remain unchanged. Never restarts a frozen app, changes global accessibility or repeatedly retries. Copy Keep Alive diagnostics shows actual post-restart connection.");
            button("Accessibility Keep Alive",false,()->startActivity(new Intent(this,AccessibilityKeepAliveActivity.class)));
        }
        if("1.0.108".equals(version)||"1.0.109".equals(version)){
            heading("Swipe between visible tabs",19);
            info("Swipe left or right in empty list space outside app cards. Full changes to the next or previous visible tab; Compact uses its Recent and Running buttons when shown. Simple has no hidden tab navigation. Swipe on a closable background app card still closes the app rather than changing tabs. No gesture wraps around.");
            button("Open Recents",false,()->panel(true));
        }
        if("1.0.107".equals(version)||"1.0.108".equals(version)||"1.0.109".equals(version)){
            heading("Accessibility Keep Alive and Freezer",19);
            info("Selecting a service does not exempt its application from freezing. Existing notification, foreground, Bluetooth and other rules still apply. Copy Keep Alive diagnostics now shows the last selected-app automatic/manual freeze decision and whether a prior authorization was captured. If consent is not armed, authorize the exact service in Android Accessibility and return to tap Resume before freezing. Android still controls actual service connection; uncertain permission changes are never silently reversed.");
            button("Accessibility Keep Alive",false,()->startActivity(new Intent(this,AccessibilityKeepAliveActivity.class)));
            button("Auto Freeze settings",false,()->startActivity(new Intent(this,AutoFreezeActivity.class)));
        }
        if("1.0.97".equals(version)){
            heading("Automatically add new apps to Freezer",19);
            info("In Auto Freeze, enable Automatically add new apps to Freezer to enroll future eligible user-installed apps. Existing apps, updates and protected system roles are not automatically selected. Apps still follow your normal screen-off schedule and exceptions.");
            button("Auto Freeze settings",false,()->startActivity(new Intent(this,AutoFreezeActivity.class)));
        }
        if("1.0.96".equals(version)){
            heading("Faster floating panel",19);
            info("Full, Compact and Simple retain up to 1,000 launches, with your chosen 1–100 Recents display limit. Visible icons load without blocking the first panel frame; existing shortcuts, search, freeze and window actions remain available. No setup changes are needed.");
            button("Open Recents",false,()->panel(true));
        }
        if("1.0.95".equals(version)||"1.0.96".equals(version)){
            heading("Bluetooth connection exceptions",19);
            info("Apps selected to enable on a Bluetooth connection now stay exempt from Auto Freeze while the device remains connected, even with the screen off. Other apps follow their normal settings. Existing disconnect actions and manual controls are unchanged. Existing rules work automatically. In Auto Freeze → Except for, Apps enabled by Bluetooth rules is on by default and can be turned off.");
            button("Auto Freeze exceptions",false,()->startActivity(new Intent(this,AutoFreezeActivity.class)));
            button("Bluetooth rules",false,()->startActivity(new Intent(this,EnableRulesActivity.class)));
        }
        if("1.0.94".equals(version)){
            heading("Automatic update notifications",19);
            info("EdgeSwitch checks the official GitHub release metadata about once per day when Android allows a connected background job. It notifies once per new verified release. Tap the alert to open the built-in updater. No automatic downloads or installations. Open Check for updates to turn alerts off or allow notification permission.");
            button("Check for updates",false,()->startActivity(new Intent(this,UpdateActivity.class)));
        }
        if("1.0.93".equals(version)){
            heading("Longer history and persistent remote search",19);
            info("EdgeSwitch retains the newest 1,000 distinct launches separately from the 1–100 Recents display limit. Saved remote shortcuts remain searchable independently of history. A temporarily unavailable Tebza IR publisher keeps its last verified names; actual deletions are removed when the publisher is available again. Updated Tebza IR publishes device-specific remote artwork.");
            button("Recents settings",false,()->settings("Recents limit"));
            button("Open Search phone",false,()->panel(false));
        }
        if("1.0.91".equals(version)){
            heading("Faster panel and app launching",19);
            info("Full, Compact and Simple reuse compatible card layouts and avoid repeated icon and shortcut work. Search and launch as usual; no new setting required. Tebza IR still refreshes when opening the panel and valid app shortcuts stay searchable.");
            button("Open panel",false,()->panel(false));
        }
        if("1.0.90".equals(version)){
            heading("Search named Tebza IR remotes",19);
            info("Install Tebza IR (formerly Pulse IR) and save your remotes. Opening the panel refreshes Tebza IR's published remote names. Hold the shortcuts button or tap Refresh app shortcuts in Settings for a full shortcut refresh. Search a remote by its exact saved name or search its features and settings. Tap the result to open the exact destination, even if the app needs to be unfrozen first.");
            button("Refresh app shortcuts settings",false,()->settings("Refresh app shortcuts"));
            button("Open panel",false,()->panel(false));
        }
        if("1.0.89".equals(version)){
            heading("Action-first Screen AI",19);
            info("After reading an authorized screen, directly tap AI Summary, AI Writer, Chat Screen, Read aloud, Smart extract, Save content, Create flashcards or Custom actions. View or edit captured screen text only when needed. More tools contains translation, AI extraction, Info Vault, saved conversations and flashcards.");
            button("Screen AI settings",false,()->startActivity(new Intent(this,ScreenAiSettingsActivity.class)));
            button("Open panel",false,()->panel(false));
        }
        if("1.0.88".equals(version)){
            heading("Screen AI reads the current screen",19);
            info("On Android 14+, open Screen AI over a supported app. If permission is missing, tap Enable screen reading and choose Allow supported apps, then enable EdgeSwitch Screen AI in Android Accessibility. Return to the original app and tap Screen AI to read visible text and use Summary or Ask about screen. You can choose individual apps instead. No background reading or automatic cloud upload; Android-protected and sensitive screens remain blocked.");
            button("Open Screen AI settings",false,()->startActivity(new Intent(this,ScreenAiSettingsActivity.class)));
            button("Open panel",false,()->panel(false));
        }
        if("1.0.87".equals(version)){
            heading("Refresh app shortcuts",19);
            info("In Settings, select Refresh app shortcuts, or hold the Show/Hide app shortcuts button in any panel mode. This rescans available publisher shortcuts without rebuilding semantic indexes. A tap still only changes inline visibility; valid shortcuts remain searchable. Hold AI to refresh apps, descriptions, settings, shortcuts, and semantic/HNSW indexes together.");
            button("Refresh app shortcuts settings",false,()->settings("Refresh app shortcuts"));
            button("Open panel",false,()->panel(false));
        }
        if("1.0.86".equals(version)){
            heading("Free Screen AI without signing in",19);
            info("Screen AI tools are ready on a fresh install. Open the sidebar → Screen AI → Cloud tools → choose an action → Review cloud request → Send to cloud AI. No account or invitation code is required. Public use shares a limited free allowance. No automatic reading or background network work; optional foreground screen reading still requires Android authorization.");
            button("Screen AI settings",false,()->startActivity(new Intent(this,ScreenAiSettingsActivity.class)));
        }
        if("1.0.85".equals(version)){
            heading("Screen AI popup privacy and sign-in",19);
            info("Screenshots of Screen AI work by default. To block them, open Screen AI settings and turn on Protect Screen AI from screenshots. Other apps' secure windows are unaffected. The invitation session now survives closing and reopening the popup until expiry, sign-out, screen-off or the app process ending. Your invitation remains masked and is not saved.");
        }
        if("1.0.84".equals(version)||"1.0.85".equals(version)){
            heading("Screen AI · optional offline tools",19);
            info("Open Screen AI settings and enable Show Screen AI tools in the sidebar. The separate Screen AI action appears in Full, Compact and Simple. Enter text, use Android selection or Share, then read aloud with an installed offline voice, extract information to copy or save text to Read later.");
            info("On Android 14+, optionally enable Read permitted foreground screens, approve the separate Android Accessibility service and individually allow apps. A tap reads only the current permitted screen after Android's protection check. Android 11–13 use manual, selected or shared text.");
            info("Cloud AI text pilot uses Groq through Supabase. It is separately off by default and requires a private invitation; review and consent for each request. Local prompts and flashcards are available. Cloud text actions include summary, writing, translation, chat, extraction and generated flashcards. No unrestricted public access, image/audio uploads or automatic sending. Screen AI is distinct from semantic search and never runs background reading or inference.");
        }
        if("1.0.83".equals(version)){
            heading("Faster, cleaner Files",19);
            info("Browse large directories with progressively loaded rows. Tap Storage to choose an accessible folder, the search icon to search, or Files options for sort/filter, refresh and floating/full screen. Recents groups recently changed files by date. Visible thumbnails and counts load as you browse.");
            button("Open Files",false,()->startActivity(new Intent(this,FilesActivity.class)));
        }
        if("1.0.82".equals(version)||"1.0.83".equals(version)){
            heading("Universal Recents",19);
            info("Open a search result, including a setting, feature or app-published shortcut. Find it again in Recents in Full, Compact or Simple. Tap it to reopen the exact supported action.");
            button("Open Recents",false,()->panel(true));
            heading("Deeper Android settings and native icons",19);
            info("Search for a device setting such as Private DNS, TalkBack or Extra dim. Results depend on what your ROM exposes and Android allows this app to open. Available system icons are used instead of invented icons.");
            button("Open Search phone",false,()->panel(false));
            heading("AI · smart semantic search",19);
            info("Tap AI in any panel mode to toggle meaning-based search. Touch and hold AI to refresh the available phone catalog, descriptions and shortcuts and build the semantic/HNSW indexes in the background. The notification shows progress and allows Pause, Resume or Stop. Android must allow notifications for those controls to appear.");
            button("Open panel AI button",false,()->panel(false));
            button("Smart semantic search settings",false,()->startActivity(new Intent(this,SemanticSetupActivity.class)));
            heading("Contact and chat avatars",19);
            info("Where Android exposes an authorized contact or conversation image, EdgeSwitch can show it. Enable Search contacts if you want to find saved contacts; some messaging apps publish conversation shortcuts or notification images. EdgeSwitch does not read private app databases.");
            button("Search contacts settings",false,()->settings("Search contacts"));
            button("Panel notification previews settings",false,()->settings("Panel notification previews"));
        }
        heading("Release notes",19);
        boolean found=false;
        for(ReleaseLog.Entry notes:WhatsNew.log(this))if(notes.version.equals(version)){
            info(notes.body);found=true;
        }
        if(!found)info("No local notes were supplied for this version. Previous documented changes are available in Update log.");
        heading("Built-in Shizuku-compatible engine",19);
        engineTip=info("");
        info("Open Built-in privileged engine. Choose Start via Wireless debugging (Android 11+), follow Android's pairing and network authorization, or choose the optional root method if your device is rooted. Verify the status says Running and test an app action. To allow other Shizuku-compatible apps to connect, turn on Shizuku compatibility → Allow other apps to use EdgeSwitch, confirm the bundled component and approve each requesting app individually. Rootless ADB startup after reboot still needs Android's authorized connection. Stop or Disable built-in engine remains available.");
        button("Open built-in engine",false,()->EmbeddedEngineEntry.open(this));
        button("Help & tutorials",false,()->startActivity(new Intent(this,FeatureHelpActivity.class)));
        button("Done",true,this::finish);
        setContentView(scroll);scroll.requestApplyInsets();
    }
    @Override protected void onResume(){
        super.onResume();
        WhatsNew.seen(this);
        if(engineTip!=null){
            boolean external=externalShizukuInstalled();
            engineTip.setText(external
                    ?"A separate Shizuku manager is installed. If you prefer the built-in engine, stop the external service yourself, start and test the built-in engine first, then consider uninstalling the separate manager. Android cannot install the compatibility component alongside another app with its package name. Keep external Shizuku if you prefer; EdgeSwitch never uninstalls it for you."
                    :"The optional engine is included in the main EdgeSwitch package in supported builds. No separate Shizuku download is required for EdgeSwitch's own privileged actions; third-party compatibility may require the bundled component.");
        }
    }
    private boolean externalShizukuInstalled(){
        // The bundled compatibility companion uses the legacy Shizuku package name and the
        // same signing certificate as this app. Do not recommend removing our own companion.
        final String legacy="moe.shizuku.privileged.api";
        try{
            getPackageManager().getPackageInfo(legacy,0);
            return getPackageManager().checkSignatures(getPackageName(),legacy)!=PackageManager.SIGNATURE_MATCH;
        }catch(PackageManager.NameNotFoundException|RuntimeException absent){return false;}
    }
    private void panel(boolean recents){
        if(!Settings.canDrawOverlays(this)){
            startActivity(new Intent(this,GettingStartedActivity.class));
            return;
        }
        startActivity(new Intent(this,OpenSearchActivity.class).setAction(OpenSearchActivity.ACTION)
                .putExtra(OpenSearchActivity.SHOW_RECENTS,recents));
    }
    private void settings(String target){
        startActivity(new Intent(this,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(WhatsNew.DESTINATION,target));
    }
    private void heading(String value,int size){
        TextView text=Ui.label(this,value,size,colors.text);Ui.emphasize(text);
        text.setAccessibilityHeading(true);Ui.place(this,body,text,size>20?0:18);
    }
    private TextView info(String value){TextView t=Ui.label(this,value,15,colors.sub);Ui.place(this,body,t,6);return t;}
    private void button(String value,boolean primary,Runnable action){
        TextView t=Ui.action(this,value,primary,colors);t.setOnClickListener(v->action.run());Ui.place(this,body,t,8);
    }
}
