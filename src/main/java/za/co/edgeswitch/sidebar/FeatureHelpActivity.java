package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

/** Read-only, offline tutorials. Never opens itself or changes permissions or preferences. */
public final class FeatureHelpActivity extends Activity {
    private static final String[][] TOPICS={
        {"Sidebar handle","edge swipe move gestures overlay",
            "1. In Settings → Getting started, allow display over other apps, then start the sidebar.\n"
            +"2. Tap or swipe inward from the handle. The exact gesture is selectable in Settings → Sidebar handle.\n"
            +"3. Hold and move your finger to reposition the handle. Hold still and release to open the scanner.\n\n"
            +"If the handle is missing in an Android system screen, return to Home before checking it. Some system screens hide overlays."},
        {"Search phone","apps shortcuts tags search settings fuzzy",
            "1. Open the sidebar and type an app, shortcut, tag or Android setting in Search phone.\n"
            +"2. Tap a result to open it. Hold an app for its available actions. Search settings: followed by a term for settings-only results, frozen: for disabled apps, and running: for live apps. Search tag followed by a tag name for tag-only matching.\n"
            +"3. For EdgeSwitch’s own controls, use the search box in EdgeSwitch Settings."},
        {"Recents and running apps","green dots usage access duration history live recents",
            "Recents in Full, Compact and Simple mode shows recently opened supported apps, shortcuts, settings and features. Optional Android Usage Access provides app activity and durations.\n\n"
            +"Turn on Live Recents and connect the built-in engine, external Shizuku or root to see green dots. The Running tab shows only when background apps are detected.\n\n"
            +"If you prefer a shortcut, turn on Swipe down for running apps in Settings → Sidebar handle."},
        {"Frozen apps and Enable rules","freezer disabled thaw unfreeze shizuku dhizuku helpers",
            "1. Open Settings → Device setup or Built-in privileged engine, or select a supported Frozen app launch method.\n"
            +"2. In the panel, choose a frozen app to enable and open it. You can also manage selected apps under Auto Freeze.\n"
            +"3. If one app needs another, open Settings → Enable rules, choose the trigger and its helper, then use Test rule to check the result."},
        {"Web links and default apps","browser auto links clear defaults mailto takealot",
            "Use Settings → Web and email link routing to choose the supported Android roles and manage remembered choices.\n\n"
            +"When a chooser appears, you can remember a compatible app or browser. Auto links opens verified matches directly when enabled. Use Clear default to choose again.\n\n"
            +"EdgeSwitch can handle links Android delivers to it. Links a browser or app opens internally may stay there."},
        {"QR and barcode scanner","camera scan history image barcode links",
            "1. Hold the handle still, then lift your finger. Allow camera access for live scanning or choose an image instead.\n"
            +"2. Open web links, search product barcodes or copy a result. Auto-open QR links and search barcodes is optional.\n"
            +"3. Open Scan history to choose whether future scans are saved on this device."},
        {"Notifications","archive live capture history notification access",
            "Open Settings → Live notification capture and turn it on, then grant Notification Access if you want new notifications captured.\n\n"
            +"Message previews can be included. Live capture does not bring back notifications already dismissed. You can turn it off and remove Android access any time."},
        {"Swipe up actions","gesture handle calculator qr search wifi bluetooth quick settings media volume flashlight lock screenshot",
            "Find Swipe up actions in Settings → Sidebar handle, or search EdgeSwitch settings. Choose EdgeSwitch tools, media transport and volume, dialer, alarms, flashlight, Home, and system settings. Android Recents, notification shade, Quick settings, lock screen and screenshot require optional Android Accessibility access. Flashlight needs camera permission and compatible hardware. Internet and network actions use Android controls rather than bypass radio restrictions.\n\n"
            +"One selected action opens directly. Several open a menu. Choose Turn off to restore the previous behavior. Swiping inward, swiping down, holding to scan, and holding to move are unchanged.\n\nThe floating Calculator opens in simple mode. Tap Scientific for scientific functions and DEG/RAD; tap Decimal/Fraction to change exact result format. Swipe down on the display or tap History to reveal one year of dated calculations. Tap any entry to edit the full expression and recalculate the same entry. Swipe right on the calculator for Calculator 2 and left to return; each has its own expression and history. Tap − or dismiss to minimize, then swipe up again to resume. Tap × to close the active calculation without deleting either history."},
        {"Panel notification previews","badge alerts current unread notification access",
            "In Settings, search for Panel notification previews, turn it on, and allow EdgeSwitch notification previews in Android’s Notification Access settings.\n\n"
            +"Tap a badge beside an app in Compact or Full mode, or hold the app and choose View notifications. This does not save notifications or turn on the archive. Dismissed notifications disappear."},
        {"Appearance and panel layout","theme light dark colors compact text handle",
            "Open Settings → Appearance for light and dark modes, colors, and panel styles.\n\n"
            +"Choose Panel mode: Full, Compact or Simple. All three can search the same phone catalog. Simple shows a narrow app shelf and shortcut buttons. Drag the panel edges or corners with the keyboard hidden to resize supported modes. Use Panel arrangement to move the search bar, change list direction and action buttons."},
        {"Pinned folders and widgets","groups favorites pins calendar widget",
            "In the full floating panel, tap Pinned → Pinned folders to create a group. Hold an app or shortcut and choose Add to pinned folder.\n\n"
            +"Tap Widgets on the same tab, or use Settings → Sidebar widgets. Android may ask you to approve the widget. Android widgets normally require their provider app to stay enabled."},
        {"Bluetooth rules","car connect disconnect device automation",
            "Open Settings → Enable rules and select the Bluetooth rule option. Pick a paired device, then choose what happens when it connects and disconnects.\n\n"
            +"Choose only apps you want the rule to change. EdgeSwitch needs Bluetooth permission and an enable method for frozen apps."},
        {"First installation and permission guide","onboarding overlay accessibility skip tutorial permissions device setup",
            "Open Getting started. Allow Display over other apps to show the handle, then Start sidebar. Usage Access, notifications, contacts, camera and Accessibility are optional for their own features. You can skip setup with a warning and return anytime. Skip all tutorials turns off inline tips, not this help page. No permission is granted automatically."},
        {"Built-in EdgeSwitch Engine and Shizuku compatibility","engine built in shizuku wireless debugging pairing root authorization companion external shizuku",
            "Search Settings for Built-in privileged engine. Start with Wireless debugging (Android 11 or later) or root if you choose. Follow the pairing prompt and verify that the engine says Running. If switching from separate Shizuku, stop that service yourself, test the built-in engine first, and consider removing the separate manager only after confirming that the built-in engine works. Rootless ADB startup after reboot still needs Android-authorized connectivity. Use Shizuku compatibility to install the bundled small component with Android confirmation; approve each requesting app individually. EdgeSwitch never removes your external Shizuku app. If you prefer external Shizuku or direct root, search for Disable built-in engine to stop its owned server and free resources."},
        {"Built-in engine recovery and freezing","reboot wireless debugging restart freeze all defrost shizuku watchdog",
            "Start the built-in engine with your preferred authorized method. In Settings, search Built-in engine recovery and select Enable recovery. This enables the engine's watchdog and start on boot and keeps its turn-off-wireless-debugging-after-start option off. The sidebar has a separate Start after restart preference. Android may require network authorization or pairing again. EdgeSwitch avoids freezing privilege providers and turning Wi-Fi off during idle sleep when using an ADB-shell engine. If a freeze fails, check the last Freezer report. Manual Stop and Android permissions remain effective."},
        {"Missing handle and Shizuku watchdog","honor magicos recovery background battery launch watchdog stop crash reboot",
            "If the handle disappears, open EdgeSwitch; Start EdgeSwitch appears if it stopped. In Android settings allow background launch and exempt EdgeSwitch from battery optimization if needed. On HONOR check HONOR background protection. Search EdgeSwitch Settings for Shizuku watchdog; it is optional, uses an authorized non-root backend on Android 11 or later and attempts recovery after unexpected termination. Manual Stop and Android Force stop remain effective. Recovery depends on firmware. Do not disable system power-management packages."},
        {"Start, stop and Device Admin","home screen widget shortcut boot administrator uninstall stop sidebar",
            "Search Home-screen Start controls to add a Start widget or a pinned shortcut. Start sidebar after restart is optional. Search Stop EdgeSwitch to stop the sidebar. Search Device Admin to activate, manage or deactivate its optional accidental-stop protection; Android still controls force-stop behavior. You can always revoke Device Admin through Android settings."},
        {"Smart semantic search and HNSW","meaning app descriptions embeddings vectors miniLM exact ANN semantic tags phone features settings offline",
            "Tap AI in Full, Compact or Simple to toggle smart semantic search. Hold AI to refresh the device search catalog, descriptions and semantic/HNSW indexes in the background. If notification permission is granted, follow progress and Pause, Resume or Stop from the notification.\n\n1. Open Settings → App descriptions → Smart semantic search for separate options. Download app descriptions first only if you want app-description search. Tap Download model / build index and enable semantic app search.\n2. To search phone features, supported Android settings and tags by meaning, refresh the phone catalog, tap Build phone features / tags index, then enable either or both independent switches. No app descriptions are needed for these two options.\n3. Vector search: Auto uses exact search for smaller indexes and HNSW for larger ones; choose Exact or HNSW manually if desired. Literal results remain first and meaning matches arrive asynchronously. Try a natural phrase such as reduce glare at night.\n4. Add tags through Manage tags or an app’s Tags control. Rebuild the phone/tag index after editing tags or refreshing the catalog. Removed tags no longer match. The English model is about 23 MB and runs locally. Turn switches off anytime or delete the model and indexes; saved descriptions remain."},
        {"Screen AI · read, extract, save and local tools","screen AI selected text share preview accessibility offline TTS speech read later extract flashcards templates cloud optional privacy",
            "1. On a fresh install, Screen AI tools are available. Settings → Screen AI lets you hide them. This is separate from the AI semantic phone-search toggle. Tap Screen AI in Full, Compact or Simple to enter text or review shared/selected text.\n"
            +"2. Read aloud uses a matching installed offline voice; Stop ends speech. Smart Extract finds supported web addresses, email, phone numbers, dates and labelled tasks. Explicitly copy or save; nothing is sent or opened automatically. Save and Read later store reviewed text locally.\n"
            +"3. Android 14+ only: open Screen AI, tap Enable screen reading, choose Allow supported apps or select individual allowed apps in Settings, and approve EdgeSwitch Screen AI in Android Accessibility. Return to the permitted app and tap Screen AI again to read visible text automatically. Select Summarize screen or Ask about screen to use it directly. A secure-window check precedes visible text reading; protected or detected sensitive screens are refused. Android 11–13 use manual/selected/shared text. No background reading. Turn the feature off anytime.\n"
            +"4. Free Cloud AI through Groq/Supabase requires no account or invitation. The captured-screen panel offers direct actions. Use My Info Vault to explicitly select reusable context in Writer; save reviewed results or conversations locally and resume them later. Custom actions include original starter prompts and import/export. Choose a text action (summary, rewrite, reply, post, translation, chat, extract or flashcards), review and explicitly send the selected text/instructions. A limited shared free allowance limits use. Private invitations remain optional for testing. Local prompt templates and flashcard review remain available offline. Do not submit sensitive content. Visual/audio processing and automatic sending are unavailable.\n5. Screen AI screenshots work by default. Turn on Protect Screen AI from screenshots to block them. Your authorized cloud session remains valid across popup closures for up to 15 minutes; screen-off, expiry, sign-out or disabling the feature clears it."},
        {"App descriptions and chooser filtering","download app store descriptions keyword google play fdroid apkpure semantic offline",
            "Open App descriptions in Settings and download available public listing descriptions. Enable description search to match stored text beneath ordinary name, shortcut and tag matches. Supported app pickers can filter matching candidates by description but cannot create compatibility. Refresh descriptions and rebuild semantic indexes manually as needed. Clear saved descriptions removes the app-description index, not the phone-feature/tag indexes."},
        {"Tags, app names and saved shortcuts","rename label app tags launcher home shortcut add remove",
            "Hold an app or a result, choose Tags or Rename when available. Manage tags in Settings. Tag matches and the original app name stay searchable. Choose Add or manage saved shortcuts to save shortcuts that Android exposes. Tap a saved shortcut to open its actual action; a frozen publisher is enabled first when a supported backend is available. Some apps no longer expose a shortcut after freezing; EdgeSwitch does not invent actions. Refresh app shortcuts in Settings, or hold the shortcuts visibility button in any panel, to revalidate only publisher shortcuts. Hold AI to include that scan in the complete semantic and HNSW refresh."},
        {"Panel styles, resizing and placement","glass cards separate cards floating transparent animation size buttons icon pack panel dock",
            "Open Appearance → Panel style to choose Standard, Glass cards, Separate cards or other available styles. Separate cards have individual outlines and transparent gaps; their staggered entrance follows your animation settings. Use Panel position, entrance and speed, App icon size, Panel button size, Icon pack and Panel row layout to customize. Hide the keyboard and drag the panel edges/corners where resize handles are shown. Reduce motion keeps transitions gentle."},
        {"Running apps, task dismissal and close all","green dot swipe dismiss close all running app task freeze",
            "Enable Live Recents and its supported backend. A green dot indicates a live task, not every background process. Tap the running count to bring running apps to the top where supported. Swipe a background task sideways to dismiss it without freezing. Close all apps is shown when supported; protected/focused tasks and exceptions are skipped. For a true freeze, hold the app and choose Freeze app instead."},
        {"Auto Freeze, exceptions and Use once","auto freeze delay timers screen off freezer force stop exclusions undo batch use once why awake",
            "Open Auto Freeze, select apps and a delay, then configure exceptions. Test with a non-essential app first. Frozen apps can be reopened from the panel. Freeze controls offers Use once, Undo Freeze All and explanations. Use once can refreeze an app after the chosen session; review exceptions before confirming. Undo restores the last supported manual batch, not scheduled freezes. Hold a green dot or app menu to inspect the last recorded freeze decision."},
        {"Battery optimization and maintenance","battery optimize do not optimize undo cache root play services wallet",
            "Open Battery optimization to manage installed user apps in bulk. Check the reported succeeded/failed counts; Android vendor restrictions may require a supported privileged backend. Undo is available for the last supported change. Under Auto Freeze, optional root-only Google apps cache maintenance is off by default. It clears cache only when the configured inactive-app safeguards pass, not app data or integrity verdicts. It may temporarily interrupt notifications or payments."},
        {"Idle sleep and connectivity","sleep screen off ram wifi mobile data bluetooth exceptions timers",
            "Choose Sidebar → Idle sleep after your preferred inactivity time, or No sleep. Connectivity during idle sleep is optional; configure the radio actions and check device support. Auto Freeze exceptions and active work can keep EdgeSwitch awake. Android restricts some connectivity actions and may not allow them on every device. Use the status/explanation controls if sleep is held."},
        {"App permissions and window support","floating window split screen live miniature bubble resize recover device rescan",
            "Open Window support or Rescan device features to see supported controls. Hold an app or use its Split screen / Floating window button, where shown; select a second app if required. The target is enabled first if frozen. Window support depends on firmware, so unsupported routes may be hidden. Use Recover floating windows if a miniature is lost. Keep live windows running with screen off is optional; the app and Android still decide playback."},
        {"Web search, search history and contacts","google bing browser history archive contact phone email maps keyboard private search",
            "Search phone supports saved apps, settings and shortcuts before optional web fallback. Configure Web search for your preferred engine and account-session choice. Search history can save submitted phone and web searches locally; each history can be cleared separately. Turn on Search contacts and grant contacts access only if wanted. Contact shortcuts then appear when supported by installed apps. The keyboard button opens or hides the keyboard."},
        {"Files, Open and Share handoffs","files tab file viewer open with share frozen handler default archive",
            "Use the Files tab and grant access only as Android requests. Choose a compatible viewer or Share target, including frozen apps EdgeSwitch can enable. Remember a supported handler to avoid repeated selection; Settings → Clear Open and Share defaults removes saved choices. If a chosen app cannot open the exact file, select another handler. EdgeSwitch cannot invent file support."},
        {"Link testing and exact delivery","supported links auto links browser default gmail email mailto chooser test last handoff",
            "Open Web and email link routing. Set EdgeSwitch as the supported default browser/role when Android permits. Supported links lists known domains. Test a web link previews the route without opening anything. Enable Auto links to directly use verified compatible apps; otherwise choose and optionally remember one. If a frozen app is selected it is enabled before forwarding the original URL. Search the chooser when necessary and clear defaults to start again. Apps that consume links internally are outside Android’s external resolver."},
        {"Bluetooth profiles and app helper suggestions","paired car profile automation enable rules triggers conflicts bluetooth suggestion",
            "In Enable rules, review helper rules, test the intended trigger and inspect conflicts. Suggestions are optional and should be reviewed before applying a rule. Bluetooth panel profiles reorder selected apps while the paired device is connected; they do not launch or unfreeze apps by themselves. With Apps enabled by Bluetooth rules on in Auto Freeze → Except for, an enable rule protects its connection apps until the final disconnect. Already-connected car audio can be rediscovered when EdgeSwitch starts. For other device types, reconnect if the rule was not observed."},
        {"Notifications and usage archive","notification import read live capture badges duration screen time archive",
            "Use Notification import & archive to manage the local archive; Live notification capture records future notifications only if enabled and access granted. Panel notification previews can show current notifications without saving them. App usage shows Android usage data if permitted; green dots are separate from usage history. Disable capture and clear archives whenever desired."},
        {"Saved app pairs and live miniatures","app pairs split screen multi window miniature bubbles",
            "In Full mode open Pairs where supported. Choose two installed apps through the split-screen picker and save the pair; tap the saved pair to launch both. Frozen apps are enabled through the chosen backend. Long-press an app for Floating window or Live miniature where device support is verified. Tap a miniature to restore its existing task, hold and drag to move it, and use the window controls to minimize, maximize, resize or close. Recover floating windows returns managed tasks to the phone display."},
        {"Dhizuku and alternative freeze methods","dhizuku device owner freeze user apps manual enable external shizuku",
            "Use Device setup or Frozen app launch method to select an available backend. Dhizuku freezer is separate and relies on an already configured Dhizuku service with user consent. It does not grant device-owner privileges by itself. If no supported method is available, use the manual Android app settings route and return after enabling. Do not grant root merely to use the ordinary sidebar."},
        {"Search and keyboard shortcuts","enter go keyboard show hide pixel swipe bridge refresh",
            "Type in Search phone or use the keyboard control to show or hide the keyboard. Enter/Go opens the top result when appropriate. Refresh updates the available apps and phone features. Open keyboard on launch is optional. Swipe up to search in EdgeSwitch is a separate Pixel Launcher bridge where supported. Back returns to the previous panel page if that option is enabled; Close dismisses the panel without stopping the sidebar."},
        {"Backups, rollback and updates","backup restore export app list settings undo github update install signing",
            "Use Backup and restore to export a local backup before a major change. Restore only a backup you trust; review the options before applying. Undo last settings change restores a supported preference without rolling back permissions, app states or histories. Export app list saves installed package information. Check for updates downloads directly inside EdgeSwitch with Pause, Resume and Stop controls in the app and notification. The APK checksum, identity and signing certificate are verified before Android asks to install. Keep a backup before uninstalling. After a version update, the What’s new page lists changes and direct links to features. Search Settings for Update log to browse all documented earlier releases offline."}
    };
    private Ui.Palette colors;
    private LinearLayout results;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        colors=new Ui.Palette(this);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(colors.bg);
        int pad=Ui.dp(this,18);
        root.setPadding(pad,pad,pad,pad);
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            root.setPadding(pad+safe.left,pad+safe.top,pad+safe.right,pad+safe.bottom);
            return insets;
        });else root.setFitsSystemWindows(true);
        TextView back=Ui.action(this,"Back",false,colors);
        back.setOnClickListener(v->finish());
        Ui.place(this,root,back,0);
        TextView header=Ui.label(this,"Help & tutorials",26,colors.text);
        Ui.emphasize(header);header.setAccessibilityHeading(true);
        Ui.place(this,root,header,10);
        EditText query=new EditText(this);
        query.setHint("Find a tutorial");
        query.setSingleLine(true);
        query.setTextColor(colors.text);
        query.setHintTextColor(colors.sub);
        Ui.place(this,root,query,6);
        ScrollView scroll=new ScrollView(this);
        results=new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(results);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        query.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){render(s.toString());}
            @Override public void afterTextChanged(Editable s){}
        });
        render("");
        root.setFocusableInTouchMode(true);root.requestFocus();
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                |android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setContentView(root);
        root.requestApplyInsets();
    }
    private void render(String query){
        results.removeAllViews();
        String[] terms=query.trim().toLowerCase(Locale.ROOT).split("\\s+");
        for(String[] topic:TOPICS){
            String searchable=(topic[0]+" "+topic[1]+" "+topic[2]).toLowerCase(Locale.ROOT);
            boolean match=true;
            for(String term:terms)if(!searchable.contains(term)){match=false;break;}
            if(!match)continue;
            TextView button=Ui.action(this,topic[0],false,colors);
            TextView text=Ui.label(this,topic[2],15,colors.text);
            text.setTextIsSelectable(true);
            text.setPadding(Ui.dp(this,6),Ui.dp(this,4),Ui.dp(this,6),Ui.dp(this,8));
            text.setVisibility(android.view.View.GONE);
            button.setOnClickListener(v->{
                boolean show=text.getVisibility()!=android.view.View.VISIBLE;
                text.setVisibility(show?android.view.View.VISIBLE:android.view.View.GONE);
                if(Build.VERSION.SDK_INT>=30)button.setStateDescription(show?"Expanded":"Collapsed");
                if(show){
                    android.view.inputmethod.InputMethodManager keyboard=getSystemService(android.view.inputmethod.InputMethodManager.class);
                    if(keyboard!=null)keyboard.hideSoftInputFromWindow(button.getWindowToken(),0);
                }
            });
            if(Build.VERSION.SDK_INT>=30)button.setStateDescription("Collapsed");
            Ui.place(this,results,button,8);
            Ui.place(this,results,text,1);
        }
        if(results.getChildCount()==0)Ui.place(this,results,Ui.label(this,"No tutorial found. Try semantic search, watchdog, freeze, scanner or Bluetooth.",14,colors.sub),8);
    }
}
