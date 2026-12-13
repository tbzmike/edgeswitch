# EdgeSwitch permissions and non-root options

EdgeSwitch prefers ordinary Android permissions. Where a feature needs extra privileges, Shizuku comes before any optional root fallback. Installing EdgeSwitch does not grant any of these permissions.

| Feature | Non-root option | Important limits |
| --- | --- | --- |
| App Usage, last foreground session, and duration | Android Usage Access. EdgeSwitch asks through Android Settings and reads usage data on demand or when showing relevant Recents. | Android supplies only events it has retained. EdgeSwitch does not make up missing durations. |
| App install or update information | Android Package Manager for currently visible installed apps. | Not a history of every install/uninstall. |
| New notification archive | Optional live Notification Access; entries stay in the local 30-day archive and can be included in a manual backup. | No dismissed notification backfill. Android may omit sensitive content. Turning capture off stops new saves and keeps archived rows. |
| Old Android notification history | Optional read-only root on supported Android 16 builds. Use live Notification Access if unavailable. | Android protects the historical data behind system permissions that stock ADB-shell Shizuku does not hold. |
| Keep apps with active notifications from Auto Freeze | Shizuku, then the connected Notification Access listener if you enabled it, then separately authorized root. | Checks once when the rule runs and skips freezing if it cannot determine the active notification packages. Reads no notification text for this check. |
| Freeze/defrost, including enable on app launch, files, links and split pairs | Shizuku first; Android App Info offers manual enable on devices where this action is exposed. Dhizuku also supports manual user-app freeze/defrost through its own page when already Device Owner. | Android does not grant normal apps silent cross-package enable rights. Dhizuku only manages its own hidden user apps and does not replace Shizuku’s full task or auto-freeze access. |
| Running indicators and swiping to close background tasks | Shizuku first. Android Recents is the manual alternative. | Android does not give ordinary apps access to other apps’ live task states or the ability to close them. Usage Access is not a live-task source. |
| Split-screen app pair | Existing Pixel bridge on compatible builds. On compatible non-Pixel builds, Shizuku can request native split when Android exposes the required window controls; otherwise use the phone’s Recents. | OEM availability varies. EdgeSwitch does not force an app into split mode when Android declines it. |
| EdgeSwitch floating windows, interactive miniatures and window recovery | Use the phone’s native floating/pop-up control where offered, or an app’s own picture-in-picture. | EdgeSwitch-specific drag/resize, moving other apps between displays, live thumbnail input and process-priority control still require the existing root backend. A Shizuku route would need per-operation platform tests; native pop-up is not the same as EdgeSwitch’s live miniature. |
| Ordinary search, contacts, shortcuts, file browsing, app sharing and settings lookups | Android package visibility, launcher APIs, opt-in Contacts, and Android Storage Access where needed. | OEMs and apps can limit which options are exposed. A saved shortcut from another launcher cannot always be imported. |

See [Android UsageStatsManager](https://developer.android.com/reference/android/app/usage/UsageStatsManager),
[NotificationListenerService](https://developer.android.com/reference/android/service/notification/NotificationListenerService)
and [Android multi-window mode](https://developer.android.com/develop/ui/views/layout/support-multi-window-mode).
